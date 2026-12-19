package com.example.util

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PoolDatabase
import com.example.data.model.ChemicalEntity
import com.example.data.model.Customer
import com.example.data.model.Invoice
import com.example.data.model.PoolEquipment
import com.example.data.model.RouteStop
import com.example.data.model.SyncStatus
import com.example.data.model.Technician
import com.example.data.model.TenantConstants
import com.example.data.repository.PoolRepository
import kotlinx.coroutines.runBlocking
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
class TwoWaySyncReliabilityRegressionTest {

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
    fun restoreAndAutoBackupMerge_marksEquipmentPendingAndAdoptedChemicalsDirty() = runBlocking {
        val now = 1_766_000_000_000L
        val customer = Customer(
            id = "cust_sync_t1",
            tenantId = TenantConstants.FOUNDING_TENANT_ID,
            name = "Aqua Vista Resort",
            phone = "813-555-0101",
            email = "aqua@example.com",
            address = "100 Ocean Blvd",
            latitude = 27.95,
            longitude = -82.45,
            lastModified = now
        )
        val equipment = PoolEquipment(
            id = "equip_pump_t1",
            tenantId = TenantConstants.FOUNDING_TENANT_ID,
            customerId = customer.id,
            category = "Pump",
            manufacturer = "Pentair",
            modelNumber = "IntelliFlo3",
            syncStatus = SyncStatus.SYNCED,
            lastModified = now
        )
        val chemical = ChemicalEntity(
            id = "chem_acid_t1",
            tenantId = TenantConstants.FOUNDING_TENANT_ID,
            name = "Muriatic Acid (31.45%)",
            category = "pH Reducer",
            quantity = 18.0,
            unit = "Gallons",
            reorderThreshold = 5.0,
            lastRestocked = now,
            location = "Truck #1",
            unitCost = 6.25
        )
        val tech = Technician(
            id = "tech_sync_t1",
            tenantId = TenantConstants.FOUNDING_TENANT_ID,
            name = "Alex",
            pin = "4321",
            isLead = false,
            truckNumber = "Truck #2",
            lastModified = now
        )

        db.customerDao().insertCustomer(customer)
        db.poolEquipmentDao().insertEquipment(equipment)
        db.chemicalDao().insertChemical(chemical)
        db.technicianDao().insertTechnician(tech)

        BackupManager.createAutoBackup(context, db)

        val freshDb = Room.inMemoryDatabaseBuilder(context, PoolDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            clearTestPrefs()
            val merged = BackupManager.mergeAllFromAutoBackupAfterUpdate(context, freshDb)
            assertTrue("Expected auto-backup merge to adopt entities", merged > 0)

            val restoredEquip = freshDb.poolEquipmentDao().getEquipmentById(equipment.id)
            assertNotNull(restoredEquip)
            assertEquals(
                "Adopted PoolEquipment must be marked PENDING_SYNC for cloud upload",
                SyncStatus.PENDING_SYNC,
                restoredEquip!!.syncStatus
            )
            assertTrue(
                "Adopted ChemicalEntity from post-update merge must be marked cloud dirty",
                BackupManager.isEntityCloudDirty(context, "chemicals", chemical.id)
            )
            assertTrue(
                "Adopted Technician from post-update merge must be marked cloud dirty",
                BackupManager.isEntityCloudDirty(context, "technicians", tech.id)
            )
        } finally {
            freshDb.close()
        }
    }

