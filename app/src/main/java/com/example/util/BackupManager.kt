package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import com.example.data.local.PoolDatabase
import com.example.data.model.ChemicalEntity
import com.example.data.model.Customer
import com.example.data.model.Invoice
import com.example.data.model.RouteStop
import com.example.data.model.ServiceReport
import com.example.data.model.StripeConfig
import com.example.data.model.SyncStatus
import com.example.data.model.Technician
import com.example.data.model.WaterChemistryReadingEntity
import com.google.firebase.Firebase
import com.google.firebase.app
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader

object BackupManager {
    private const val TAG = "BackupManager"
    private const val AUTO_BACKUP_FILE_NAME = "crm_auto_backup.json"
    private val fileMutex = Mutex()

    data class BackupStats(
        val customerCount: Int,
        val reportCount: Int,
        val invoiceCount: Int,
        val chemicalCount: Int,
        val technicianCount: Int,
        val timestamp: Long,
        val routeStopCount: Int = 0,
        val waterChemistryCount: Int = 0
    )

    /**
     * Creates an automated, persistent JSON snapshot of all CRM data in private app storage.
     * Serialized via [fileMutex] and includes every entity & field in Room SQLite.
     */
    suspend fun createAutoBackup(context: Context, database: PoolDatabase): File? = withContext(Dispatchers.IO) {
        fileMutex.withLock {
            try {
                val customers = database.customerDao().getAllCustomersDirect()
                val reports = database.serviceReportDao().getAllReportsDirect()
                val invoices = database.invoiceDao().getAllInvoicesDirect()
                val chemicals = database.chemicalDao().getAllChemicalsList()
                val technicians = database.technicianDao().getAllTechniciansDirect()
                val routeStops = database.routeStopDao().getAllStopsDirect()
                val stripeConfig = database.stripeConfigDao().getConfigDirect()
                val waterReadings = database.waterChemistryDao().getAllReadingsDirect()

                // If completely empty, don't overwrite a good existing backup
                val backupFile = File(context.filesDir, AUTO_BACKUP_FILE_NAME)
                if (customers.isEmpty() && reports.isEmpty() && invoices.isEmpty() && waterReadings.isEmpty() &&
                    backupFile.exists() && backupFile.length() > 200
                ) {
                    Log.w(TAG, "Skipping auto-backup because database is empty and an existing backup file exists.")
                    return@withLock backupFile
                }

                val rootJson = JSONObject().apply {
                    put("version", 2)
                    put("timestamp", System.currentTimeMillis())
                    put("appName", "Rainbow Pools")

                    // Customers
                    val custArray = JSONArray()
                    for (c in customers) {
                        custArray.put(JSONObject().apply {
                            put("id", c.id)
                            put("name", c.name)
                            put("phone", c.phone)
                            put("email", c.email)
                            put("address", c.address)
                            put("latitude", c.latitude)
                            put("longitude", c.longitude)
                            put("gateCode", c.gateCode)
                            put("petWarning", c.petWarning)
                            put("poolGallons", c.poolGallons)
                            put("poolType", c.poolType)
                            put("surfaceType", c.surfaceType)
                            put("equipmentNotes", c.equipmentNotes)
                            put("notes", c.notes)
                            put("monthlyRate", c.monthlyRate)
                            put("serviceDayOfWeek", c.serviceDayOfWeek)
                            put("stopOrder", c.stopOrder)
                            put("assignedTechnician", c.assignedTechnician)
                            put("isActive", c.isActive)
                            put("lastModified", c.lastModified)
                        })
                    }
                    put("customers", custArray)

                    // Reports
                    val repArray = JSONArray()
                    for (r in reports) {
                        repArray.put(JSONObject().apply {
                            put("id", r.id)
                            put("customerId", r.customerId)
                            put("customerName", r.customerName)
                            put("address", r.address)
                            put("serviceTimestamp", r.serviceTimestamp)
                            put("technicianName", r.technicianName)
                            put("freeChlorine", r.freeChlorine)
                            put("totalChlorine", r.totalChlorine)
                            put("pH", r.pH)
                            put("totalAlkalinity", r.totalAlkalinity)
                            put("calciumHardness", r.calciumHardness)
                            put("cyanuricAcid", r.cyanuricAcid)
                            put("saltPpm", r.saltPpm)
                            put("waterTempF", r.waterTempF)
                            put("waterClarity", r.waterClarity)
                            put("liquidChlorineOz", r.liquidChlorineOz)
                            put("muriaticAcidOz", r.muriaticAcidOz)
                            put("trichlorTabsCount", r.trichlorTabsCount)
                            put("shockLbs", r.shockLbs)
                            put("bakingSodaLbs", r.bakingSodaLbs)
                            put("saltLbs", r.saltLbs)
                            put("algaecideOz", r.algaecideOz)
                            put("skimmerBasketsEmptied", r.skimmerBasketsEmptied)
                            put("pumpBasketEmptied", r.pumpBasketEmptied)
                            put("surfaceSkimmed", r.surfaceSkimmed)
                            put("wallsBrushed", r.wallsBrushed)
                            put("vacuumedOrRoboticChecked", r.vacuumedOrRoboticChecked)
                            put("filterBackwashed", r.filterBackwashed)
                            put("filterPressurePsi", r.filterPressurePsi)
                            put("equipmentInspected", r.equipmentInspected)
                            put("gateLockedOnDeparture", r.gateLockedOnDeparture)
                            put("technicianNotes", r.technicianNotes)
                            put("photoProofLabel", r.photoProofLabel)
                            put("photoUri", r.photoUri)
                            put("sentToCustomerTimestamp", r.sentToCustomerTimestamp ?: 0L)
                            put("lastModified", r.lastModified)
                        })
                    }
                    put("reports", repArray)

                    // Invoices
                    val invArray = JSONArray()
                    for (i in invoices) {
                        invArray.put(JSONObject().apply {
                            put("id", i.id)
                            put("invoiceNumber", i.invoiceNumber)
                            put("customerId", i.customerId)
                            put("customerName", i.customerName)
                            put("customerEmail", i.customerEmail)
                            put("amount", i.amount)
                            put("description", i.description)
                            put("issueDate", i.issueDate)
                            put("dueDate", i.dueDate)
                            put("status", i.status)
                            put("stripeCheckoutUrl", i.stripeCheckoutUrl)
                            put("stripePaymentIntentId", i.stripePaymentIntentId)
                            put("paymentMethod", i.paymentMethod)
                            put("paidDate", i.paidDate ?: 0L)
                            put("lastModified", i.lastModified)
                        })
                    }
                    put("invoices", invArray)

                    // Chemicals
                    val chemArray = JSONArray()
                    for (ch in chemicals) {
                        chemArray.put(JSONObject().apply {
                            put("id", ch.id)
                            put("name", ch.name)
                            put("category", ch.category)
                            put("quantity", ch.quantity)
                            put("unit", ch.unit)
                            put("reorderThreshold", ch.reorderThreshold)
                            put("location", ch.location)
                            put("lastRestocked", ch.lastRestocked)
                        })
                    }
                    put("chemicals", chemArray)

                    // Technicians
                    val techArray = JSONArray()
                    for (t in technicians) {
                        techArray.put(JSONObject().apply {
                            put("id", t.id)
                            put("name", t.name)
                            put("pin", t.pin)
                            put("phone", t.phone)
                            put("email", t.email)
                            put("truckNumber", t.truckNumber)
                            put("assignedDays", t.assignedDays)
                            put("isActive", t.isActive)
                            put("isLead", t.isLead)
                        })
                    }
                    put("technicians", techArray)

                    // Route Stops
                    val stopsArray = JSONArray()
                    for (s in routeStops) {
                        stopsArray.put(JSONObject().apply {
                            put("id", s.id)
                            put("customerId", s.customerId)
                            put("dayOfWeek", s.dayOfWeek)
                            put("stopOrder", s.stopOrder)
                            put("isCompleted", s.isCompleted)
                            put("completedAt", s.completedAt ?: 0L)
                            put("notes", s.notes)
                            put("lastModified", s.lastModified)
                        })
                    }
                    put("route_stops", stopsArray)

                    // Stripe & Business Config
                    if (stripeConfig != null) {
                        put("stripe_config", JSONObject().apply {
                            put("id", stripeConfig.id)
                            put("stripeAccountId", stripeConfig.stripeAccountId)
                            put("publishableKey", stripeConfig.publishableKey)
                            put("secretKey", stripeConfig.secretKey)
                            put("isConnected", stripeConfig.isConnected)
                            put("isLiveMode", stripeConfig.isLiveMode)
                            put("autoInvoicingEnabled", stripeConfig.autoInvoicingEnabled)
                            put("sendReceiptOnPayment", stripeConfig.sendReceiptOnPayment)
                            put("biometricLockEnabled", stripeConfig.biometricLockEnabled)
                            put("masterPin", stripeConfig.masterPin)
                            put("companyName", stripeConfig.companyName)
                            put("companyEmail", stripeConfig.companyEmail)
                            put("companyPhone", stripeConfig.companyPhone)
                        })
                    }

                    // Standalone Water Chemistry Readings
                    val waterArray = JSONArray()
                    for (w in waterReadings) {
                        waterArray.put(JSONObject().apply {
                            put("id", w.id)
                            put("userId", w.userId)
                            put("customerId", w.customerId)
                            put("customerName", w.customerName)
                            put("poolGallons", w.poolGallons)
                            put("poolType", w.poolType)
                            put("ph", w.ph)
                            put("freeChlorine", w.freeChlorine)
                            put("totalAlkalinity", w.totalAlkalinity)
                            put("technicianName", w.technicianName)
                            put("notes", w.notes)
                            put("statusSummary", w.statusSummary)
                            put("createdAtMillis", w.createdAtMillis)
                            put("updatedAtMillis", w.updatedAtMillis)
                            put("lastModified", w.lastModified)
                        })
                    }
                    put("water_chemistry_readings", waterArray)

                    // Company Chemical Parameters (Units & Targets)
                    val paramsJsonStr = context.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
                        .getString("chemical_parameters", null)
                    if (!paramsJsonStr.isNullOrBlank()) {
                        runCatching { JSONObject(paramsJsonStr) }.getOrNull()?.let {
                            put("company_parameters", it)
                        }
                    }
                }

                FileOutputStream(backupFile).use { fos ->
                    fos.write(rootJson.toString(2).toByteArray(Charsets.UTF_8))
                }
                Log.i(TAG, "Successfully wrote persistent auto-backup: ${backupFile.absolutePath} (${backupFile.length()} bytes)")
                backupFile
            } catch (e: Exception) {
                Log.e(TAG, "Error creating auto backup: ${e.message}", e)
                null
            }
        }
    }

