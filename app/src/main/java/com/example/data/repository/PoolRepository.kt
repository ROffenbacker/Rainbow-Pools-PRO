package com.example.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import com.example.R
import com.example.data.local.PoolDatabase
import com.example.data.model.ChemicalEntity
import com.example.data.model.CompanyChemicalParameters
import com.example.data.model.Customer
import com.example.data.model.Invoice
import com.example.data.model.RouteStop
import com.example.data.model.ServiceReport
import com.example.data.model.StripeConfig
import com.example.data.model.SyncStatus
import com.example.data.model.Technician
import com.example.data.model.WaterChemistryReadingEntity
import com.example.data.model.WeeklyTargetMode
import com.example.data.model.toEntity
import com.example.util.BackupManager
import com.google.android.gms.tasks.Task
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class SyncInfo(
    val isOnline: Boolean = true,
    val pendingCount: Int = 0,
    val isSyncing: Boolean = false,
    val lastSyncTimestamp: Long = System.currentTimeMillis(),
    val message: String = "All data synchronized with cloud"
)

private suspend fun <T> Task<T>.awaitResult(): T =
    suspendCancellableCoroutine { cont ->
        addOnSuccessListener { cont.resume(it) }
        addOnFailureListener { cont.resumeWithException(it) }
    }

class PoolRepository(
    private val context: Context,
    private val database: PoolDatabase
) {
    private val TAG = "PoolRepository"
    private val customerDao = database.customerDao()
    private val routeStopDao = database.routeStopDao()
    private val serviceReportDao = database.serviceReportDao()
    private val invoiceDao = database.invoiceDao()
    private val stripeConfigDao = database.stripeConfigDao()
    private val technicianDao = database.technicianDao()
    private val chemicalDao = database.chemicalDao()
    private val waterChemistryDao = database.waterChemistryDao()

    private val _syncInfo = MutableStateFlow(SyncInfo(isOnline = checkNetworkConnection()))
    val syncInfo: StateFlow<SyncInfo> = _syncInfo.asStateFlow()

    private val prefs = context.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
    private val _companyParameters = MutableStateFlow(
        CompanyChemicalParameters.fromJson(prefs.getString("chemical_parameters", null))
    )
    val companyParameters: StateFlow<CompanyChemicalParameters> = _companyParameters.asStateFlow()

    private val _dailyPoolTarget = MutableStateFlow(prefs.getInt(KEY_DAILY_POOL_TARGET, 4).coerceIn(1, 30))
    val dailyPoolTarget: StateFlow<Int> = _dailyPoolTarget.asStateFlow()

    private val _weeklyTargetMode = MutableStateFlow(
        runCatching {
            WeeklyTargetMode.valueOf(prefs.getString(KEY_WEEKLY_TARGET_MODE, WeeklyTargetMode.DAILY_GOAL.name) ?: WeeklyTargetMode.DAILY_GOAL.name)
        }.getOrDefault(WeeklyTargetMode.DAILY_GOAL)
    )
    val weeklyTargetMode: StateFlow<WeeklyTargetMode> = _weeklyTargetMode.asStateFlow()

    private val _includeSaturdayTarget = MutableStateFlow(prefs.getBoolean(KEY_INCLUDE_SATURDAY_TARGET, false))
    val includeSaturdayTarget: StateFlow<Boolean> = _includeSaturdayTarget.asStateFlow()

    private val scope = CoroutineScope(Dispatchers.IO)
    private val initMutex = Mutex()

    init {
        updatePendingSyncCount()
        checkAndSeedIfEmpty()
        listenToCompanyParameters()
    }

    private fun isGoogleSignedIn(): Boolean = try {
        if (FirebaseApp.getApps(context).isEmpty()) false else Firebase.auth.currentUser != null
    } catch (_: Exception) {
        false
    }

    private fun getFirestore(): FirebaseFirestore {
        val databaseId = context.getString(R.string.firestore_database_id)
        return FirebaseFirestore.getInstance(FirebaseApp.getInstance(), databaseId)
    }

    fun scheduleAutoBackup() {
        scope.launch {
            try {
                BackupManager.createAutoBackup(context, database)
            } catch (e: Exception) {
                Log.w(TAG, "Auto-backup warning: ${e.message}")
            }
        }
    }

    private fun checkAndSeedIfEmpty() {
        scope.launch {
            initMutex.withLock {
                try {
                    val count = customerDao.getCustomerCount()
                    val alreadySeeded = prefs.getBoolean(KEY_INITIAL_SEED_DONE, false)
                    if (count == 0) {
                        Log.i(TAG, "No customers found. Attempting auto-restore from local backup...")
                        val restored = BackupManager.restoreAutoBackup(context, database)
                        if (!restored && !alreadySeeded) {
                            Log.i(TAG, "No local backup found. Seeding initial accounts & route stops...")
                            PoolDatabase.seedDatabase(database, forceOverwrite = false)
                        }
                    }
                    // Ensure empty reference tables get initial seed ONLY on first run, never overwriting deleted items later
                    if (!alreadySeeded) {
                        PoolDatabase.seedDatabase(database, forceOverwrite = false)
                        prefs.edit().putBoolean(KEY_INITIAL_SEED_DONE, true).apply()
                    }
                    BackupManager.createAutoBackup(context, database)
                    updatePendingSyncCount()
                } catch (e: Exception) {
                    Log.w(TAG, "Database seed check error: ${e.message}")
                }
            }
        }
    }

    fun isOnline(): Boolean = checkNetworkConnection()

    private fun checkNetworkConnection(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val activeNetwork = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    // Technicians
    fun getAllTechnicians(): Flow<List<Technician>> = technicianDao.getAllTechnicians()
    fun getAllActiveTechnicians(): Flow<List<Technician>> = technicianDao.getAllActiveTechnicians()
    suspend fun getTechnicianById(id: String): Technician? = technicianDao.getTechnicianById(id)
    suspend fun getTechnicianByPin(pin: String): Technician? = technicianDao.getTechnicianByPin(pin)

    suspend fun saveTechnician(technician: Technician) {
        technicianDao.insertTechnician(technician)
        scheduleAutoBackup()
        pushTechnicianToCloudIfOnline(technician)
    }

    suspend fun deleteTechnician(technician: Technician) {
        technicianDao.deleteTechnician(technician)
        scheduleAutoBackup()
        deleteTechnicianFromCloudIfOnline(technician.id)
    }

    suspend fun assignTechnicianToCustomer(customerId: String, technicianName: String) {
        val customer = customerDao.getCustomerById(customerId) ?: return
        val updated = customer.copy(
            assignedTechnician = technicianName,
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = System.currentTimeMillis()
        )
        saveCustomer(updated)
    }

    // Chemicals SQLite Persistence
    fun getAllChemicals(): Flow<List<ChemicalEntity>> = chemicalDao.getAllChemicals()

    suspend fun saveChemical(chemical: ChemicalEntity) {
        chemicalDao.insertChemical(chemical)
        scheduleAutoBackup()
        pushChemicalToCloudIfOnline(chemical)
    }

    suspend fun updateChemicalStock(id: String, newQuantity: Double) {
        val existing = chemicalDao.getChemicalById(id) ?: return
        val updated = existing.copy(
            quantity = newQuantity,
            lastRestocked = System.currentTimeMillis()
        )
        chemicalDao.updateChemical(updated)
        scheduleAutoBackup()
        pushChemicalToCloudIfOnline(updated)
    }

    suspend fun restockChemical(id: String, addedAmount: Double) {
        val existing = chemicalDao.getChemicalById(id) ?: return
        val updated = existing.copy(
            quantity = existing.quantity + addedAmount,
            lastRestocked = System.currentTimeMillis()
        )
        chemicalDao.updateChemical(updated)
        scheduleAutoBackup()
        pushChemicalToCloudIfOnline(updated)
    }

    suspend fun deleteChemical(chemical: ChemicalEntity) {
        chemicalDao.deleteChemical(chemical)
        scheduleAutoBackup()
        deleteChemicalFromCloudIfOnline(chemical.id)
    }

    // Customers
    fun getAllActiveCustomers(): Flow<List<Customer>> = customerDao.getAllActiveCustomers()
    fun getAllCustomers(): Flow<List<Customer>> = customerDao.getAllCustomers()
    suspend fun getCustomerById(id: String): Customer? = customerDao.getCustomerById(id)

    suspend fun saveCustomer(customer: Customer) {
        val toSave = customer.copy(
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = System.currentTimeMillis()
        )
        customerDao.insertCustomer(toSave)
        updatePendingSyncCount()
        scheduleAutoBackup()

        if (checkNetworkConnection()) {
            pushCustomerToCloudIfOnline(toSave)
        }
    }

    suspend fun deleteCustomer(customer: Customer) {
        customerDao.deleteCustomer(customer)
        updatePendingSyncCount()
        scheduleAutoBackup()
        deleteCustomerFromCloudIfOnline(customer.id)
    }

    suspend fun reassignCustomerRoute(customerId: String, newDayOfWeek: String, newStopOrder: Int) {
        val now = System.currentTimeMillis()
        customerDao.updateRouteDayAndOrder(
            customerId = customerId,
            dayOfWeek = newDayOfWeek,
            stopOrder = newStopOrder,
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = now
        )
        val updated = customerDao.getCustomerById(customerId)
        if (updated != null && checkNetworkConnection()) {
            pushCustomerToCloudIfOnline(updated)
        }
        updatePendingSyncCount()
        scheduleAutoBackup()
    }

    suspend fun reorderCustomerRouteStops(dayOfWeek: String, orderedCustomerIds: List<String>) {
        val now = System.currentTimeMillis()
        orderedCustomerIds.forEachIndexed { index, id ->
            customerDao.updateRouteDayAndOrder(
                customerId = id,
                dayOfWeek = dayOfWeek,
                stopOrder = index + 1,
                syncStatus = SyncStatus.PENDING_SYNC,
                lastModified = now
            )
            val updated = customerDao.getCustomerById(id)
            if (updated != null && checkNetworkConnection()) {
                pushCustomerToCloudIfOnline(updated)
            }
        }
        updatePendingSyncCount()
        scheduleAutoBackup()
    }

    // Route Stops
    fun getStopsForDay(dayOfWeek: String): Flow<List<RouteStop>> = routeStopDao.getStopsForDay(dayOfWeek)
    fun getAllRouteStops(): Flow<List<RouteStop>> = routeStopDao.getAllStops()
    fun getAllWaterChemistryReadings(): Flow<List<WaterChemistryReadingEntity>> = waterChemistryDao.observeAllReadings()

    fun updateDailyPoolTarget(target: Int) {
        val clamped = target.coerceIn(1, 30)
        prefs.edit().putInt(KEY_DAILY_POOL_TARGET, clamped).apply()
        _dailyPoolTarget.value = clamped
    }

    fun updateWeeklyTargetMode(mode: WeeklyTargetMode) {
        prefs.edit().putString(KEY_WEEKLY_TARGET_MODE, mode.name).apply()
        _weeklyTargetMode.value = mode
    }

    fun updateIncludeSaturdayTarget(include: Boolean) {
        prefs.edit().putBoolean(KEY_INCLUDE_SATURDAY_TARGET, include).apply()
        _includeSaturdayTarget.value = include
    }

    suspend fun saveRouteStop(stop: RouteStop) {
        val toSave = stop.copy(
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = System.currentTimeMillis()
        )
        routeStopDao.insertStop(toSave)
        updatePendingSyncCount()
        scheduleAutoBackup()
        if (checkNetworkConnection()) {
            pushRouteStopToCloudIfOnline(toSave)
        }
    }

    suspend fun saveRouteStops(stops: List<RouteStop>) {
        val now = System.currentTimeMillis()
        val updatedStops = stops.map {
            it.copy(syncStatus = SyncStatus.PENDING_SYNC, lastModified = now)
        }
        routeStopDao.insertStops(updatedStops)
        updatePendingSyncCount()
        scheduleAutoBackup()
        if (checkNetworkConnection()) {
            updatedStops.forEach { pushRouteStopToCloudIfOnline(it) }
        }
    }

    suspend fun markStopCompleted(stopId: String, completed: Boolean) {
        val now = System.currentTimeMillis()
        routeStopDao.markStopCompleted(
            stopId = stopId,
            completed = completed,
            completedAt = if (completed) now else null,
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = now
        )
        val updated = routeStopDao.getStopById(stopId)
        if (updated != null && checkNetworkConnection()) {
            pushRouteStopToCloudIfOnline(updated)
        }
        updatePendingSyncCount()
        scheduleAutoBackup()
    }

    // Service Reports
    fun getAllServiceReports(): Flow<List<ServiceReport>> = serviceReportDao.getAllServiceReports()
    fun getReportsForCustomer(customerId: String): Flow<List<ServiceReport>> = serviceReportDao.getReportsForCustomer(customerId)

    suspend fun submitServiceReport(report: ServiceReport, markStopAsComplete: Boolean = true) {
        val now = System.currentTimeMillis()
        val updatedReport = report.copy(
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = now
        )
        serviceReportDao.insertReport(updatedReport)

        if (markStopAsComplete) {
            val existingStops = routeStopDao.getStopsByCustomer(report.customerId)
            if (existingStops.isNotEmpty()) {
                for (stop in existingStops) {
                    val completedStop = stop.copy(
                        isCompleted = true,
                        completedAt = report.serviceTimestamp,
                        notes = report.technicianNotes.ifBlank { stop.notes },
                        syncStatus = SyncStatus.PENDING_SYNC,
                        lastModified = now
                    )
                    routeStopDao.insertStop(completedStop)
                    if (checkNetworkConnection()) {
                        pushRouteStopToCloudIfOnline(completedStop)
                    }
                }
            } else {
                val customer = customerDao.getCustomerById(report.customerId)
                val newStop = RouteStop(
                    id = "stop_${report.customerId}",
                    customerId = report.customerId,
                    dayOfWeek = customer?.serviceDayOfWeek ?: "Monday",
                    stopOrder = customer?.stopOrder ?: 1,
                    isCompleted = true,
                    completedAt = report.serviceTimestamp,
                    notes = report.technicianNotes,
                    syncStatus = SyncStatus.PENDING_SYNC,
                    lastModified = now
                )
                routeStopDao.insertStop(newStop)
                if (checkNetworkConnection()) {
                    pushRouteStopToCloudIfOnline(newStop)
                }
            }
        }

        updatePendingSyncCount()
        scheduleAutoBackup()

        if (checkNetworkConnection()) {
            pushReportToCloudIfOnline(updatedReport)
        }
    }

    suspend fun markReportSent(reportId: String) {
        val now = System.currentTimeMillis()
        serviceReportDao.markReportSent(
            reportId = reportId,
            sentTimestamp = now,
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = now
        )
        updatePendingSyncCount()
        scheduleAutoBackup()
        val rep = serviceReportDao.getReportById(reportId)
        if (rep != null && checkNetworkConnection()) {
            pushReportToCloudIfOnline(rep)
        }
    }

    // Invoices & Stripe
    fun getAllInvoices(): Flow<List<Invoice>> = invoiceDao.getAllInvoices()
    fun getInvoicesForCustomer(customerId: String): Flow<List<Invoice>> = invoiceDao.getInvoicesForCustomer(customerId)

    suspend fun createInvoice(
        customerId: String,
        customerName: String,
        customerEmail: String,
        amount: Double,
        description: String,
        dueDays: Int = 14
    ): Invoice {
        val now = System.currentTimeMillis()
        val invNumber = "INV-${now.toString().takeLast(6)}"
        val randomSuffix = UUID.randomUUID().toString().take(8)
        val checkoutUrl = "https://checkout.stripe.com/c/pay/cs_live_$randomSuffix"
        val paymentIntentId = "pi_3Mv$randomSuffix"

        val invoice = Invoice(
            id = "inv_${UUID.randomUUID()}",
            invoiceNumber = invNumber,
            customerId = customerId,
            customerName = customerName,
            customerEmail = customerEmail,
            amount = amount,
            issueDate = now,
            dueDate = now + (dueDays * 86400000L),
            status = "PENDING",
            description = description,
            stripeCheckoutUrl = checkoutUrl,
            stripePaymentIntentId = paymentIntentId,
            paymentMethod = "Stripe Checkout",
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = now
        )
        invoiceDao.insertInvoice(invoice)
        updatePendingSyncCount()
        scheduleAutoBackup()

        if (checkNetworkConnection()) {
            pushInvoiceToCloudIfOnline(invoice)
        }
        return invoice
    }

    suspend fun markInvoicePaid(invoiceId: String, paymentMethod: String = "Stripe Card") {
        val now = System.currentTimeMillis()
        invoiceDao.markInvoicePaid(
            invoiceId = invoiceId,
            status = "PAID",
            paidDate = now,
            method = paymentMethod,
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = now
        )
        updatePendingSyncCount()
        scheduleAutoBackup()
        val updated = invoiceDao.getInvoiceById(invoiceId)
        if (updated != null && checkNetworkConnection()) {
            pushInvoiceToCloudIfOnline(updated)
        }
    }

    // Stripe Config
    fun getStripeConfig(): Flow<StripeConfig?> = stripeConfigDao.getConfig()

    suspend fun saveStripeConfig(config: StripeConfig) {
        val toSave = config.copy(syncStatus = SyncStatus.PENDING_SYNC)
        stripeConfigDao.insertConfig(toSave)
        scheduleAutoBackup()
        if (checkNetworkConnection()) {
            pushStripeConfigToCloudIfOnline(toSave)
        }
    }

    // Cloud Synchronization Helper
    fun updatePendingSyncCount() {
        scope.launch {
            try {
                val pendingCust = customerDao.getPendingSyncCustomers().size
                val pendingStops = routeStopDao.getPendingSyncStops().size
                val pendingReps = serviceReportDao.getPendingSyncReports().size
                val pendingInvs = invoiceDao.getPendingSyncInvoices().size
                val pendingWater = waterChemistryDao.getPendingSyncReadings().size
                val totalPending = pendingCust + pendingStops + pendingReps + pendingInvs + pendingWater

                val online = checkNetworkConnection()
                val isGoogleConnected = isGoogleSignedIn()
                val msg = when {
                    !isGoogleConnected -> "Local Device Mode (Saved locally • Google optional)"
                    !online -> "Offline Mode: $totalPending updates queued in SQLite"
                    totalPending > 0 -> "$totalPending items pending cloud synchronization"
                    else -> "Cloud synchronized (SQLite & Firestore active)"
                }

                _syncInfo.value = _syncInfo.value.copy(
                    isOnline = online,
                    pendingCount = totalPending,
                    message = msg
                )
            } catch (e: Exception) {
                Log.w(TAG, "Error computing pending sync count: ${e.message}")
            }
        }
    }

    private fun customerToMap(customer: Customer, uid: String): Map<String, Any> = mapOf(
        "id" to customer.id,
        "userId" to uid,
        "name" to customer.name,
        "phone" to customer.phone,
        "email" to customer.email,
        "address" to customer.address,
        "latitude" to customer.latitude,
        "longitude" to customer.longitude,
        "gateCode" to customer.gateCode,
        "petWarning" to customer.petWarning,
        "poolGallons" to customer.poolGallons,
        "poolType" to customer.poolType,
        "surfaceType" to customer.surfaceType,
        "equipmentNotes" to customer.equipmentNotes,
        "notes" to customer.notes,
        "monthlyRate" to customer.monthlyRate,
        "serviceDayOfWeek" to customer.serviceDayOfWeek,
        "stopOrder" to customer.stopOrder,
        "assignedTechnician" to customer.assignedTechnician,
        "isActive" to customer.isActive,
        "lastModified" to customer.lastModified,
        "updatedAt" to FieldValue.serverTimestamp()
    )

    private fun reportToMap(report: ServiceReport, uid: String): Map<String, Any> = mapOf(
        "id" to report.id,
        "userId" to uid,
        "customerId" to report.customerId,
        "customerName" to report.customerName,
        "address" to report.address,
        "serviceTimestamp" to report.serviceTimestamp,
        "technicianName" to report.technicianName,
        "freeChlorine" to report.freeChlorine,
        "totalChlorine" to report.totalChlorine,
        "pH" to report.pH,
        "totalAlkalinity" to report.totalAlkalinity,
        "calciumHardness" to report.calciumHardness,
        "cyanuricAcid" to report.cyanuricAcid,
        "saltPpm" to report.saltPpm,
        "waterTempF" to report.waterTempF,
        "waterClarity" to report.waterClarity,
        "liquidChlorineOz" to report.liquidChlorineOz,
        "muriaticAcidOz" to report.muriaticAcidOz,
        "trichlorTabsCount" to report.trichlorTabsCount,
        "shockLbs" to report.shockLbs,
        "bakingSodaLbs" to report.bakingSodaLbs,
        "saltLbs" to report.saltLbs,
        "algaecideOz" to report.algaecideOz,
        "skimmerBasketsEmptied" to report.skimmerBasketsEmptied,
        "pumpBasketEmptied" to report.pumpBasketEmptied,
        "surfaceSkimmed" to report.surfaceSkimmed,
        "wallsBrushed" to report.wallsBrushed,
        "vacuumedOrRoboticChecked" to report.vacuumedOrRoboticChecked,
        "filterBackwashed" to report.filterBackwashed,
        "filterPressurePsi" to report.filterPressurePsi,
        "equipmentInspected" to report.equipmentInspected,
        "gateLockedOnDeparture" to report.gateLockedOnDeparture,
        "technicianNotes" to report.technicianNotes,
        "photoProofLabel" to report.photoProofLabel,
        "photoUri" to report.photoUri,
        "sentToCustomerTimestamp" to (report.sentToCustomerTimestamp ?: 0L),
        "lastModified" to report.lastModified
    )

    private fun invoiceToMap(invoice: Invoice, uid: String): Map<String, Any> = mapOf(
        "id" to invoice.id,
        "invoiceNumber" to invoice.invoiceNumber,
        "userId" to uid,
        "customerId" to invoice.customerId,
        "customerName" to invoice.customerName,
        "customerEmail" to invoice.customerEmail,
        "amount" to invoice.amount,
        "description" to invoice.description,
        "issuedTimestamp" to invoice.issueDate,
        "dueDateTimestamp" to invoice.dueDate,
        "status" to invoice.status,
        "stripeCheckoutUrl" to invoice.stripeCheckoutUrl,
        "paymentMethod" to invoice.paymentMethod,
        "paidTimestamp" to (invoice.paidDate ?: 0L),
        "stripeChargeId" to invoice.stripePaymentIntentId,
        "lastModified" to invoice.lastModified
    )

    private fun stopToMap(stop: RouteStop, uid: String): Map<String, Any> = mapOf(
        "id" to stop.id,
        "userId" to uid,
        "customerId" to stop.customerId,
        "dayOfWeek" to stop.dayOfWeek,
        "stopOrder" to stop.stopOrder,
        "isCompleted" to stop.isCompleted,
        "completedAt" to (stop.completedAt ?: 0L),
        "notes" to stop.notes,
        "lastModified" to stop.lastModified
    )

    // Direct Cloud Push helpers
    private fun pushCustomerToCloudIfOnline(customer: Customer) {
        scope.launch {
            try {
                val uid = Firebase.auth.currentUser?.uid ?: return@launch
                getFirestore().collection("users").document(uid)
                    .collection("customers").document(customer.id)
                    .set(customerToMap(customer, uid), SetOptions.merge()).awaitResult()
                val current = customerDao.getCustomerById(customer.id)
                if (current != null && current.lastModified <= customer.lastModified) {
                    customerDao.insertCustomer(current.copy(syncStatus = SyncStatus.SYNCED))
                    updatePendingSyncCount()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Cloud sync customer error: ${e.message}")
            }
        }
    }

    private fun deleteCustomerFromCloudIfOnline(customerId: String) {
        scope.launch {
            try {
                val uid = Firebase.auth.currentUser?.uid ?: return@launch
                getFirestore().collection("users").document(uid)
                    .collection("customers").document(customerId)
                    .delete().awaitResult()
            } catch (e: Exception) {
                Log.w(TAG, "Cloud delete customer error: ${e.message}")
            }
        }
    }

    private fun pushRouteStopToCloudIfOnline(stop: RouteStop) {
        scope.launch {
            try {
                val uid = Firebase.auth.currentUser?.uid ?: return@launch
                getFirestore().collection("users").document(uid)
                    .collection("route_stops").document(stop.id)
                    .set(stopToMap(stop, uid)).awaitResult()
                val current = routeStopDao.getStopById(stop.id)
                if (current != null && current.lastModified <= stop.lastModified) {
                    routeStopDao.insertStop(current.copy(syncStatus = SyncStatus.SYNCED))
                    updatePendingSyncCount()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Cloud sync route stop error: ${e.message}")
            }
        }
    }

    private fun pushReportToCloudIfOnline(report: ServiceReport) {
        scope.launch {
            try {
                val uid = Firebase.auth.currentUser?.uid ?: return@launch
                getFirestore().collection("users").document(uid)
                    .collection("service_reports").document(report.id)
                    .set(reportToMap(report, uid)).awaitResult()
                val current = serviceReportDao.getReportById(report.id)
                if (current != null && current.lastModified <= report.lastModified) {
                    serviceReportDao.insertReport(current.copy(syncStatus = SyncStatus.SYNCED))
                    updatePendingSyncCount()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Cloud sync report error: ${e.message}")
            }
        }
    }

    private fun pushInvoiceToCloudIfOnline(invoice: Invoice) {
        scope.launch {
            try {
                val uid = Firebase.auth.currentUser?.uid ?: return@launch
                getFirestore().collection("users").document(uid)
                    .collection("invoices").document(invoice.id)
                    .set(invoiceToMap(invoice, uid)).awaitResult()
                val current = invoiceDao.getInvoiceById(invoice.id)
                if (current != null && current.lastModified <= invoice.lastModified) {
                    invoiceDao.insertInvoice(current.copy(syncStatus = SyncStatus.SYNCED))
                    updatePendingSyncCount()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Cloud sync invoice error: ${e.message}")
            }
        }
    }

    private fun pushChemicalToCloudIfOnline(chemical: ChemicalEntity) {
        scope.launch {
            try {
                val uid = Firebase.auth.currentUser?.uid ?: return@launch
                val map = mapOf(
                    "id" to chemical.id,
                    "userId" to uid,
                    "name" to chemical.name,
                    "category" to chemical.category,
                    "quantity" to chemical.quantity,
                    "unit" to chemical.unit,
                    "reorderThreshold" to chemical.reorderThreshold,
                    "location" to chemical.location,
                    "lastRestocked" to chemical.lastRestocked
                )
                getFirestore().collection("users").document(uid)
                    .collection("chemicals").document(chemical.id)
                    .set(map).awaitResult()
            } catch (e: Exception) {
                Log.w(TAG, "Cloud sync chemical error: ${e.message}")
            }
        }
    }

    private fun deleteChemicalFromCloudIfOnline(chemicalId: String) {
        scope.launch {
            try {
                val uid = Firebase.auth.currentUser?.uid ?: return@launch
                getFirestore().collection("users").document(uid)
                    .collection("chemicals").document(chemicalId)
                    .delete().awaitResult()
            } catch (e: Exception) {
                Log.w(TAG, "Cloud delete chemical error: ${e.message}")
            }
        }
    }

    private fun pushTechnicianToCloudIfOnline(technician: Technician) {
        scope.launch {
            try {
                val uid = Firebase.auth.currentUser?.uid ?: return@launch
                val map = mapOf(
                    "id" to technician.id,
                    "userId" to uid,
                    "name" to technician.name,
                    "pin" to technician.pin,
                    "phone" to technician.phone,
                    "email" to technician.email,
                    "truckNumber" to technician.truckNumber,
                    "assignedDays" to technician.assignedDays,
                    "isActive" to technician.isActive,
                    "isLead" to technician.isLead
                )
                getFirestore().collection("users").document(uid)
                    .collection("technicians").document(technician.id)
                    .set(map).awaitResult()
            } catch (e: Exception) {
                Log.w(TAG, "Cloud sync technician error: ${e.message}")
            }
        }
    }

    private fun deleteTechnicianFromCloudIfOnline(technicianId: String) {
        scope.launch {
            try {
                val uid = Firebase.auth.currentUser?.uid ?: return@launch
                getFirestore().collection("users").document(uid)
                    .collection("technicians").document(technicianId)
                    .delete().awaitResult()
            } catch (e: Exception) {
                Log.w(TAG, "Cloud delete technician error: ${e.message}")
            }
        }
    }

    private fun pushStripeConfigToCloudIfOnline(config: StripeConfig) {
        scope.launch {
            try {
                val uid = Firebase.auth.currentUser?.uid ?: return@launch
                val map = mapOf(
                    "id" to config.id,
                    "stripeAccountId" to config.stripeAccountId,
                    "publishableKey" to config.publishableKey,
                    "secretKey" to config.secretKey,
                    "isConnected" to config.isConnected,
                    "isLiveMode" to config.isLiveMode,
                    "autoInvoicingEnabled" to config.autoInvoicingEnabled,
                    "sendReceiptOnPayment" to config.sendReceiptOnPayment,
                    "biometricLockEnabled" to config.biometricLockEnabled,
                    "masterPin" to config.masterPin,
                    "companyName" to config.companyName,
                    "companyEmail" to config.companyEmail,
                    "companyPhone" to config.companyPhone
                )
                getFirestore().collection("users").document(uid)
                    .collection("stripe_config").document("1")
                    .set(map).awaitResult()
                stripeConfigDao.insertConfig(config.copy(syncStatus = SyncStatus.SYNCED))
            } catch (e: Exception) {
                Log.w(TAG, "Cloud sync stripe config error: ${e.message}")
            }
        }
    }

    // Full 2-Way Sync between Local SQLite and Firebase Firestore
    suspend fun syncPendingDataNow(): Boolean {
        _syncInfo.value = _syncInfo.value.copy(
            isSyncing = true,
            message = "Synchronizing SQLite with Firebase Cloud..."
        )

        val currentUser = Firebase.auth.currentUser
        if (currentUser == null) {
            _syncInfo.value = _syncInfo.value.copy(
                isSyncing = false,
                message = "Sign in with Google to synchronize with Firebase"
            )
            return false
        }

        return try {
            val uid = currentUser.uid
            val firestore = getFirestore()
            val userDocRef = firestore.collection("users").document(uid)

            // 1. Push all pending SQLite records to Firestore
            val pendingCust = customerDao.getPendingSyncCustomers()
            for (c in pendingCust) {
                userDocRef.collection("customers").document(c.id)
                    .set(customerToMap(c, uid), SetOptions.merge()).awaitResult()
                customerDao.insertCustomer(c.copy(syncStatus = SyncStatus.SYNCED))
            }

            val pendingStops = routeStopDao.getPendingSyncStops()
            for (s in pendingStops) {
                userDocRef.collection("route_stops").document(s.id).set(stopToMap(s, uid)).awaitResult()
                routeStopDao.insertStop(s.copy(syncStatus = SyncStatus.SYNCED))
            }

            val pendingReps = serviceReportDao.getPendingSyncReports()
            for (r in pendingReps) {
                userDocRef.collection("service_reports").document(r.id).set(reportToMap(r, uid)).awaitResult()
                serviceReportDao.insertReport(r.copy(syncStatus = SyncStatus.SYNCED))
            }

            val pendingInvs = invoiceDao.getPendingSyncInvoices()
            for (inv in pendingInvs) {
                userDocRef.collection("invoices").document(inv.id).set(invoiceToMap(inv, uid)).awaitResult()
                invoiceDao.insertInvoice(inv.copy(syncStatus = SyncStatus.SYNCED))
            }

            val pendingWater = waterChemistryDao.getPendingSyncReadings()
            for (w in pendingWater) {
                val payload = w.toDomain().copy(
                    userId = uid,
                    createdAt = null,
                    updatedAt = null
                )
                userDocRef.collection("water_chemistry_readings").document(w.id).set(payload).awaitResult()
                waterChemistryDao.markSyncStatus(w.id, SyncStatus.SYNCED, System.currentTimeMillis())
            }

            val localStripe = stripeConfigDao.getConfigDirect()
            if (localStripe != null && localStripe.syncStatus == SyncStatus.PENDING_SYNC) {
                val stripeMap = mapOf(
                    "id" to localStripe.id,
                    "stripeAccountId" to localStripe.stripeAccountId,
                    "publishableKey" to localStripe.publishableKey,
                    "secretKey" to localStripe.secretKey,
                    "isConnected" to localStripe.isConnected,
                    "isLiveMode" to localStripe.isLiveMode,
                    "autoInvoicingEnabled" to localStripe.autoInvoicingEnabled,
                    "sendReceiptOnPayment" to localStripe.sendReceiptOnPayment,
                    "biometricLockEnabled" to localStripe.biometricLockEnabled,
                    "masterPin" to localStripe.masterPin,
                    "companyName" to localStripe.companyName,
                    "companyEmail" to localStripe.companyEmail,
                    "companyPhone" to localStripe.companyPhone
                )
                userDocRef.collection("stripe_config").document("1").set(stripeMap).awaitResult()
                stripeConfigDao.insertConfig(localStripe.copy(syncStatus = SyncStatus.SYNCED))
            }

            // 2. Fetch and pull down remote records into local Room SQLite (preserving newer unsynced local changes)
            val remoteCustSnap = userDocRef.collection("customers").get().awaitResult()
            for (doc in remoteCustSnap.documents) {
                val id = doc.getString("id") ?: doc.id
                val remoteModified = doc.getLong("lastModified") ?: System.currentTimeMillis()
                val existing = customerDao.getCustomerById(id)
                if (existing != null && existing.syncStatus != SyncStatus.SYNCED && existing.lastModified > remoteModified) {
                    continue
                }
                val cust = Customer(
                    id = id,
                    name = doc.getString("name") ?: "",
                    phone = doc.getString("phone") ?: "",
                    email = doc.getString("email") ?: "",
                    address = doc.getString("address") ?: "",
                    latitude = doc.getDouble("latitude") ?: 27.9506,
                    longitude = doc.getDouble("longitude") ?: -82.4572,
                    gateCode = doc.getString("gateCode") ?: "",
                    petWarning = doc.getString("petWarning") ?: "",
                    poolGallons = doc.getLong("poolGallons")?.toInt() ?: 15000,
                    poolType = doc.getString("poolType") ?: "Chlorine",
                    surfaceType = doc.getString("surfaceType") ?: "Plaster",
                    equipmentNotes = doc.getString("equipmentNotes") ?: "",
                    notes = doc.getString("notes") ?: "",
                    monthlyRate = doc.getDouble("monthlyRate") ?: 165.0,
                    serviceDayOfWeek = doc.getString("serviceDayOfWeek") ?: "Monday",
                    stopOrder = doc.getLong("stopOrder")?.toInt() ?: 1,
                    assignedTechnician = doc.getString("assignedTechnician") ?: "Robert Offenbacker",
                    isActive = doc.getBoolean("isActive") ?: true,
                    syncStatus = SyncStatus.SYNCED,
                    lastModified = remoteModified
                )
                customerDao.insertCustomer(cust)
            }

            val remoteStopSnap = userDocRef.collection("route_stops").get().awaitResult()
            for (doc in remoteStopSnap.documents) {
                val id = doc.getString("id") ?: doc.id
                val remoteModified = doc.getLong("lastModified") ?: System.currentTimeMillis()
                val existing = routeStopDao.getStopById(id)
                if (existing != null && existing.syncStatus != SyncStatus.SYNCED && existing.lastModified > remoteModified) {
                    continue
                }
                val stop = RouteStop(
                    id = id,
                    customerId = doc.getString("customerId") ?: "",
                    dayOfWeek = doc.getString("dayOfWeek") ?: "Monday",
                    stopOrder = doc.getLong("stopOrder")?.toInt() ?: 1,
                    isCompleted = doc.getBoolean("isCompleted") ?: false,
                    completedAt = doc.getLong("completedAt")?.takeIf { it > 0 },
                    notes = doc.getString("notes") ?: "",
                    syncStatus = SyncStatus.SYNCED,
                    lastModified = remoteModified
                )
                routeStopDao.insertStop(stop)
            }

            val remoteRepSnap = userDocRef.collection("service_reports").get().awaitResult()
            for (doc in remoteRepSnap.documents) {
                val id = doc.getString("id") ?: doc.id
                val remoteModified = doc.getLong("lastModified") ?: System.currentTimeMillis()
                val existing = serviceReportDao.getReportById(id)
                if (existing != null && existing.syncStatus != SyncStatus.SYNCED && existing.lastModified > remoteModified) {
                    continue
                }
                val rep = ServiceReport(
                    id = id,
                    customerId = doc.getString("customerId") ?: "",
                    customerName = doc.getString("customerName") ?: "",
                    address = doc.getString("address") ?: "",
                    serviceTimestamp = doc.getLong("serviceTimestamp") ?: System.currentTimeMillis(),
                    technicianName = doc.getString("technicianName") ?: "Lead Technician",
                    freeChlorine = doc.getDouble("freeChlorine") ?: 3.0,
                    totalChlorine = doc.getDouble("totalChlorine") ?: 3.0,
                    pH = doc.getDouble("pH") ?: 7.4,
                    totalAlkalinity = doc.getLong("totalAlkalinity")?.toInt() ?: 100,
                    calciumHardness = doc.getLong("calciumHardness")?.toInt() ?: 250,
                    cyanuricAcid = doc.getLong("cyanuricAcid")?.toInt() ?: 40,
                    saltPpm = doc.getLong("saltPpm")?.toInt() ?: 3000,
                    waterTempF = doc.getLong("waterTempF")?.toInt() ?: 78,
                    waterClarity = doc.getString("waterClarity") ?: "Crystal Clear",
                    liquidChlorineOz = doc.getDouble("liquidChlorineOz") ?: 0.0,
                    muriaticAcidOz = doc.getDouble("muriaticAcidOz") ?: 0.0,
                    trichlorTabsCount = doc.getLong("trichlorTabsCount")?.toInt() ?: 0,
                    shockLbs = doc.getDouble("shockLbs") ?: 0.0,
                    bakingSodaLbs = doc.getDouble("bakingSodaLbs") ?: 0.0,
                    saltLbs = doc.getDouble("saltLbs") ?: 0.0,
                    algaecideOz = doc.getDouble("algaecideOz") ?: 0.0,
                    skimmerBasketsEmptied = doc.getBoolean("skimmerBasketsEmptied") ?: true,
                    pumpBasketEmptied = doc.getBoolean("pumpBasketEmptied") ?: true,
                    surfaceSkimmed = doc.getBoolean("surfaceSkimmed") ?: true,
                    wallsBrushed = doc.getBoolean("wallsBrushed") ?: true,
                    vacuumedOrRoboticChecked = doc.getBoolean("vacuumedOrRoboticChecked") ?: true,
                    filterBackwashed = doc.getBoolean("filterBackwashed") ?: false,
                    filterPressurePsi = doc.getLong("filterPressurePsi")?.toInt() ?: 14,
                    equipmentInspected = doc.getBoolean("equipmentInspected") ?: true,
                    gateLockedOnDeparture = doc.getBoolean("gateLockedOnDeparture") ?: true,
                    technicianNotes = doc.getString("technicianNotes") ?: "",
                    photoProofLabel = doc.getString("photoProofLabel") ?: "Water clear & gate secured",
                    photoUri = doc.getString("photoUri") ?: "",
                    sentToCustomerTimestamp = doc.getLong("sentToCustomerTimestamp")?.takeIf { it > 0 },
                    syncStatus = SyncStatus.SYNCED,
                    lastModified = remoteModified
                )
                serviceReportDao.insertReport(rep)
            }

            val remoteInvSnap = userDocRef.collection("invoices").get().awaitResult()
            for (doc in remoteInvSnap.documents) {
                val id = doc.getString("id") ?: doc.id
                val remoteModified = doc.getLong("lastModified") ?: System.currentTimeMillis()
                val existing = invoiceDao.getInvoiceById(id)
                if (existing != null && existing.syncStatus != SyncStatus.SYNCED && existing.lastModified > remoteModified) {
                    continue
                }
                val inv = Invoice(
                    id = id,
                    invoiceNumber = doc.getString("invoiceNumber") ?: "INV-${id.takeLast(6)}",
                    customerId = doc.getString("customerId") ?: "",
                    customerName = doc.getString("customerName") ?: "",
                    customerEmail = doc.getString("customerEmail") ?: "",
                    amount = doc.getDouble("amount") ?: 160.0,
                    issueDate = doc.getLong("issuedTimestamp") ?: System.currentTimeMillis(),
                    dueDate = doc.getLong("dueDateTimestamp") ?: System.currentTimeMillis(),
                    status = doc.getString("status") ?: "PENDING",
                    description = doc.getString("description") ?: "Regular Pool Maintenance & Chemical Service",
                    stripeCheckoutUrl = doc.getString("stripeCheckoutUrl") ?: "",
                    stripePaymentIntentId = doc.getString("stripeChargeId") ?: "",
                    paymentMethod = doc.getString("paymentMethod") ?: "",
                    paidDate = doc.getLong("paidTimestamp")?.takeIf { it > 0 },
                    syncStatus = SyncStatus.SYNCED,
                    lastModified = remoteModified
                )
                invoiceDao.insertInvoice(inv)
            }

            val remoteChemSnap = userDocRef.collection("chemicals").get().awaitResult()
            val remoteChemIds = remoteChemSnap.documents.map { it.id }.toSet()
            for (doc in remoteChemSnap.documents) {
                val id = doc.getString("id") ?: doc.id
                val remoteModified = doc.getLong("lastRestocked") ?: 0L
                val existing = chemicalDao.getChemicalById(id)
                if (existing != null && existing.lastRestocked > remoteModified) {
                    continue
                }
                val chem = ChemicalEntity(
                    id = id,
                    name = doc.getString("name") ?: "Chemical",
                    category = doc.getString("category") ?: "General",
                    quantity = doc.getDouble("quantity") ?: 0.0,
                    unit = doc.getString("unit") ?: "Gallons",
                    reorderThreshold = doc.getDouble("reorderThreshold") ?: 2.0,
                    location = doc.getString("location") ?: "Truck #1",
                    lastRestocked = remoteModified.takeIf { it > 0 } ?: System.currentTimeMillis()
                )
                chemicalDao.insertChemical(chem)
            }
            // Initial push if cloud chemicals collection is empty or local has unuploaded items with newer restock
            for (localChem in chemicalDao.getAllChemicalsList()) {
                if (remoteChemIds.isEmpty() || localChem.id !in remoteChemIds && remoteChemIds.isEmpty()) {
                    userDocRef.collection("chemicals").document(localChem.id).set(
                        mapOf(
                            "id" to localChem.id,
                            "userId" to uid,
                            "name" to localChem.name,
                            "category" to localChem.category,
                            "quantity" to localChem.quantity,
                            "unit" to localChem.unit,
                            "reorderThreshold" to localChem.reorderThreshold,
                            "location" to localChem.location,
                            "lastRestocked" to localChem.lastRestocked
                        )
                    ).awaitResult()
                }
            }

            val remoteTechSnap = userDocRef.collection("technicians").get().awaitResult()
            if (remoteTechSnap.isEmpty) {
                for (t in technicianDao.getAllTechniciansDirect()) {
                    userDocRef.collection("technicians").document(t.id).set(
                        mapOf(
                            "id" to t.id,
                            "userId" to uid,
                            "name" to t.name,
                            "pin" to t.pin,
                            "phone" to t.phone,
                            "email" to t.email,
                            "truckNumber" to t.truckNumber,
                            "assignedDays" to t.assignedDays,
                            "isActive" to t.isActive,
                            "isLead" to t.isLead
                        )
                    ).awaitResult()
                }
            } else {
                for (doc in remoteTechSnap.documents) {
                    val id = doc.getString("id") ?: doc.id
                    val tech = Technician(
                        id = id,
                        name = doc.getString("name") ?: "Technician",
                        pin = doc.getString("pin") ?: "1234",
                        phone = doc.getString("phone") ?: "",
                        email = doc.getString("email") ?: "",
                        truckNumber = doc.getString("truckNumber") ?: "Truck #1",
                        assignedDays = doc.getString("assignedDays") ?: "Monday",
                        isActive = doc.getBoolean("isActive") ?: true,
                        isLead = doc.getBoolean("isLead") ?: false
                    )
                    technicianDao.insertTechnician(tech)
                }
            }

            val remoteStripeDoc = userDocRef.collection("stripe_config").document("1").get().awaitResult()
            if (remoteStripeDoc != null && remoteStripeDoc.exists()) {
                val curStripe = stripeConfigDao.getConfigDirect()
                if (curStripe == null || curStripe.syncStatus == SyncStatus.SYNCED) {
                    stripeConfigDao.insertConfig(
                        StripeConfig(
                            id = 1,
                            stripeAccountId = remoteStripeDoc.getString("stripeAccountId") ?: "acct_1N9PoolPro789",
                            publishableKey = remoteStripeDoc.getString("publishableKey") ?: "",
                            secretKey = remoteStripeDoc.getString("secretKey") ?: "",
                            isConnected = remoteStripeDoc.getBoolean("isConnected") ?: true,
                            isLiveMode = remoteStripeDoc.getBoolean("isLiveMode") ?: false,
                            autoInvoicingEnabled = remoteStripeDoc.getBoolean("autoInvoicingEnabled") ?: true,
                            sendReceiptOnPayment = remoteStripeDoc.getBoolean("sendReceiptOnPayment") ?: true,
                            biometricLockEnabled = remoteStripeDoc.getBoolean("biometricLockEnabled") ?: false,
                            masterPin = remoteStripeDoc.getString("masterPin") ?: "1234",
                            companyName = remoteStripeDoc.getString("companyName") ?: "Rainbow Pools",
                            companyEmail = remoteStripeDoc.getString("companyEmail") ?: "service@rainbowpools.com",
                            companyPhone = remoteStripeDoc.getString("companyPhone") ?: "(555) 438-7665",
                            syncStatus = SyncStatus.SYNCED
                        )
                    )
                }
            }

            val remoteWaterSnap = userDocRef.collection("water_chemistry_readings").get().awaitResult()
            for (doc in remoteWaterSnap.documents) {
                val reading = doc.toObject(com.example.data.model.WaterChemistryReading::class.java) ?: continue
                val docId = doc.id
                val ts = reading.updatedAt?.toDate()?.time
                    ?: reading.createdAt?.toDate()?.time
                    ?: System.currentTimeMillis()
                val existing = waterChemistryDao.getReadingById(docId)
                if (existing != null && existing.syncStatus != SyncStatus.SYNCED && existing.lastModified > ts) {
                    continue
                }
                waterChemistryDao.insertReading(
                    reading.toEntity(
                        overrideId = docId,
                        overrideUserId = reading.userId.ifBlank { uid },
                        syncStatus = SyncStatus.SYNCED,
                        lastModified = ts
                    )
                )
            }

            syncCompanyParametersFromCloud()
            BackupManager.createAutoBackup(context, database)

            _syncInfo.value = _syncInfo.value.copy(
                isSyncing = false,
                pendingCount = 0,
                lastSyncTimestamp = System.currentTimeMillis(),
                message = "Cloud sync complete. SQLite & Firebase synchronized."
            )
            true
        } catch (e: Exception) {
            Log.e(TAG, "Sync error: ${e.message}", e)
            _syncInfo.value = _syncInfo.value.copy(
                isSyncing = false,
                message = "Sync warning: ${e.localizedMessage ?: "Offline or network error"}"
            )
            false
        }
    }

    suspend fun resetToSampleData() {
        PoolDatabase.seedDatabase(database, forceOverwrite = true)
        prefs.edit().putBoolean(KEY_INITIAL_SEED_DONE, true).apply()
        BackupManager.createAutoBackup(context, database)
        updatePendingSyncCount()
    }

    suspend fun backupAllToCloud(): Result<BackupManager.BackupStats> {
        return BackupManager.backupAllToCloud(context, database)
    }

    suspend fun restoreAllFromCloud(): Result<Int> {
        val result = BackupManager.restoreAllFromCloud(context, database)
        if (result.isSuccess) {
            updatePendingSyncCount()
        }
        return result
    }

    suspend fun exportLocalBackup(): java.io.File? {
        return BackupManager.createAutoBackup(context, database)
    }

    suspend fun restoreLocalBackup(): Boolean {
        val restored = BackupManager.restoreAutoBackup(context, database)
        if (restored) {
            reloadCompanyParametersFromPrefs()
            updatePendingSyncCount()
        }
        return restored
    }

    suspend fun restoreFromUri(uri: Uri): Boolean {
        val restored = BackupManager.restoreFromUri(context, database, uri)
        if (restored) {
            reloadCompanyParametersFromPrefs()
            updatePendingSyncCount()
        }
        return restored
    }

    fun reloadCompanyParametersFromPrefs() {
        _companyParameters.value =
            CompanyChemicalParameters.fromJson(prefs.getString("chemical_parameters", null))
    }

    suspend fun updateCompanyParameters(params: CompanyChemicalParameters) {
        prefs.edit().putString("chemical_parameters", params.toJson()).apply()
        _companyParameters.value = params
        if (!isGoogleSignedIn()) return
        scope.launch {
            try {
                getFirestore().collection("company_settings")
                    .document("chemical_parameters")
                    .set(params.toMap())
                    .awaitResult()
                Log.i(TAG, "Company chemical parameters synced to cloud for all technicians")
            } catch (e: Exception) {
                Log.w(TAG, "Cloud sync company parameters postponed: ${e.message}")
            }
        }
    }

    suspend fun syncCompanyParametersFromCloud() {
        if (!isGoogleSignedIn()) return
        try {
            val doc = getFirestore().collection("company_settings")
                .document("chemical_parameters")
                .get()
                .awaitResult()
            if (doc != null && doc.exists()) {
                val data = doc.data
                if (data != null) {
                    val params = CompanyChemicalParameters.fromMap(data)
                    prefs.edit().putString("chemical_parameters", params.toJson()).apply()
                    _companyParameters.value = params
                    Log.i(TAG, "Updated company parameters from cloud: units=${params.liquidChlorineUnit}")
                }
            }
        } catch (e: Exception) {
            Log.d(TAG, "Could not fetch company parameters from cloud: ${e.message}")
        }
    }

    private fun listenToCompanyParameters() {
        if (!isGoogleSignedIn()) return
        scope.launch {
            syncCompanyParametersFromCloud()
            try {
                getFirestore().collection("company_settings")
                    .document("chemical_parameters")
                    .addSnapshotListener { snapshot, error ->
                        if (error != null) {
                            Log.d(TAG, "Company parameters listener notice: ${error.message}")
                            return@addSnapshotListener
                        }
                        if (snapshot != null && snapshot.exists()) {
                            val data = snapshot.data
                            if (data != null) {
                                val params = CompanyChemicalParameters.fromMap(data)
                                prefs.edit().putString("chemical_parameters", params.toJson()).apply()
                                _companyParameters.value = params
                            }
                        }
                    }
            } catch (e: Exception) {
                Log.d(TAG, "Realtime listener not attached: ${e.message}")
            }
        }
    }

    private companion object {
        const val KEY_INITIAL_SEED_DONE = "initial_seed_completed"
        const val KEY_DAILY_POOL_TARGET = "weekly_daily_pool_target"
        const val KEY_WEEKLY_TARGET_MODE = "weekly_target_mode"
        const val KEY_INCLUDE_SATURDAY_TARGET = "weekly_include_saturday"
    }
}
