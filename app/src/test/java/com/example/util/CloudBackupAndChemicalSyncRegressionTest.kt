package com.example.util

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PoolDatabase
import com.example.data.model.BodyOfWater
import com.example.data.model.ChemicalEntity
import com.example.data.model.Customer
import com.example.data.model.Invoice
import com.example.data.model.RouteStop
import com.example.data.model.ServiceReport
import com.example.data.model.SyncStatus
import com.example.data.model.Technician
import com.example.data.model.TenantConstants
import com.example.data.model.WaterChemistryReadingEntity
import com.example.data.repository.PoolRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CloudBackupAndChemicalSyncRegressionTest {

    private lateinit var context: Context
    private lateinit var db: PoolDatabase
    private lateinit var repo: PoolRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        (context as? com.example.PoolApplication)?.repository?.close()
        java.io.File(context.filesDir, "crm_auto_backup.json").delete()
        clearTestPrefs()
        context.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("initial_seed_completed", true)
            .commit()
        db = Room.inMemoryDatabaseBuilder(context, PoolDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = PoolRepository(context, db)
        runBlocking { repo.awaitInitialization() }
    }

    @After
    fun tearDown() {
        repo.close()
        db.close()
        java.io.File(context.filesDir, "crm_auto_backup.json").delete()
        clearTestPrefs()
    }

    private fun clearTestPrefs() {
        listOf(
            "pool_sync_tombstones",
            "sync_tombstones",
            "company_settings",
            "pool_direct_funding_prefs",
            "weekly_revenue_targets",
            "offline_field_dispatch_cache"
        ).forEach { name ->
            context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    @Test
    fun chemicalStockEdit_marksDirtyAdvancesMonotonicTimestampAndResistsStaleSnapshot() = runBlocking {
        val baseTs = 1_765_000_000_000L
        val chlorine = ChemicalEntity(
            id = "chem_chlorine_t1",
            tenantId = TenantConstants.FOUNDING_TENANT_ID,
            name = "Liquid Chlorine (12.5%)",
            category = "Sanitizer",
            quantity = 32.5,
            unit = "Gallons",
            reorderThreshold = 10.0,
            lastRestocked = baseTs,
            location = "Truck #1",
            unitCost = 1.97
        )
        db.chemicalDao().insertChemical(chlorine)

        // Simulate a stale 32.5 gal backup taken BEFORE the deduction
        val staleSnapshotJson = BackupManager.buildSnapshotJson(context, db)

        // Technician uses 2.5 gal -> drops from 32.5 gal to 30.0 gal while offline/signed-out
        repo.updateChemicalStock(chlorine.id, 30.0)

        val updated = db.chemicalDao().getChemicalById(chlorine.id)
        assertNotNull(updated)
        assertEquals(30.0, updated!!.quantity, 0.001)
        assertTrue(
            "Chemical edit must advance lastRestocked monotonically",
            updated.lastRestocked > baseTs
        )
        assertTrue(
            "Chemical edit must be durably marked dirty until cloud ack",
            BackupManager.isEntityCloudDirty(context, "chemicals", chlorine.id)
        )
        val syncState = withTimeout(2_000L) {
            repo.syncInfo.first { it.pendingCount >= 1 }
        }
        assertTrue(
            "Dirty chemical must appear in pending sync count",
            syncState.pendingCount >= 1
        )

        // Stale 32.5 gal snapshot arrives (e.g. from older backup or desktop push): must NOT revert 30.0 -> 32.5
        BackupManager.restoreFromJson(
            context = context,
            database = db,
            rootJson = staleSnapshotJson,
            preserveNewerLocal = true,
            markDirtyOnAdopt = false
        )

        val afterStaleRestore = db.chemicalDao().getChemicalById(chlorine.id)
        assertNotNull(afterStaleRestore)
        assertEquals(
            "Stale 32.5 gal snapshot must never overwrite newer dirty 30.0 gal stock",
            30.0,
            afterStaleRestore!!.quantity,
            0.001
        )
    }

    @Test
    fun legacyScpPriceCalibration_doesNotBumpLastRestockedTimestamp() {
        val oldTimestamp = 1_700_000_000_000L
        val existing = listOf(
            ChemicalEntity(
                id = "c_cl_stale",
                name = "Liquid Chlorine (12.5%)",
                category = "Sanitizer",
                quantity = 32.5,
                unit = "Gallons",
                reorderThreshold = 10.0,
                lastRestocked = oldTimestamp,
                location = "Truck #1",
                unitCost = 4.50
            )
        )
        val consolidated = SupplierInvoicePriceParser.consolidateLatestLineItems(
            SupplierInvoicePriceParser.BUNDLED_SCP_INVOICES
        )
        val res = SupplierInvoicePriceParser.applyInvoicePricesToInventory(
            lineItems = consolidated,
            existingInventory = existing,
            tenantId = TenantConstants.FOUNDING_TENANT_ID,
            includeTax = false,
            onlyOverwriteLegacyDefaults = true,
            addPurchasedQtyToLocation = null,
            createMissingSkusAtLocation = null
        )

        assertEquals(1, res.updatedChemicals.size)
        val calibrated = res.updatedChemicals.first()
        assertEquals(1.97, calibrated.unitCost, 0.001)
        assertEquals(
            "Silent legacy price calibration must preserve original lastRestocked so stale installs cannot clobber cloud stock",
            oldTimestamp,
            calibrated.lastRestocked
        )
    }

    @Test
    fun fullBackupSnapshotAndPostUpgradeMerge_preservesAllEntitiesCommercialFieldsBodiesOfWaterAndConfigs() = runBlocking {
        val now = 1_765_500_000_000L
        val commercialCustomer = Customer(
            id = "cust_comm_harbor",
            tenantId = TenantConstants.FOUNDING_TENANT_ID,
            name = "Harbor Palms HOA",
            phone = "813-555-0199",
            email = "board@harborpalms.example.com",
            address = "900 Bayview Dr, Tampa, FL",
            latitude = 27.95,
            longitude = -82.45,
            gateCode = "7744",
            serviceDayOfWeek = "Wednesday",
            stopOrder = 1,
            monthlyRate = 850.0,
            poolGallons = 45000,
            propertyType = "COMMERCIAL",
            commercialFacilityName = "Harbor Palms Aquatic Center",
            pumpRoomCode = "PR-9921",
            isActive = true,
            lastModified = now
        )
        val bodyOfWater = BodyOfWater(
            id = "bow_harbor_spa",
            tenantId = TenantConstants.FOUNDING_TENANT_ID,
            customerId = commercialCustomer.id,
            name = "North Clubhouse Spa",
            waterType = "SPA",
            gallons = 2200,
            surfaceType = "Pebble",
            sanitizerType = "Chlorine",
            targetPh = 7.4,
            targetChlorine = 4.0,
            minFlowRateGpm = 65.0,
            maxFilterPressurePsi = 28.0,
            requiresDailyLog = true,
            syncStatus = SyncStatus.SYNCED,
            lastModified = now
        )
        val chlorine = ChemicalEntity(
            id = "chem_chlorine_main",
            tenantId = TenantConstants.FOUNDING_TENANT_ID,
            name = "Liquid Chlorine (12.5%)",
            category = "Sanitizer",
            quantity = 30.0,
            unit = "Gallons",
            reorderThreshold = 10.0,
            lastRestocked = now,
            location = "Truck #1",
            unitCost = 1.97
        )
        val technician = Technician(
            id = "tech_rob",
            tenantId = TenantConstants.FOUNDING_TENANT_ID,
            name = "Robert",
            pin = "1234",
            isLead = true,
            truckNumber = "Truck #1",
            lastModified = now
        )
        val report = ServiceReport(
            id = "rep_cust_comm_harbor_20261206",
            tenantId = TenantConstants.FOUNDING_TENANT_ID,
            customerId = commercialCustomer.id,
            customerName = commercialCustomer.name,
            address = commercialCustomer.address,
            serviceTimestamp = now,
            pH = 7.4,
            freeChlorine = 3.5,
            technicianNotes = "Balanced spa and pool — added 2.5 gal Liquid Chlorine",
            syncStatus = SyncStatus.SYNCED,
            lastModified = now
        )
        val invoice = Invoice(
            id = "inv_harbor_dec",
            tenantId = TenantConstants.FOUNDING_TENANT_ID,
            invoiceNumber = "INV-2026-1201",
            customerId = commercialCustomer.id,
            customerName = commercialCustomer.name,
            customerEmail = commercialCustomer.email,
            amount = 850.0,
            description = "December Commercial Pool Service",
            issueDate = now,
            dueDate = now + 86_400_000L * 14,
            status = "PENDING",
            lastModified = now
        )
        val routeStop = RouteStop(
            id = "stop_cust_comm_harbor",
            tenantId = TenantConstants.FOUNDING_TENANT_ID,
            customerId = commercialCustomer.id,
            dayOfWeek = "Wednesday",
            stopOrder = 1,
            isCompleted = true,
            completedAt = now,
            lastModified = now
        )
        val reading = WaterChemistryReadingEntity(
            id = "wcr_harbor_1",
            tenantId = TenantConstants.FOUNDING_TENANT_ID,
            customerId = commercialCustomer.id,
            customerName = commercialCustomer.name,
            poolGallons = 45000,
            poolType = "Chlorine",
            ph = 7.4,
            freeChlorine = 3.5,
            totalAlkalinity = 95,
            technicianName = "Robert",
            notes = "Balanced commercial pool",
            statusSummary = "Balanced",
            createdAtMillis = now,
            updatedAtMillis = now,
            syncStatus = SyncStatus.SYNCED,
            lastModified = now
        )

        db.customerDao().insertCustomer(commercialCustomer)
        db.bodyOfWaterDao().insertBody(bodyOfWater)
        db.chemicalDao().insertChemical(chlorine)
        db.technicianDao().insertTechnician(technician)
        db.serviceReportDao().insertReport(report)
        db.invoiceDao().insertInvoice(invoice)
        db.routeStopDao().insertStop(routeStop)
        db.waterChemistryDao().insertReading(reading)

        DirectFundingPreferences.save(
            context = context,
            tenantId = TenantConstants.FOUNDING_TENANT_ID,
            zelleHandle = "payments@rainbowpools.com",
            cashAppTag = "\$RainbowPoolsFL"
        )
        context.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
            .edit()
            .putInt("weekly_daily_pool_target", 9)
            .putString("weekly_target_mode", "WEEKLY_QUOTA")
            .putBoolean("weekly_include_saturday", true)
            .commit()

        // Create auto-backup file on disk and capture JSON snapshot
        BackupManager.createAutoBackup(context, db)
        val json = BackupManager.buildSnapshotJson(context, db)

        // Restore into a completely fresh DB (simulating reinstall / restore)
        clearTestPrefs()
        val restoredDb = Room.inMemoryDatabaseBuilder(context, PoolDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val restoredOk = BackupManager.restoreFromJson(
                context = context,
                database = restoredDb,
                rootJson = json,
                preserveNewerLocal = true,
                markDirtyOnAdopt = false
            )
            assertTrue("Expected restoreFromJson to succeed", restoredOk)
            assertEquals(1, restoredDb.customerDao().getAllCustomersDirect().size)
            assertEquals(1, restoredDb.bodyOfWaterDao().getAllBodiesDirect().size)
            assertEquals(1, restoredDb.chemicalDao().getAllChemicalsList().size)
            assertEquals(1, restoredDb.technicianDao().getAllTechniciansDirect().size)
            assertEquals(1, restoredDb.serviceReportDao().getAllReportsDirect().size)
            assertEquals(1, restoredDb.invoiceDao().getAllInvoicesDirect().size)
            assertEquals(1, restoredDb.routeStopDao().getAllStopsDirect().size)
            assertEquals(1, restoredDb.waterChemistryDao().getAllReadingsDirect().size)

            val restoredCustomer = restoredDb.customerDao().getCustomerById(commercialCustomer.id)
            assertNotNull(restoredCustomer)
            assertEquals("COMMERCIAL", restoredCustomer!!.propertyType)
            assertEquals("Harbor Palms Aquatic Center", restoredCustomer.commercialFacilityName)
            assertEquals("PR-9921", restoredCustomer.pumpRoomCode)

            val restoredBodies = restoredDb.bodyOfWaterDao().getAllBodiesDirect()
            assertEquals(1, restoredBodies.size)
            assertEquals("North Clubhouse Spa", restoredBodies.first().name)
            assertEquals(2200, restoredBodies.first().gallons)
            assertTrue(restoredBodies.first().requiresDailyLog)

            val restoredChlorine = restoredDb.chemicalDao().getChemicalById(chlorine.id)
            assertEquals(30.0, restoredChlorine!!.quantity, 0.001)
            assertEquals(1.97, restoredChlorine.unitCost, 0.001)

            val funding = DirectFundingPreferences.load(context)
            assertEquals("payments@rainbowpools.com", funding.zelleHandle)
            assertEquals("\$RainbowPoolsFL", funding.normalizedCashAppTag)

            val companyPrefs = context.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
            assertEquals(9, companyPrefs.getInt("weekly_daily_pool_target", -1))
            assertEquals("WEEKLY_QUOTA", companyPrefs.getString("weekly_target_mode", null))
            assertTrue(companyPrefs.getBoolean("weekly_include_saturday", false))

            // Re-write auto-backup from restoredDb, then simulate an upgraded DB that had stale 32.5 gal chlorine
            BackupManager.createAutoBackup(context, restoredDb)
            val upgradedDb = Room.inMemoryDatabaseBuilder(context, PoolDatabase::class.java)
                .allowMainThreadQueries()
                .build()
            try {
                upgradedDb.chemicalDao().insertChemical(
                    chlorine.copy(quantity = 32.5, lastRestocked = now - 60_000L)
                )
                val mergedCount = BackupManager.mergeAllFromAutoBackupAfterUpdate(context, upgradedDb)
                assertTrue("Expected post-upgrade merge to adopt newer backup records", mergedCount > 0)
                assertEquals(
                    "Post-upgrade merge must reconcile stale 32.5 gal up to newer 30.0 gal",
                    30.0,
                    upgradedDb.chemicalDao().getChemicalById(chlorine.id)!!.quantity,
                    0.001
                )
                assertEquals(1, upgradedDb.bodyOfWaterDao().getAllBodiesDirect().size)
                assertEquals(1, upgradedDb.customerDao().getAllCustomersDirect().size)
            } finally {
                upgradedDb.close()
            }
        } finally {
            restoredDb.close()
        }
    }

    @Test
    fun dirtyFlagLifecycle_tracksAndClearsEntitiesDurably() {
        assertFalse(BackupManager.isEntityCloudDirty(context, "chemicals", "chem_1"))
        BackupManager.markEntityCloudDirty(context, "chemicals", "chem_1")
        BackupManager.markEntityCloudDirty(context, "technicians", "tech_1")
        assertTrue(BackupManager.isEntityCloudDirty(context, "chemicals", "chem_1"))
        assertEquals(2, BackupManager.getAllDirtyCloudEntityCount(context))

        BackupManager.clearEntityCloudDirty(context, "chemicals", "chem_1")
        assertFalse(BackupManager.isEntityCloudDirty(context, "chemicals", "chem_1"))
        assertEquals(1, BackupManager.getAllDirtyCloudEntityCount(context))
    }
}