    @Test
    fun syncPendingDataNow_signedOut_doesNotFabricateLastSyncTimestampOrLoseLocalRows() = runBlocking {
        val priorSuccessTs = 1_765_900_000_000L
        context.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
            .edit()
            .putLong("last_successful_sync_ts", priorSuccessTs)
            .commit()

        val now = 1_766_100_000_000L
        val cust = Customer(
            id = "cust_local_13",
            tenantId = TenantConstants.FOUNDING_TENANT_ID,
            name = "Palm Harbor Estates",
            phone = "813-555-0102",
            email = "palm@example.com",
            address = "55 Lagoon Way",
            latitude = 28.08,
            longitude = -82.76,
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = now
        )
        val inv = Invoice(
            id = "inv_local_7",
            tenantId = TenantConstants.FOUNDING_TENANT_ID,
            invoiceNumber = "INV-2026-0007",
            customerId = cust.id,
            customerName = cust.name,
            customerEmail = cust.email,
            amount = 195.0,
            issueDate = now,
            dueDate = now + 14L * 86_400_000L,
            status = "PENDING",
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = now
        )
        val stop = RouteStop(
            id = "stop_local_7",
            tenantId = TenantConstants.FOUNDING_TENANT_ID,
            customerId = cust.id,
            dayOfWeek = "Wednesday",
            stopOrder = 1,
            isCompleted = false,
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = now
        )
        db.customerDao().insertCustomer(cust)
        db.invoiceDao().insertInvoice(inv)
        db.routeStopDao().insertStop(stop)

        val result = repo.syncPendingDataNow(forcePushMissing = true)
        assertFalse("Signed-out sync must return false rather than faking success", result)

        val storedTs = context.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
            .getLong("last_successful_sync_ts", 0L)
        assertEquals(
            "Failed/signed-out sync must preserve previous last_successful_sync_ts",
            priorSuccessTs,
            storedTs
        )
        assertFalse(repo.syncInfo.value.isSyncing)
        assertNotNull(db.customerDao().getCustomerById(cust.id))
        assertNotNull(db.invoiceDao().getInvoiceById(inv.id))
        assertNotNull(db.routeStopDao().getStopById(stop.id))
    }

    @Test
    fun syncTimestampPolicy_blocksTombstoneResurrectionAndFlagsMissingUnsyncedRemoteDocs() = runBlocking {
        val now = 1_766_200_000_000L
        val cust = Customer(
            id = "cust_tomb_1",
            tenantId = TenantConstants.FOUNDING_TENANT_ID,
            name = "Deleted Pool",
            phone = "813-555-0103",
            email = "deleted@example.com",
            address = "10 Gone Ln",
            latitude = 27.99,
            longitude = -82.55,
            lastModified = now - 5_000L
        )
        db.customerDao().insertCustomer(cust)
        val staleSnapshot = BackupManager.buildSnapshotJson(context, db)
        db.customerDao().deleteCustomer(cust)
        BackupManager.recordDeletion(context, "customers", cust.id, deletedAtMillis = now)

        assertTrue(
            SyncTimestampPolicy.isDeletedByTombstone(
                deletedAtMillis = BackupManager.getDeletedTimestamp(context, "customers", cust.id),
                incomingTimestampMillis = cust.lastModified
            )
        )
        BackupManager.restoreFromJson(
            context = context,
            database = db,
            rootJson = staleSnapshot,
            preserveNewerLocal = true,
            markDirtyOnAdopt = false
        )
        assertEquals(
            "Tombstoned customer must not be resurrected by stale JSON snapshot",
            null,
            db.customerDao().getCustomerById(cust.id)
        )

        // When remote Firestore doc is missing (remoteTs == null), non-seeded or unsynced records must push up
        assertTrue(
            SyncTimestampPolicy.shouldPushLocalToRemote(
                localTs = 0L,
                remoteTs = null,
                localUnsynced = true
            )
        )
        assertTrue(
            SyncTimestampPolicy.shouldPushLocalToRemote(
                localTs = now,
                remoteTs = null,
                localUnsynced = false
            )
        )
        assertFalse(
            SyncTimestampPolicy.shouldPushLocalToRemote(
                localTs = 500L,
                remoteTs = null,
                localUnsynced = false
            )
        )
    }

