package com.example.util

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PoolDatabase
import com.example.data.model.Customer
import com.example.data.model.RouteStop
import com.example.data.model.ServiceReport
import com.example.data.model.SyncStatus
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
class OfflineFieldSyncTest {

    private lateinit var context: Context
    private lateinit var db: PoolDatabase
    private lateinit var repo: PoolRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        (context as? com.example.PoolApplication)?.repository?.close()
        java.io.File(context.filesDir, "crm_auto_backup.json").delete()
        context.getSharedPreferences("offline_field_dispatch_cache", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("pool_sync_tombstones", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("sync_tombstones", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
            .edit()
            .clear()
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
    }

    @Test
    fun dailyDispatchCache_persistsOrderedStopsAndGateCodesOffline() = runBlocking {
        val c1 = Customer(
            id = "cust_alpha",
            name = "Elena Navarro",
            phone = "813-555-0101",
            email = "elena@example.com",
            address = "420 Bayshore Blvd, Tampa, FL",
            latitude = 27.9401,
            longitude = -82.4593,
            gateCode = "4821",
            petWarning = "Golden Retriever",
            serviceDayOfWeek = "Monday",
            stopOrder = 2,
            isActive = true
        )
        val c2 = Customer(
            id = "cust_beta",
            name = "Marcus Vance",
            phone = "813-555-0102",
            email = "marcus@example.com",
            address = "110 Harbor Island, Tampa, FL",
            latitude = 27.9420,
            longitude = -82.4510,
            gateCode = "9900",
            serviceDayOfWeek = "Monday",
            stopOrder = 1,
            isActive = true
        )
        val stop1 = RouteStop(
            id = "stop_cust_alpha",
            customerId = "cust_alpha",
            dayOfWeek = "Monday",
            stopOrder = 2,
            isCompleted = false
        )
        db.customerDao().insertCustomer(c1)
        db.customerDao().insertCustomer(c2)
        db.routeStopDao().insertStop(stop1)

        val status = repo.refreshDailyDispatchCache("Monday")
        assertEquals("Monday", status.cachedDay)
        assertEquals(2, status.stopCount)
        assertTrue(status.isCachedForToday)

        val snapshotJson = DailyDispatchCacheManager.getCachedDispatchSnapshotJson(context)
        assertNotNull(snapshotJson)
        assertTrue(snapshotJson!!.contains("4821"))
        assertTrue(snapshotJson.contains("Golden Retriever"))
        assertEquals(2, repo.syncInfo.value.cachedDispatchStopsCount)
    }

    @Test
    fun submitServiceReport_queuesReportAndPhotoOfflineAndPreventsSameDayDuplicates() = runBlocking {
        val now = 1_764_350_000_000L
        val customer = Customer(
            id = "cust_offline_1",
            name = "Sarah Jenkins",
            phone = "813-555-0103",
            email = "sarah@example.com",
            address = "742 Oak Ridge Dr, Tampa, FL",
            latitude = 27.9600,
            longitude = -82.4700,
            serviceDayOfWeek = "Tuesday",
            stopOrder = 1,
            isActive = true
        )
        db.customerDao().insertCustomer(customer)

        // Pre-existing legacy UUID report for the exact same customer on the same calendar day
        val legacyDup = ServiceReport(
            id = "rep_legacy_uuid_1234",
            customerId = customer.id,
            customerName = customer.name,
            address = customer.address,
            serviceTimestamp = now - 60_000L,
            pH = 7.6,
            freeChlorine = 2.0,
            photoUri = "file:///local/service_photos/legacy_proof.jpg",
            syncStatus = SyncStatus.SYNCED,
            lastModified = now - 60_000L
        )
        db.serviceReportDao().insertReport(legacyDup)

        // Technician completes/updates report offline (photo blank on second submit -> should inherit proof photo!)
        val offlineReport = ServiceReport(
            id = "rep_temp_retry_9999",
            customerId = customer.id,
            customerName = customer.name,
            address = customer.address,
            serviceTimestamp = now,
            pH = 7.4,
            freeChlorine = 3.5,
            technicianNotes = "Brushed walls and balanced pH offline",
            photoUri = "",
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = now
        )
        repo.submitServiceReport(offlineReport, markStopAsComplete = true)

        val allReports = db.serviceReportDao().getAllReportsDirect()
        assertEquals("Same-day duplicate must collapse into 1 canonical daily report", 1, allReports.size)

        val canonicalId = ServiceReportDeduplicator.canonicalDailyReportId(customer.id, now)
        val saved = allReports.first()
        assertEquals(canonicalId, saved.id)
        assertEquals(SyncStatus.PENDING_SYNC, saved.syncStatus)
        assertEquals(7.4, saved.pH, 0.001)
        assertEquals("file:///local/service_photos/legacy_proof.jpg", saved.photoUri)

        // Proof photo must be queued for compressed cloud upload
        val queuedPhotos = DailyDispatchCacheManager.getPendingPhotoUploads(context)
        assertEquals(1, queuedPhotos.size)
        assertEquals(canonicalId, queuedPhotos.first().reportId)

        // Route stop must be checked off locally
        val stops = db.routeStopDao().getStopsByCustomer(customer.id)
        assertTrue(stops.any { it.isCompleted })
    }

    @Test
    fun deduplicateServiceReports_mergesConcurrentMultiDeviceCollisionsAndTombstonesRedundantIds() = runBlocking {
        val baseTs = 1_764_360_000_000L
        val canonicalId = ServiceReportDeduplicator.canonicalDailyReportId("cust_sync_dup", baseTs)

        val olderWebReport = ServiceReport(
            id = "rep_web_uuid_aaa",
            customerId = "cust_sync_dup",
            customerName = "David Kim",
            address = "88 Palm Ct, Tampa, FL",
            serviceTimestamp = baseTs,
            pH = 7.8,
            freeChlorine = 1.5,
            photoUri = "file:///local/service_photos/pool_clean.jpg",
            technicianNotes = "Initial reading",
            syncStatus = SyncStatus.SYNCED,
            lastModified = baseTs
        )
        val newerOfflineMobileReport = ServiceReport(
            id = canonicalId,
            customerId = "cust_sync_dup",
            customerName = "David Kim",
            address = "88 Palm Ct, Tampa, FL",
            serviceTimestamp = baseTs + 300_000L,
            pH = 7.4,
            freeChlorine = 3.2,
            photoUri = "",
            technicianNotes = "Balanced after acid dose",
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = baseTs + 300_000L
        )

        db.serviceReportDao().insertReport(olderWebReport)
        db.serviceReportDao().insertReport(newerOfflineMobileReport)

        val removedCount = repo.deduplicateServiceReports(awaitCloud = false)
        assertEquals(1, removedCount)

        val remaining = db.serviceReportDao().getAllReportsDirect()
        assertEquals(1, remaining.size)
        val kept = remaining.first()
        assertEquals(canonicalId, kept.id)
        assertEquals(7.4, kept.pH, 0.001)
        assertEquals("Balanced after acid dose", kept.technicianNotes)
        assertEquals("file:///local/service_photos/pool_clean.jpg", kept.photoUri)

        // Redundant duplicate ID must have a deletion tombstone so it never resurrects on next pull
        assertTrue(BackupManager.getDeletedTimestamp(context, "service_reports", "rep_web_uuid_aaa") > 0L)
    }

    @Test
    fun offlineEmailQueue_enqueuesAndClearsCleanly() {
        DailyDispatchCacheManager.enqueueOfflineEmail(
            context = context,
            reportId = "rep_cust_1_20261128",
            customerEmail = "client@example.com",
            customerName = "Elena Navarro"
        )
        val queued = DailyDispatchCacheManager.getPendingEmailDispatches(context)
        assertEquals(1, queued.size)
        assertEquals("client@example.com", queued.first().customerEmail)

        DailyDispatchCacheManager.markOfflineEmailSent(context, "rep_cust_1_20261128")
        assertFalse(DailyDispatchCacheManager.getPendingEmailDispatches(context).any())
    }

    @Test
    fun offlineEmailQueue_tracksFailedMissingReportsSeparatelyPerTenant() {
        val tenantA = "tenant_alpha"
        val tenantB = "tenant_beta"

        DailyDispatchCacheManager.enqueueOfflineEmail(
            context = context,
            reportId = "rep_missing_1",
            customerEmail = "alpha@example.com",
            customerName = "Alpha Pool",
            tenantId = tenantA
        )
        DailyDispatchCacheManager.enqueueOfflineEmail(
            context = context,
            reportId = "rep_missing_1",
            customerEmail = "beta@example.com",
            customerName = "Beta Pool",
            tenantId = tenantB
        )

        DailyDispatchCacheManager.markOfflineEmailFailed(
            context = context,
            reportId = "rep_missing_1",
            reason = "Service report missing locally; email was not sent.",
            tenantId = tenantA
        )

        // Tenant A moved to failed queue with explicit reason; Tenant B untouched in pending queue
        assertTrue(DailyDispatchCacheManager.getPendingEmailDispatches(context, tenantA).isEmpty())
        val failedA = DailyDispatchCacheManager.getFailedEmailDispatches(context, tenantA)
        assertEquals(1, failedA.size)
        assertEquals("alpha@example.com", failedA.first().customerEmail)
        assertTrue(failedA.first().reason.contains("not sent"))

        assertEquals(1, DailyDispatchCacheManager.getPendingEmailDispatches(context, tenantB).size)
        assertTrue(DailyDispatchCacheManager.getFailedEmailDispatches(context, tenantB).isEmpty())

        DailyDispatchCacheManager.clearFailedOfflineEmail(context, "rep_missing_1", tenantA)
        assertTrue(DailyDispatchCacheManager.getFailedEmailDispatches(context, tenantA).isEmpty())
    }

    @Test
    fun reconcilePendingRouteReorders_preservesConflictedOpForReviewAndAllowsRetryOrDismiss(): Unit = runBlocking {
        val op = com.example.data.repository.QueuedDispatchOperation(
            operationId = "op_conflict_1",
            tenantId = "tenant_alpha",
            dayOfWeek = "Tuesday",
            serviceDate = "2026-12-22",
            technicianId = "tech_1",
            technicianName = "Alex Tech",
            expectedRevision = 2L,
            newRevision = 3L,
            orderedCustomerIds = listOf("c2", "c1"),
            queuedAtMillis = 1000L
        )
        repo.enqueueOfflineDispatchOperation(op)

        // 1. Stale cloud revision must preserve conflicted operation instead of silently dropping it
        val reconciledOnConflict = repo.reconcilePendingRouteReordersWithCloud { _, _ ->
            throw com.example.data.repository.StaleCloudRouteException(
                remoteRevision = 5L,
                remoteUpdatedAtMillis = 5000L
            )
        }
        assertEquals(0, reconciledOnConflict)
        assertEquals(com.example.data.repository.DispatchSyncState.CONFLICT_DETECTED, repo.dispatchSyncState.value)

        val alphaConflicts = repo.getDispatchConflicts("tenant_alpha")
        assertEquals(1, alphaConflicts.size)
        assertEquals(5L, alphaConflicts.first().remoteRevision)
        assertEquals(listOf("c2", "c1"), alphaConflicts.first().operation.orderedCustomerIds)
        assertTrue(repo.getDispatchConflicts("tenant_beta").isEmpty())

        // 2. Retrying against latest cloud revision rebases expectedRevision to 5 and clears the conflict
        var observedExpected = -1L
        var observedNew = -1L
        val retried = repo.retryDispatchConflictWithLatestRevision("op_conflict_1") { rebased, _ ->
            observedExpected = rebased.expectedRevision
            observedNew = rebased.newRevision
            6L
        }
        assertEquals(1, retried)
        assertEquals(5L, observedExpected)
        assertTrue(observedNew >= 6L)
        assertTrue(repo.getDispatchConflicts("tenant_alpha").isEmpty())
        assertEquals(com.example.data.repository.DispatchSyncState.CLOUD_CONFIRMED, repo.dispatchSyncState.value)

        // 3. Dismissing a conflict clears it cleanly without touching unrelated tenants
        repo.enqueueOfflineDispatchOperation(op.copy(operationId = "op_conflict_2"))
        repo.reconcilePendingRouteReordersWithCloud { _, _ ->
            throw com.example.data.repository.StaleCloudRouteException(remoteRevision = 8L, remoteUpdatedAtMillis = 8000L)
        }
        assertEquals(1, repo.getDispatchConflicts("tenant_alpha").size)
        repo.dismissDispatchConflict("op_conflict_2")
        assertTrue(repo.getDispatchConflicts("tenant_alpha").isEmpty())
    }

    @Test
    fun reconcilePendingRouteReorders_deduplicatesIdsAndIsolatesTenants(): Unit = runBlocking {
        db.customerDao().insertCustomer(
            Customer(
                id = "c1",
                tenantId = "tenant_alpha",
                name = "Alpha One",
                phone = "813-555-0201",
                email = "a1@example.com",
                address = "1 Alpha Way",
                latitude = 27.9401,
                longitude = -82.4593,
                serviceDayOfWeek = "Wednesday",
                stopOrder = 1,
                isActive = true
            )
        )
        db.customerDao().insertCustomer(
            Customer(
                id = "c2",
                tenantId = "tenant_alpha",
                name = "Alpha Two",
                phone = "813-555-0202",
                email = "a2@example.com",
                address = "2 Alpha Way",
                latitude = 27.9402,
                longitude = -82.4594,
                serviceDayOfWeek = "Wednesday",
                stopOrder = 2,
                isActive = true
            )
        )
        db.customerDao().insertCustomer(
            Customer(
                id = "c_other_tenant",
                tenantId = "tenant_beta",
                name = "Beta One",
                phone = "813-555-0203",
                email = "b1@example.com",
                address = "3 Beta Way",
                latitude = 27.9403,
                longitude = -82.4595,
                serviceDayOfWeek = "Wednesday",
                stopOrder = 1,
                isActive = true
            )
        )

        val op = com.example.data.repository.QueuedDispatchOperation(
            operationId = "op_dedup_1",
            tenantId = "tenant_alpha",
            dayOfWeek = "Wednesday",
            serviceDate = "2026-12-23",
            technicianId = "tech_1",
            technicianName = "Alex Tech",
            expectedRevision = 1L,
            newRevision = 2L,
            orderedCustomerIds = listOf("c2", "c1", "c2", "c_other_tenant", "c_missing"),
            queuedAtMillis = 2000L
        )
        repo.enqueueOfflineDispatchOperation(op)

        var committedIds: List<String> = emptyList()
        val reconciled = repo.reconcilePendingRouteReordersWithCloud { _, orderedCustomers ->
            committedIds = orderedCustomers.map { it.id }
            2L
        }

        assertEquals(1, reconciled)
        assertEquals(listOf("c2", "c1"), committedIds)
        assertTrue(repo.getQueuedDispatchOperations().isEmpty())
    }
}