    /**
     * Automatically attempts to restore from the local JSON auto-backup file if local database lost data.
     */
    suspend fun restoreAutoBackup(context: Context, database: PoolDatabase): Boolean = withContext(Dispatchers.IO) {
        fileMutex.withLock {
            val backupFile = File(context.filesDir, AUTO_BACKUP_FILE_NAME)
            if (!backupFile.exists() || backupFile.length() == 0L) {
                Log.i(TAG, "No auto backup file found to restore.")
                return@withLock false
            }

            try {
                val jsonString = FileInputStream(backupFile).use { fis ->
                    InputStreamReader(fis, Charsets.UTF_8).readText()
                }
                val rootJson = JSONObject(jsonString)
                restoreFromJson(context, database, rootJson)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to restore from auto backup: ${e.message}", e)
                false
            }
        }
    }

    /**
     * Restores entities into the database from a JSONObject.
     */
    internal suspend fun restoreFromJson(context: Context, database: PoolDatabase, rootJson: JSONObject): Boolean {
        var restoredCount = 0

        // Customers
        if (rootJson.has("customers")) {
            val custArray = rootJson.getJSONArray("customers")
            val custList = mutableListOf<Customer>()
            for (idx in 0 until custArray.length()) {
                val obj = custArray.getJSONObject(idx)
                custList.add(
                    Customer(
                        id = obj.optString("id", "cust_${System.currentTimeMillis()}_$idx"),
                        name = obj.optString("name", "Unnamed Customer"),
                        phone = obj.optString("phone", ""),
                        email = obj.optString("email", ""),
                        address = obj.optString("address", ""),
                        latitude = obj.optDouble("latitude", 27.9506),
                        longitude = obj.optDouble("longitude", -82.4572),
                        gateCode = obj.optString("gateCode", ""),
                        petWarning = obj.optString("petWarning", ""),
                        poolGallons = obj.optInt("poolGallons", 15000),
                        poolType = obj.optString("poolType", "Chlorine"),
                        surfaceType = obj.optString("surfaceType", "Plaster"),
                        equipmentNotes = obj.optString("equipmentNotes", ""),
                        notes = obj.optString("notes", ""),
                        monthlyRate = obj.optDouble("monthlyRate", 160.0),
                        serviceDayOfWeek = obj.optString("serviceDayOfWeek", "Monday"),
                        stopOrder = obj.optInt("stopOrder", idx + 1),
                        assignedTechnician = obj.optString("assignedTechnician", "Robert Offenbacker"),
                        isActive = obj.optBoolean("isActive", true),
                        syncStatus = SyncStatus.PENDING_SYNC,
                        lastModified = obj.optLong("lastModified", System.currentTimeMillis())
                    )
                )
            }
            if (custList.isNotEmpty()) {
                database.customerDao().insertCustomers(custList)
                restoredCount += custList.size
            }
        }

        // Reports
        if (rootJson.has("reports")) {
            val repArray = rootJson.getJSONArray("reports")
            val repList = mutableListOf<ServiceReport>()
            for (idx in 0 until repArray.length()) {
                val obj = repArray.getJSONObject(idx)
                repList.add(
                    ServiceReport(
                        id = obj.optString("id", "rep_${System.currentTimeMillis()}_$idx"),
                        customerId = obj.optString("customerId", ""),
                        customerName = obj.optString("customerName", ""),
                        address = obj.optString("address", ""),
                        serviceTimestamp = obj.optLong("serviceTimestamp", System.currentTimeMillis()),
                        technicianName = obj.optString("technicianName", "Lead Technician"),
                        freeChlorine = obj.optDouble("freeChlorine", 3.0),
                        totalChlorine = obj.optDouble("totalChlorine", 3.0),
                        pH = obj.optDouble("pH", 7.4),
                        totalAlkalinity = obj.optInt("totalAlkalinity", 100),
                        calciumHardness = obj.optInt("calciumHardness", 250),
                        cyanuricAcid = obj.optInt("cyanuricAcid", 40),
                        saltPpm = obj.optInt("saltPpm", 3000),
                        waterTempF = obj.optInt("waterTempF", 78),
                        waterClarity = obj.optString("waterClarity", "Crystal Clear"),
                        liquidChlorineOz = obj.optDouble("liquidChlorineOz", 0.0),
                        muriaticAcidOz = obj.optDouble("muriaticAcidOz", 0.0),
                        trichlorTabsCount = obj.optInt("trichlorTabsCount", 0),
                        shockLbs = obj.optDouble("shockLbs", 0.0),
                        bakingSodaLbs = obj.optDouble("bakingSodaLbs", 0.0),
                        saltLbs = obj.optDouble("saltLbs", 0.0),
                        algaecideOz = obj.optDouble("algaecideOz", 0.0),
                        skimmerBasketsEmptied = obj.optBoolean("skimmerBasketsEmptied", true),
                        pumpBasketEmptied = obj.optBoolean("pumpBasketEmptied", true),
                        surfaceSkimmed = obj.optBoolean("surfaceSkimmed", true),
                        wallsBrushed = obj.optBoolean("wallsBrushed", true),
                        vacuumedOrRoboticChecked = obj.optBoolean("vacuumedOrRoboticChecked", true),
                        filterBackwashed = obj.optBoolean("filterBackwashed", false),
                        filterPressurePsi = obj.optInt("filterPressurePsi", 14),
                        equipmentInspected = obj.optBoolean("equipmentInspected", true),
                        gateLockedOnDeparture = obj.optBoolean("gateLockedOnDeparture", true),
                        technicianNotes = obj.optString("technicianNotes", ""),
                        photoProofLabel = obj.optString("photoProofLabel", "Water clear & gate secured"),
                        photoUri = obj.optString("photoUri", ""),
                        sentToCustomerTimestamp = obj.optLong("sentToCustomerTimestamp", 0L).takeIf { it > 0 },
                        syncStatus = SyncStatus.PENDING_SYNC,
                        lastModified = obj.optLong("lastModified", System.currentTimeMillis())
                    )
                )
            }
            if (repList.isNotEmpty()) {
                database.serviceReportDao().insertReports(repList)
                restoredCount += repList.size
            }
        }

        // Invoices
        if (rootJson.has("invoices")) {
            val invArray = rootJson.getJSONArray("invoices")
            val invList = mutableListOf<Invoice>()
            for (idx in 0 until invArray.length()) {
                val obj = invArray.getJSONObject(idx)
                invList.add(
                    Invoice(
                        id = obj.optString("id", "inv_${System.currentTimeMillis()}_$idx"),
                        invoiceNumber = obj.optString("invoiceNumber", "INV-${1000 + idx}"),
                        customerId = obj.optString("customerId", ""),
                        customerName = obj.optString("customerName", ""),
                        customerEmail = obj.optString("customerEmail", ""),
                        amount = obj.optDouble("amount", 160.0),
                        description = obj.optString("description", "Regular Pool Service"),
                        issueDate = obj.optLong("issueDate", System.currentTimeMillis()),
                        dueDate = obj.optLong("dueDate", System.currentTimeMillis() + 86400000L * 30),
                        status = obj.optString("status", "PAID"),
                        stripeCheckoutUrl = obj.optString("stripeCheckoutUrl", ""),
                        stripePaymentIntentId = obj.optString("stripePaymentIntentId", ""),
                        paymentMethod = obj.optString("paymentMethod", "Credit Card"),
                        paidDate = obj.optLong("paidDate", 0L).takeIf { it > 0 },
                        syncStatus = SyncStatus.PENDING_SYNC,
                        lastModified = obj.optLong("lastModified", System.currentTimeMillis())
                    )
                )
            }
            if (invList.isNotEmpty()) {
                database.invoiceDao().insertInvoices(invList)
                restoredCount += invList.size
            }
        }

        // Chemicals
        if (rootJson.has("chemicals")) {
            val chemArray = rootJson.getJSONArray("chemicals")
            val chemList = mutableListOf<ChemicalEntity>()
            for (idx in 0 until chemArray.length()) {
                val obj = chemArray.getJSONObject(idx)
                chemList.add(
                    ChemicalEntity(
                        id = obj.optString("id", "chem_$idx"),
                        name = obj.optString("name", "Chemical"),
                        category = obj.optString("category", "General"),
                        quantity = obj.optDouble("quantity", 10.0),
                        unit = obj.optString("unit", "Gallons"),
                        reorderThreshold = obj.optDouble("reorderThreshold", 2.0),
                        location = obj.optString("location", "Truck #1"),
                        lastRestocked = obj.optLong("lastRestocked", System.currentTimeMillis())
                    )
                )
            }
            if (chemList.isNotEmpty()) {
                database.chemicalDao().insertChemicals(chemList)
                restoredCount += chemList.size
            }
        }

        // Technicians
        if (rootJson.has("technicians")) {
            val techArray = rootJson.getJSONArray("technicians")
            val techList = mutableListOf<Technician>()
            for (idx in 0 until techArray.length()) {
                val obj = techArray.getJSONObject(idx)
                techList.add(
                    Technician(
                        id = obj.optString("id", "tech_$idx"),
                        name = obj.optString("name", "Technician"),
                        pin = obj.optString("pin", "1234"),
                        phone = obj.optString("phone", ""),
                        email = obj.optString("email", ""),
                        truckNumber = obj.optString("truckNumber", "Truck #1"),
                        assignedDays = obj.optString("assignedDays", "Monday"),
                        isActive = obj.optBoolean("isActive", true),
                        isLead = obj.optBoolean("isLead", false)
                    )
                )
            }
            if (techList.isNotEmpty()) {
                database.technicianDao().insertTechnicians(techList)
                restoredCount += techList.size
            }
        }

        // Route Stops
        if (rootJson.has("route_stops")) {
            val stopsArray = rootJson.getJSONArray("route_stops")
            val stopList = mutableListOf<RouteStop>()
            for (idx in 0 until stopsArray.length()) {
                val obj = stopsArray.getJSONObject(idx)
                stopList.add(
                    RouteStop(
                        id = obj.optString("id", "stop_${System.currentTimeMillis()}_$idx"),
                        customerId = obj.optString("customerId", ""),
                        dayOfWeek = obj.optString("dayOfWeek", "Monday"),
                        stopOrder = obj.optInt("stopOrder", idx + 1),
                        isCompleted = obj.optBoolean("isCompleted", false),
                        completedAt = obj.optLong("completedAt", 0L).takeIf { it > 0 },
                        notes = obj.optString("notes", ""),
                        syncStatus = SyncStatus.PENDING_SYNC,
                        lastModified = obj.optLong("lastModified", System.currentTimeMillis())
                    )
                )
            }
            if (stopList.isNotEmpty()) {
                database.routeStopDao().insertStops(stopList)
                restoredCount += stopList.size
            }
        }

        // Stripe Config
        if (rootJson.has("stripe_config")) {
            val obj = rootJson.getJSONObject("stripe_config")
            database.stripeConfigDao().insertConfig(
                StripeConfig(
                    id = obj.optInt("id", 1),
                    stripeAccountId = obj.optString("stripeAccountId", "acct_1N9PoolPro789"),
                    publishableKey = obj.optString("publishableKey", ""),
                    secretKey = obj.optString("secretKey", ""),
                    isConnected = obj.optBoolean("isConnected", true),
                    isLiveMode = obj.optBoolean("isLiveMode", false),
                    autoInvoicingEnabled = obj.optBoolean("autoInvoicingEnabled", true),
                    sendReceiptOnPayment = obj.optBoolean("sendReceiptOnPayment", true),
                    biometricLockEnabled = obj.optBoolean("biometricLockEnabled", false),
                    masterPin = obj.optString("masterPin", "1234"),
                    companyName = obj.optString("companyName", "Rainbow Pools"),
                    companyEmail = obj.optString("companyEmail", "service@rainbowpools.com"),
                    companyPhone = obj.optString("companyPhone", "(555) 438-7665"),
                    syncStatus = SyncStatus.PENDING_SYNC
                )
            )
            restoredCount += 1
        }

        // Water Chemistry Readings
        if (rootJson.has("water_chemistry_readings")) {
            val waterArray = rootJson.getJSONArray("water_chemistry_readings")
            val waterList = mutableListOf<WaterChemistryReadingEntity>()
            for (idx in 0 until waterArray.length()) {
                val obj = waterArray.getJSONObject(idx)
                val createdAt = obj.optLong("createdAtMillis", System.currentTimeMillis())
                waterList.add(
                    WaterChemistryReadingEntity(
                        id = obj.optString("id", "chem_${System.currentTimeMillis()}_$idx"),
                        userId = obj.optString("userId", ""),
                        customerId = obj.optString("customerId", ""),
                        customerName = obj.optString("customerName", ""),
                        poolGallons = obj.optInt("poolGallons", 15000),
                        poolType = obj.optString("poolType", "Chlorine"),
                        ph = obj.optDouble("ph", 7.4),
                        freeChlorine = obj.optDouble("freeChlorine", 3.0),
                        totalAlkalinity = obj.optInt("totalAlkalinity", 100),
                        technicianName = obj.optString("technicianName", ""),
                        notes = obj.optString("notes", ""),
                        statusSummary = obj.optString("statusSummary", "Balanced"),
                        createdAtMillis = createdAt,
                        updatedAtMillis = obj.optLong("updatedAtMillis", createdAt),
                        syncStatus = SyncStatus.PENDING_SYNC,
                        lastModified = obj.optLong("lastModified", createdAt)
                    )
                )
            }
            if (waterList.isNotEmpty()) {
                database.waterChemistryDao().insertReadings(waterList)
                restoredCount += waterList.size
            }
        }

        // Company Chemical Parameters
        if (rootJson.has("company_parameters")) {
            val paramsObj = rootJson.optJSONObject("company_parameters")
            if (paramsObj != null) {
                context.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
                    .edit()
                    .putString("chemical_parameters", paramsObj.toString())
                    .apply()
                restoredCount += 1
            }
        }

        Log.i(TAG, "Restored $restoredCount total records from JSON backup.")
        return restoredCount > 0
    }

