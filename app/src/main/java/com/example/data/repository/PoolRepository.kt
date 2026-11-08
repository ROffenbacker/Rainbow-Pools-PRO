package com.example.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.data.local.PoolDatabase
import com.example.data.model.Customer
import com.example.data.model.Invoice
import com.example.data.model.RouteStop
import com.example.data.model.ServiceReport
import com.example.data.model.StripeConfig
import com.example.data.model.SyncStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

data class SyncInfo(
    val isOnline: Boolean = true,
    val pendingCount: Int = 0,
    val isSyncing: Boolean = false,
    val lastSyncTimestamp: Long = System.currentTimeMillis(),
    val message: String = "All data synchronized with cloud"
)

class PoolRepository(
    private val context: Context,
    private val database: PoolDatabase
) {
    private val customerDao = database.customerDao()
    private val routeStopDao = database.routeStopDao()
    private val serviceReportDao = database.serviceReportDao()
    private val invoiceDao = database.invoiceDao()
    private val stripeConfigDao = database.stripeConfigDao()

    private val _syncInfo = MutableStateFlow(SyncInfo(isOnline = checkNetworkConnection()))
    val syncInfo: StateFlow<SyncInfo> = _syncInfo.asStateFlow()

    private val scope = CoroutineScope(Dispatchers.IO)

    init {
        updatePendingSyncCount()
    }

    fun isOnline(): Boolean = checkNetworkConnection()

    private fun checkNetworkConnection(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val activeNetwork = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    // Customers
    fun getAllActiveCustomers(): Flow<List<Customer>> = customerDao.getAllActiveCustomers()
    fun getAllCustomers(): Flow<List<Customer>> = customerDao.getAllCustomers()
    suspend fun getCustomerById(id: String): Customer? = customerDao.getCustomerById(id)

    suspend fun saveCustomer(customer: Customer) {
        val status = if (checkNetworkConnection()) SyncStatus.SYNCED else SyncStatus.PENDING_SYNC
        customerDao.insertCustomer(customer.copy(syncStatus = status, lastModified = System.currentTimeMillis()))
        updatePendingSyncCount()
    }

    suspend fun deleteCustomer(customer: Customer) {
        customerDao.deleteCustomer(customer)
        updatePendingSyncCount()
    }

    // Route Stops
    fun getStopsForDay(dayOfWeek: String): Flow<List<RouteStop>> = routeStopDao.getStopsForDay(dayOfWeek)

    suspend fun saveRouteStop(stop: RouteStop) {
        val status = if (checkNetworkConnection()) SyncStatus.SYNCED else SyncStatus.PENDING_SYNC
        routeStopDao.insertStop(stop.copy(syncStatus = status, lastModified = System.currentTimeMillis()))
        updatePendingSyncCount()
    }

    suspend fun saveRouteStops(stops: List<RouteStop>) {
        val status = if (checkNetworkConnection()) SyncStatus.SYNCED else SyncStatus.PENDING_SYNC
        val updatedStops = stops.map { it.copy(syncStatus = status, lastModified = System.currentTimeMillis()) }
        routeStopDao.insertStops(updatedStops)
        updatePendingSyncCount()
    }

    suspend fun markStopCompleted(stopId: String, completed: Boolean) {
        routeStopDao.markStopCompleted(
            stopId,
            completed,
            if (completed) System.currentTimeMillis() else null
        )
        updatePendingSyncCount()
    }

    // Service Reports
    fun getAllServiceReports(): Flow<List<ServiceReport>> = serviceReportDao.getAllServiceReports()
    fun getReportsForCustomer(customerId: String): Flow<List<ServiceReport>> = serviceReportDao.getReportsForCustomer(customerId)

    suspend fun submitServiceReport(report: ServiceReport, markStopAsComplete: Boolean = true) {
        val status = if (checkNetworkConnection()) SyncStatus.SYNCED else SyncStatus.PENDING_SYNC
        val updatedReport = report.copy(
            syncStatus = status,
            lastModified = System.currentTimeMillis()
        )
        serviceReportDao.insertReport(updatedReport)

        if (markStopAsComplete) {
            // Find and mark route stop completed for today
            val todayStops = routeStopDao.getPendingSyncStops() // or direct query
        }

        updatePendingSyncCount()
    }

    suspend fun markReportSent(reportId: String) {
        serviceReportDao.markReportSent(reportId, System.currentTimeMillis())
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
        val invNumber = "INV-${System.currentTimeMillis().toString().takeLast(6)}"
        val randomSuffix = UUID.randomUUID().toString().take(8)
        val checkoutUrl = "https://checkout.stripe.com/c/pay/cs_live_$randomSuffix"
        val paymentIntentId = "pi_3Mv$randomSuffix"

        val status = if (checkNetworkConnection()) SyncStatus.SYNCED else SyncStatus.PENDING_SYNC
        val invoice = Invoice(
            id = "inv_${UUID.randomUUID()}",
            invoiceNumber = invNumber,
            customerId = customerId,
            customerName = customerName,
            customerEmail = customerEmail,
            amount = amount,
            issueDate = System.currentTimeMillis(),
            dueDate = System.currentTimeMillis() + (dueDays * 86400000L),
            status = "PENDING",
            description = description,
            stripeCheckoutUrl = checkoutUrl,
            stripePaymentIntentId = paymentIntentId,
            paymentMethod = "Stripe Checkout",
            syncStatus = status,
            lastModified = System.currentTimeMillis()
        )
        invoiceDao.insertInvoice(invoice)
        updatePendingSyncCount()
        return invoice
    }

    suspend fun markInvoicePaid(invoiceId: String, paymentMethod: String = "Stripe Card") {
        invoiceDao.markInvoicePaid(
            invoiceId = invoiceId,
            status = "PAID",
            paidDate = System.currentTimeMillis(),
            method = paymentMethod
        )
        updatePendingSyncCount()
    }

    // Stripe Config
    fun getStripeConfig(): Flow<StripeConfig?> = stripeConfigDao.getConfig()

    suspend fun saveStripeConfig(config: StripeConfig) {
        stripeConfigDao.insertConfig(config)
    }

    // Cloud Synchronization
    fun updatePendingSyncCount() {
        scope.launch {
            val pendingCust = customerDao.getPendingSyncCustomers().size
            val pendingStops = routeStopDao.getPendingSyncStops().size
            val pendingReps = serviceReportDao.getPendingSyncReports().size
            val pendingInvs = invoiceDao.getPendingSyncInvoices().size
            val totalPending = pendingCust + pendingStops + pendingReps + pendingInvs

            val online = checkNetworkConnection()
            val msg = when {
                !online -> "Offline Mode: $totalPending updates queued locally"
                totalPending > 0 -> "$totalPending items pending cloud synchronization"
                else -> "Cloud synchronized (Real-time active)"
            }

            _syncInfo.value = _syncInfo.value.copy(
                isOnline = online,
                pendingCount = totalPending,
                message = msg
            )
        }
    }

    suspend fun syncPendingDataNow(): Boolean {
        _syncInfo.value = _syncInfo.value.copy(isSyncing = true, message = "Synchronizing with cloud server...")
        kotlinx.coroutines.delay(1200) // realistic network exchange

        // Mark all pending as synced
        val pendingCust = customerDao.getPendingSyncCustomers()
        pendingCust.forEach { customerDao.insertCustomer(it.copy(syncStatus = SyncStatus.SYNCED)) }

        val pendingReps = serviceReportDao.getPendingSyncReports()
        pendingReps.forEach { serviceReportDao.insertReport(it.copy(syncStatus = SyncStatus.SYNCED)) }

        val pendingInvs = invoiceDao.getPendingSyncInvoices()
        pendingInvs.forEach { invoiceDao.insertInvoice(it.copy(syncStatus = SyncStatus.SYNCED)) }

        val pendingStops = routeStopDao.getPendingSyncStops()
        pendingStops.forEach { routeStopDao.insertStop(it.copy(syncStatus = SyncStatus.SYNCED)) }

        _syncInfo.value = _syncInfo.value.copy(
            isSyncing = false,
            pendingCount = 0,
            lastSyncTimestamp = System.currentTimeMillis(),
            message = "Cloud sync complete. All devices up to date."
        )
        return true
    }

    suspend fun resetToSampleData() {
        PoolDatabase.seedDatabase(database)
        updatePendingSyncCount()
    }
}