    @Test
    fun workOrderTombstones_propagateViaRecentDeletedIdsAndBlockStaleResurrection() = runBlocking {
        val t0 = 1_766_300_000_000L
        val woOld = com.example.data.model.WorkOrder(
            id = "wo_del_1",
            customerId = "cust_1",
            customerName = "Bayshore Pool",
            category = "Pump / Motor Repair",
            status = "OPEN",
            estimate = 350.0,
            createdAt = t0,
            lastModified = t0
        )
        val woLive = com.example.data.model.WorkOrder(
            id = "wo_keep_2",
            customerId = "cust_2",
            customerName = "Harbor Club",
            category = "Filter Service",
            status = "COMPLETED",
            estimate = 2547.0,
            createdAt = t0 + 1_000L,
            lastModified = t0 + 1_000L
        )
        val woRecreated = com.example.data.model.WorkOrder(
            id = "wo_recreated_3",
            customerId = "cust_3",
            customerName = "Clearwater HOA",
            category = "Salt Cell",
            status = "OPEN",
            estimate = 473.08,
            createdAt = t0 + 10_000L,
            lastModified = t0 + 10_000L
        )

        BackupManager.recordDeletion(context, "work_orders", "wo_older", deletedAtMillis = t0 + 500L, queueForCloud = false)
        BackupManager.recordDeletion(context, "work_orders", woOld.id, deletedAtMillis = t0 + 2_000L, queueForCloud = false)

        val recentIds = BackupManager.getRecentDeletedIds(context, "work_orders", limit = 10)
        assertEquals(listOf(woOld.id, "wo_older"), recentIds)

        val remoteArray = com.example.data.model.WorkOrderJsonCodec.toJsonArrayString(listOf(woOld, woLive))
        val merged = repo.mergeWorkOrdersJsonById(localJson = remoteArray, remoteJson = remoteArray)
        assertEquals(listOf(woLive.id), merged.map { it.id })

        // Remote tombstones prune matching older orders, but preserve strictly newer local recreations
        repo.ingestRemoteWorkOrderTombstones(
            remoteDeletedIds = listOf(woRecreated.id, "wo_remote_del"),
            remoteUpdatedAt = t0 + 5_000L,
            localOrders = listOf(woRecreated)
        )
        assertTrue(BackupManager.getDeletedTimestamp(context, "work_orders", "wo_remote_del") >= t0 + 5_000L)
        assertEquals(0L, BackupManager.getDeletedTimestamp(context, "work_orders", woRecreated.id))
    }

    @Test
    fun applyJsonFromDesktop_marksAdoptedEntitiesDirtyForCloudSync() = runBlocking {
        val now = 1_766_400_000_000L
        val payload = org.json.JSONObject().apply {
            put("isLiveWifiPush", true)
            put(
                "customers",
                org.json.JSONArray().put(
                    org.json.JSONObject().apply {
                        put("id", "cust_wifi_1")
                        put("name", "Desktop Synced Pool")
                        put("address", "777 Coastal Blvd")
                        put("lastModified", now)
                    }
                )
            )
            put(
                "chemicals",
                org.json.JSONArray().put(
                    org.json.JSONObject().apply {
                        put("id", "chem_wifi_1")
                        put("name", "Liquid Chlorine")
                        put("quantity", 25.0)
                        put("lastRestocked", now)
                    }
                )
            )
        }

        val applied = repo.applyJsonFromDesktop(payload)
        assertTrue(applied)
        val savedCust = db.customerDao().getCustomerById("cust_wifi_1")
        assertNotNull(savedCust)
        assertEquals(SyncStatus.PENDING_SYNC, savedCust!!.syncStatus)
        assertTrue(BackupManager.isEntityCloudDirty(context, "chemicals", "chem_wifi_1"))
    }

    @Test
    fun confirmedCloudIds_trackPerAccountBaselineAndClearOnDeletion() {
        val uidA = "uid_alpha"
        val uidB = "uid_beta"

        BackupManager.replaceCloudConfirmedIds(context, uidA, "customers", listOf("cust_1", "cust_2"))
        BackupManager.addCloudConfirmedIds(context, uidA, "invoices", listOf("inv_1"))
        BackupManager.replaceCloudConfirmedIds(context, uidB, "customers", listOf("cust_other"))

        assertTrue(BackupManager.isCloudConfirmedId(context, uidA, "customers", "cust_1"))
        assertTrue(BackupManager.isCloudConfirmedId(context, uidA, "customers", "cust_2"))
        assertFalse(BackupManager.isCloudConfirmedId(context, uidA, "customers", "cust_unconfirmed_13"))
        assertFalse(BackupManager.isCloudConfirmedId(context, uidB, "customers", "cust_1"))
        assertTrue(BackupManager.isCloudConfirmedId(context, uidA, "invoices", "inv_1"))

        BackupManager.recordDeletion(context, "customers", "cust_2", deletedAtMillis = 1_766_500_000_000L, queueForCloud = true)
        assertFalse(
            "Recording a deletion must clear confirmed cloud baseline for that record",
            BackupManager.isCloudConfirmedId(context, uidA, "customers", "cust_2")
        )
        assertTrue(
            "Unrelated confirmed records in the same collection remain confirmed",
            BackupManager.isCloudConfirmedId(context, uidA, "customers", "cust_1")
        )
    }