    /**
     * Shares the current CRM backup JSON file via standard Android share sheet.
     */
    fun shareBackupFile(context: Context, backupFile: File) {
        val fileUri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            backupFile
        )

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, fileUri)
            putExtra(
                Intent.EXTRA_SUBJECT,
                "Rainbow Pools CRM Backup (${java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())})"
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Save or Export CRM Backup")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    /**
     * Reads a backup file selected by the user from Uri and restores records into database.
     */
    suspend fun restoreFromUri(context: Context, database: PoolDatabase, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            val jsonString = context.contentResolver.openInputStream(uri)?.use { stream ->
                InputStreamReader(stream, Charsets.UTF_8).readText()
            } ?: return@withContext false

            val rootJson = JSONObject(jsonString)
            val success = fileMutex.withLock {
                restoreFromJson(context, database, rootJson)
            }
            if (success) {
                createAutoBackup(context, database)
            }
            success
        } catch (e: Exception) {
            Log.e(TAG, "Error restoring from URI: ${e.message}", e)
            false
        }
    }

    /**
     * Backs up all data to Firebase Firestore under the authenticated user's path
     * (`/users/{uid}/backups/latest`) to comply strictly with Firestore security rules.
     */
    suspend fun backupAllToCloud(context: Context, database: PoolDatabase): Result<BackupStats> = withContext(Dispatchers.IO) {
        try {
            val user = Firebase.auth.currentUser
                ?: return@withContext Result.failure(IllegalStateException("Sign in with Google to back up data to Firebase Cloud."))
            val uid = user.uid

            val databaseId = context.getString(com.example.R.string.firestore_database_id)
            val firestore = FirebaseFirestore.getInstance(Firebase.app, databaseId)

            val customers = database.customerDao().getAllCustomersDirect()
            val reports = database.serviceReportDao().getAllReportsDirect()
            val invoices = database.invoiceDao().getAllInvoicesDirect()
            val chemicals = database.chemicalDao().getAllChemicalsList()
            val technicians = database.technicianDao().getAllTechniciansDirect()
            val routeStops = database.routeStopDao().getAllStopsDirect()
            val stripeConfig = database.stripeConfigDao().getConfigDirect()
            val waterReadings = database.waterChemistryDao().getAllReadingsDirect()

            val backupDocRef = firestore.collection("users").document(uid)
                .collection("backups").document("latest")

            for (c in customers) {
                val map = mapOf(
                    "id" to c.id,
                    "name" to c.name,
                    "phone" to c.phone,
                    "email" to c.email,
                    "address" to c.address,
                    "latitude" to c.latitude,
                    "longitude" to c.longitude,
                    "gateCode" to c.gateCode,
                    "petWarning" to c.petWarning,
                    "poolGallons" to c.poolGallons,
                    "poolType" to c.poolType,
                    "surfaceType" to c.surfaceType,
                    "equipmentNotes" to c.equipmentNotes,
                    "notes" to c.notes,
                    "monthlyRate" to c.monthlyRate,
                    "serviceDayOfWeek" to c.serviceDayOfWeek,
                    "stopOrder" to c.stopOrder,
                    "assignedTechnician" to c.assignedTechnician,
                    "isActive" to c.isActive,
                    "lastModified" to c.lastModified
                )
                backupDocRef.collection("customers").document(c.id).set(map).await()
            }

            for (r in reports) {
                val map = mapOf(
                    "id" to r.id,
                    "customerId" to r.customerId,
                    "customerName" to r.customerName,
                    "address" to r.address,
                    "serviceTimestamp" to r.serviceTimestamp,
                    "technicianName" to r.technicianName,
                    "freeChlorine" to r.freeChlorine,
                    "totalChlorine" to r.totalChlorine,
                    "pH" to r.pH,
                    "totalAlkalinity" to r.totalAlkalinity,
                    "calciumHardness" to r.calciumHardness,
                    "cyanuricAcid" to r.cyanuricAcid,
                    "saltPpm" to r.saltPpm,
                    "waterTempF" to r.waterTempF,
                    "waterClarity" to r.waterClarity,
                    "liquidChlorineOz" to r.liquidChlorineOz,
                    "muriaticAcidOz" to r.muriaticAcidOz,
                    "trichlorTabsCount" to r.trichlorTabsCount,
                    "shockLbs" to r.shockLbs,
                    "bakingSodaLbs" to r.bakingSodaLbs,
                    "saltLbs" to r.saltLbs,
                    "algaecideOz" to r.algaecideOz,
                    "skimmerBasketsEmptied" to r.skimmerBasketsEmptied,
                    "pumpBasketEmptied" to r.pumpBasketEmptied,
                    "surfaceSkimmed" to r.surfaceSkimmed,
                    "wallsBrushed" to r.wallsBrushed,
                    "vacuumedOrRoboticChecked" to r.vacuumedOrRoboticChecked,
                    "filterBackwashed" to r.filterBackwashed,
                    "filterPressurePsi" to r.filterPressurePsi,
                    "equipmentInspected" to r.equipmentInspected,
                    "gateLockedOnDeparture" to r.gateLockedOnDeparture,
                    "technicianNotes" to r.technicianNotes,
                    "photoProofLabel" to r.photoProofLabel,
                    "photoUri" to r.photoUri,
                    "sentToCustomerTimestamp" to (r.sentToCustomerTimestamp ?: 0L),
                    "lastModified" to r.lastModified
                )
                backupDocRef.collection("reports").document(r.id).set(map).await()
            }

            for (i in invoices) {
                val map = mapOf(
                    "id" to i.id,
                    "invoiceNumber" to i.invoiceNumber,
                    "customerId" to i.customerId,
                    "customerName" to i.customerName,
                    "customerEmail" to i.customerEmail,
                    "amount" to i.amount,
                    "description" to i.description,
                    "issueDate" to i.issueDate,
                    "dueDate" to i.dueDate,
                    "status" to i.status,
                    "stripeCheckoutUrl" to i.stripeCheckoutUrl,
                    "stripePaymentIntentId" to i.stripePaymentIntentId,
                    "paymentMethod" to i.paymentMethod,
                    "paidDate" to (i.paidDate ?: 0L),
                    "lastModified" to i.lastModified
                )
                backupDocRef.collection("invoices").document(i.id).set(map).await()
            }

            for (ch in chemicals) {
                val map = mapOf(
                    "id" to ch.id,
                    "name" to ch.name,
                    "category" to ch.category,
                    "quantity" to ch.quantity,
                    "unit" to ch.unit,
                    "reorderThreshold" to ch.reorderThreshold,
                    "location" to ch.location,
                    "lastRestocked" to ch.lastRestocked
                )
                backupDocRef.collection("chemicals").document(ch.id).set(map).await()
            }

            for (t in technicians) {
                val map = mapOf(
                    "id" to t.id,
                    "name" to t.name,
                    "pin" to t.pin,
                    "phone" to t.phone,
                    "email" to t.email,
                    "truckNumber" to t.truckNumber,
                    "assignedDays" to t.assignedDays,
                    "isActive" to t.isActive,
                    "isLead" to t.isLead
                )
                backupDocRef.collection("technicians").document(t.id).set(map).await()
            }

            for (s in routeStops) {
                val map = mapOf(
                    "id" to s.id,
                    "customerId" to s.customerId,
                    "dayOfWeek" to s.dayOfWeek,
                    "stopOrder" to s.stopOrder,
                    "isCompleted" to s.isCompleted,
                    "completedAt" to (s.completedAt ?: 0L),
                    "notes" to s.notes,
                    "lastModified" to s.lastModified
                )
                backupDocRef.collection("route_stops").document(s.id).set(map).await()
            }

            if (stripeConfig != null) {
                val map = mapOf(
                    "id" to stripeConfig.id,
                    "stripeAccountId" to stripeConfig.stripeAccountId,
                    "publishableKey" to stripeConfig.publishableKey,
                    "secretKey" to stripeConfig.secretKey,
                    "isConnected" to stripeConfig.isConnected,
                    "isLiveMode" to stripeConfig.isLiveMode,
                    "autoInvoicingEnabled" to stripeConfig.autoInvoicingEnabled,
                    "sendReceiptOnPayment" to stripeConfig.sendReceiptOnPayment,
                    "biometricLockEnabled" to stripeConfig.biometricLockEnabled,
                    "masterPin" to stripeConfig.masterPin,
                    "companyName" to stripeConfig.companyName,
                    "companyEmail" to stripeConfig.companyEmail,
                    "companyPhone" to stripeConfig.companyPhone
                )
                backupDocRef.collection("stripe_config").document("1").set(map).await()
            }

            for (w in waterReadings) {
                val map = mapOf(
                    "id" to w.id,
                    "userId" to uid,
                    "customerId" to w.customerId,
                    "customerName" to w.customerName,
                    "poolGallons" to w.poolGallons,
                    "poolType" to w.poolType,
                    "ph" to w.ph,
                    "freeChlorine" to w.freeChlorine,
                    "totalAlkalinity" to w.totalAlkalinity,
                    "technicianName" to w.technicianName,
                    "notes" to w.notes,
                    "statusSummary" to w.statusSummary,
                    "createdAtMillis" to w.createdAtMillis,
                    "updatedAtMillis" to w.updatedAtMillis,
                    "lastModified" to w.lastModified
                )
                backupDocRef.collection("water_chemistry_readings").document(w.id).set(map).await()
            }

            val meta = mapOf(
                "lastBackupTimestamp" to System.currentTimeMillis(),
                "customerCount" to customers.size,
                "reportCount" to reports.size,
                "invoiceCount" to invoices.size,
                "chemicalCount" to chemicals.size,
                "technicianCount" to technicians.size,
                "routeStopCount" to routeStops.size,
                "waterChemistryCount" to waterReadings.size,
                "backupBy" to (user.email ?: "Field Technician"),
                "status" to "COMPLETED"
            )
            backupDocRef.set(meta).await()

            createAutoBackup(context, database)

            Result.success(
                BackupStats(
                    customerCount = customers.size,
                    reportCount = reports.size,
                    invoiceCount = invoices.size,
                    chemicalCount = chemicals.size,
                    technicianCount = technicians.size,
                    timestamp = System.currentTimeMillis(),
                    routeStopCount = routeStops.size,
                    waterChemistryCount = waterReadings.size
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "Cloud backup error: ${e.message}", e)
            Result.failure(e)
        }
    }

    /**
     * Restores all CRM collections from the authenticated user's Firestore backup snapshot.
     */
    suspend fun restoreAllFromCloud(context: Context, database: PoolDatabase): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val user = Firebase.auth.currentUser
                ?: return@withContext Result.failure(IllegalStateException("Sign in with Google to restore data from Firebase Cloud."))
            val uid = user.uid

            val databaseId = context.getString(com.example.R.string.firestore_database_id)
            val firestore = FirebaseFirestore.getInstance(Firebase.app, databaseId)

            val backupDocRef = firestore.collection("users").document(uid)
                .collection("backups").document("latest")

            var restoredTotal = 0

            val custSnap = backupDocRef.collection("customers").get().await()
            val custList = custSnap.documents.map { doc ->
                Customer(
                    id = doc.getString("id") ?: doc.id,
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
                    lastModified = doc.getLong("lastModified") ?: System.currentTimeMillis()
                )
            }
            if (custList.isNotEmpty()) {
                database.customerDao().insertCustomers(custList)
                restoredTotal += custList.size
            }

            val repSnap = backupDocRef.collection("reports").get().await()
            val repList = repSnap.documents.map { doc ->
                ServiceReport(
                    id = doc.getString("id") ?: doc.id,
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
                    lastModified = doc.getLong("lastModified") ?: System.currentTimeMillis()
                )
            }
            if (repList.isNotEmpty()) {
                database.serviceReportDao().insertReports(repList)
                restoredTotal += repList.size
            }

            val invSnap = backupDocRef.collection("invoices").get().await()
            val invList = invSnap.documents.map { doc ->
                Invoice(
                    id = doc.getString("id") ?: doc.id,
                    invoiceNumber = doc.getString("invoiceNumber") ?: "INV-${doc.id.takeLast(4)}",
                    customerId = doc.getString("customerId") ?: "",
                    customerName = doc.getString("customerName") ?: "",
                    customerEmail = doc.getString("customerEmail") ?: "",
                    amount = doc.getDouble("amount") ?: 160.0,
                    issueDate = doc.getLong("issueDate") ?: System.currentTimeMillis(),
                    dueDate = doc.getLong("dueDate") ?: System.currentTimeMillis(),
                    status = doc.getString("status") ?: "PENDING",
                    description = doc.getString("description") ?: "Regular Pool Service",
                    stripeCheckoutUrl = doc.getString("stripeCheckoutUrl") ?: "",
                    stripePaymentIntentId = doc.getString("stripePaymentIntentId") ?: "",
                    paymentMethod = doc.getString("paymentMethod") ?: "",
                    paidDate = doc.getLong("paidDate")?.takeIf { it > 0 },
                    syncStatus = SyncStatus.SYNCED,
                    lastModified = doc.getLong("lastModified") ?: System.currentTimeMillis()
                )
            }
            if (invList.isNotEmpty()) {
                database.invoiceDao().insertInvoices(invList)
                restoredTotal += invList.size
            }

            val chemSnap = backupDocRef.collection("chemicals").get().await()
            val chemList = chemSnap.documents.map { doc ->
                ChemicalEntity(
                    id = doc.getString("id") ?: doc.id,
                    name = doc.getString("name") ?: "Chemical",
                    category = doc.getString("category") ?: "General",
                    quantity = doc.getDouble("quantity") ?: 0.0,
                    unit = doc.getString("unit") ?: "Gallons",
                    reorderThreshold = doc.getDouble("reorderThreshold") ?: 2.0,
                    location = doc.getString("location") ?: "Truck #1",
                    lastRestocked = doc.getLong("lastRestocked") ?: System.currentTimeMillis()
                )
            }
            if (chemList.isNotEmpty()) {
                database.chemicalDao().insertChemicals(chemList)
                restoredTotal += chemList.size
            }

            val techSnap = backupDocRef.collection("technicians").get().await()
            val techList = techSnap.documents.map { doc ->
                Technician(
                    id = doc.getString("id") ?: doc.id,
                    name = doc.getString("name") ?: "Technician",
                    pin = doc.getString("pin") ?: "1234",
                    phone = doc.getString("phone") ?: "",
                    email = doc.getString("email") ?: "",
                    truckNumber = doc.getString("truckNumber") ?: "Truck #1",
                    assignedDays = doc.getString("assignedDays") ?: "Monday",
                    isActive = doc.getBoolean("isActive") ?: true,
                    isLead = doc.getBoolean("isLead") ?: false
                )
            }
            if (techList.isNotEmpty()) {
                database.technicianDao().insertTechnicians(techList)
                restoredTotal += techList.size
            }

            val stopsSnap = backupDocRef.collection("route_stops").get().await()
            val stopList = stopsSnap.documents.map { doc ->
                RouteStop(
                    id = doc.getString("id") ?: doc.id,
                    customerId = doc.getString("customerId") ?: "",
                    dayOfWeek = doc.getString("dayOfWeek") ?: "Monday",
                    stopOrder = doc.getLong("stopOrder")?.toInt() ?: 1,
                    isCompleted = doc.getBoolean("isCompleted") ?: false,
                    completedAt = doc.getLong("completedAt")?.takeIf { it > 0 },
                    notes = doc.getString("notes") ?: "",
                    syncStatus = SyncStatus.SYNCED,
                    lastModified = doc.getLong("lastModified") ?: System.currentTimeMillis()
                )
            }
            if (stopList.isNotEmpty()) {
                database.routeStopDao().insertStops(stopList)
                restoredTotal += stopList.size
            }

            val stripeSnap = backupDocRef.collection("stripe_config").document("1").get().await()
            if (stripeSnap.exists()) {
                database.stripeConfigDao().insertConfig(
                    StripeConfig(
                        id = 1,
                        stripeAccountId = stripeSnap.getString("stripeAccountId") ?: "acct_1N9PoolPro789",
                        publishableKey = stripeSnap.getString("publishableKey") ?: "",
                        secretKey = stripeSnap.getString("secretKey") ?: "",
                        isConnected = stripeSnap.getBoolean("isConnected") ?: true,
                        isLiveMode = stripeSnap.getBoolean("isLiveMode") ?: false,
                        autoInvoicingEnabled = stripeSnap.getBoolean("autoInvoicingEnabled") ?: true,
                        sendReceiptOnPayment = stripeSnap.getBoolean("sendReceiptOnPayment") ?: true,
                        biometricLockEnabled = stripeSnap.getBoolean("biometricLockEnabled") ?: false,
                        masterPin = stripeSnap.getString("masterPin") ?: "1234",
                        companyName = stripeSnap.getString("companyName") ?: "Rainbow Pools",
                        companyEmail = stripeSnap.getString("companyEmail") ?: "service@rainbowpools.com",
                        companyPhone = stripeSnap.getString("companyPhone") ?: "(555) 438-7665",
                        syncStatus = SyncStatus.SYNCED
                    )
                )
                restoredTotal += 1
            }

            val waterSnap = backupDocRef.collection("water_chemistry_readings").get().await()
            val waterList = waterSnap.documents.map { doc ->
                val created = doc.getLong("createdAtMillis") ?: System.currentTimeMillis()
                WaterChemistryReadingEntity(
                    id = doc.getString("id") ?: doc.id,
                    userId = doc.getString("userId") ?: uid,
                    customerId = doc.getString("customerId") ?: "",
                    customerName = doc.getString("customerName") ?: "",
                    poolGallons = doc.getLong("poolGallons")?.toInt() ?: 15000,
                    poolType = doc.getString("poolType") ?: "Chlorine",
                    ph = doc.getDouble("ph") ?: 7.4,
                    freeChlorine = doc.getDouble("freeChlorine") ?: 3.0,
                    totalAlkalinity = doc.getLong("totalAlkalinity")?.toInt() ?: 100,
                    technicianName = doc.getString("technicianName") ?: "",
                    notes = doc.getString("notes") ?: "",
                    statusSummary = doc.getString("statusSummary") ?: "Balanced",
                    createdAtMillis = created,
                    updatedAtMillis = doc.getLong("updatedAtMillis") ?: created,
                    syncStatus = SyncStatus.SYNCED,
                    lastModified = doc.getLong("lastModified") ?: created
                )
            }
            if (waterList.isNotEmpty()) {
                database.waterChemistryDao().insertReadings(waterList)
                restoredTotal += waterList.size
            }

            if (restoredTotal > 0) {
                createAutoBackup(context, database)
                Result.success(restoredTotal)
            } else {
                Result.failure(Exception("No cloud backup records found on Firebase for account."))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Cloud restore error: ${e.message}", e)
            Result.failure(e)
        }
    }
}