    @Test
    fun monthlyBillingPlanner_preservesDistinctCustomAndRepairInvoicesMentioningMonthlyOrMonthYear() {
        val decFirst = MonthlyBillingPlanner.firstOfMonthMillis(2026, 11) // December 2026
        val customer = Customer(
            id = "cust_custom_inv_1",
            tenantId = TenantConstants.FOUNDING_TENANT_ID,
            name = "Harbor View Pool",
            phone = "813-555-0190",
            email = "harbor@example.com",
            address = "12 Harbor Rd",
            latitude = 27.95,
            longitude = -82.45,
            monthlyRate = 195.0,
            lastModified = decFirst
        )

        val canonicalMonthly = Invoice(
            id = "inv_monthly_cust_custom_inv_1_2026_12",
            tenantId = TenantConstants.FOUNDING_TENANT_ID,
            invoiceNumber = "INV-202612-1001",
            customerId = customer.id,
            customerName = customer.name,
            customerEmail = customer.email,
            amount = 195.0,
            description = "Monthly Pool Service — December 2026 — ${customer.name}",
            issueDate = decFirst,
            dueDate = decFirst + 14L * 86_400_000L,
            status = "PAID",
            paidDate = decFirst + 86_400_000L,
            lastModified = decFirst + 86_400_000L
        )
        val duplicateMonthly = canonicalMonthly.copy(
            id = "inv_dup_monthly_legacy",
            invoiceNumber = "INV-202612-9999",
            status = "PENDING",
            paidDate = null,
            lastModified = decFirst
        )
        val customRepairWithMonthYear = Invoice(
            id = "inv_repair_salt_cell",
            tenantId = TenantConstants.FOUNDING_TENANT_ID,
            invoiceNumber = "INV-2026-2001",
            customerId = customer.id,
            customerName = customer.name,
            customerEmail = customer.email,
            amount = 473.08,
            description = "Salt Cell Replacement — December 2026",
            issueDate = decFirst + 3L * 86_400_000L,
            dueDate = decFirst + 17L * 86_400_000L,
            status = "PENDING",
            lastModified = decFirst + 3L * 86_400_000L
        )
        val customFilterWithMonthlyWord = Invoice(
            id = "inv_repair_filter_cleaning",
            tenantId = TenantConstants.FOUNDING_TENANT_ID,
            invoiceNumber = "INV-2026-2002",
            customerId = customer.id,
            customerName = customer.name,
            customerEmail = customer.email,
            amount = 240.0,
            description = "Cartridge Filter Acid Wash (separate from monthly bill)",
            issueDate = decFirst + 5L * 86_400_000L,
            dueDate = decFirst + 19L * 86_400_000L,
            status = "PAID",
            paidDate = decFirst + 6L * 86_400_000L,
            lastModified = decFirst + 6L * 86_400_000L
        )

        assertTrue(MonthlyBillingPlanner.isMonthlyServiceInvoice(canonicalMonthly))
        assertFalse(MonthlyBillingPlanner.isMonthlyServiceInvoice(customRepairWithMonthYear))
        assertFalse(MonthlyBillingPlanner.isMonthlyServiceInvoice(customFilterWithMonthlyWord))

        val duplicates = MonthlyBillingPlanner.findDuplicateInvoices(
            invoices = listOf(
                canonicalMonthly,
                duplicateMonthly,
                customRepairWithMonthYear,
                customFilterWithMonthlyWord
            ),
            customers = listOf(customer)
        )
        assertEquals(listOf(duplicateMonthly.id), duplicates.map { it.id })
    }

    @Test
    fun mergeAllFromAutoBackupAfterUpdate_preservesNonFoundingInvoiceTenantId() = runBlocking {
        val now = 1_766_600_000_000L
        val customTenant = "tenant_coastal_pools"
        val inv = Invoice(
            id = "inv_tenant_preserve_1",
            tenantId = customTenant,
            invoiceNumber = "INV-2026-8888",
            customerId = "cust_tenant_1",
            customerName = "Coastal Lagoon",
            customerEmail = "coastal@example.com",
            amount = 220.0,
            issueDate = now,
            dueDate = now + 14L * 86_400_000L,
            status = "OVERDUE",
            lastModified = now
        )
        db.invoiceDao().insertInvoice(inv)
        BackupManager.createAutoBackup(context, db)

        val freshDb = Room.inMemoryDatabaseBuilder(context, PoolDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            clearTestPrefs()
            val merged = BackupManager.mergeAllFromAutoBackupAfterUpdate(context, freshDb)
            assertTrue(merged > 0)
            val restored = freshDb.invoiceDao().getInvoiceById(inv.id)
            assertNotNull(restored)
            assertEquals(customTenant, restored?.tenantId)
        } finally {
            freshDb.close()
        }
    }

    @Test
    fun buildSnapshotJson_excludesTombstonedInvoicesAndEmitsColonTombstones() = runBlocking {
        val now = 1_766_700_000_000L
        val seededTombstonedInv = Invoice(
            id = "inv_1001",
            tenantId = TenantConstants.FOUNDING_TENANT_ID,
            invoiceNumber = "INV-2026-1001",
            customerId = "cust_1",
            customerName = "Sample Pool",
            customerEmail = "sample@example.com",
            amount = 185.0,
            issueDate = 1L,
            dueDate = 2L,
            status = "PAID",
            syncStatus = SyncStatus.SYNCED,
            lastModified = 1L
        )
        val liveInv = Invoice(
            id = "inv_live_200",
            tenantId = TenantConstants.FOUNDING_TENANT_ID,
            invoiceNumber = "INV-2026-200",
            customerId = "cust_2",
            customerName = "Real Pool",
            customerEmail = "real@example.com",
            amount = 295.0,
            issueDate = now,
            dueDate = now + 14L * 86_400_000L,
            status = "PAID",
            syncStatus = SyncStatus.SYNCED,
            lastModified = now
        )
        db.invoiceDao().insertInvoice(seededTombstonedInv)
        db.invoiceDao().insertInvoice(liveInv)

        BackupManager.recordDeletion(context, "invoices", seededTombstonedInv.id, deletedAtMillis = now)
        BackupManager.recordDeletion(context, "reports", "rep_del_9", deletedAtMillis = now)

        val snapshot = BackupManager.buildSnapshotJson(context, db)
        val invArr = snapshot.getJSONArray("invoices")
        val exportedIds = (0 until invArr.length()).map { invArr.getJSONObject(it).getString("id") }
        assertEquals(listOf("inv_live_200"), exportedIds)

        val tombstones = snapshot.getJSONObject("deleted_tombstones")
        assertTrue(tombstones.optLong("invoices:inv_1001", 0L) >= now)
        assertTrue(tombstones.optLong("service_reports:rep_del_9", 0L) >= now)
        assertTrue(tombstones.optLong("reports:rep_del_9", 0L) >= now)

        assertTrue(
            SyncTimestampPolicy.isDeletedByTombstone(
                deletedAtMillis = BackupManager.getDeletedTimestamp(context, "invoices", "inv_1001"),
                incomingTimestampMillis = seededTombstonedInv.lastModified
            )
        )
        assertFalse(
            SyncTimestampPolicy.shouldPushLocalToRemote(
                localTs = seededTombstonedInv.lastModified,
                remoteTs = null,
                localUnsynced = false
            )
        )
    }
}
