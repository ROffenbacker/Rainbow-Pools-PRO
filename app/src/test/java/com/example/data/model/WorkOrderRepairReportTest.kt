package com.example.data.model

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PoolDatabase
import com.example.data.repository.PoolRepository
import com.example.util.GeminiPoolService
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WorkOrderRepairReportTest {

    private lateinit var context: Context
    private lateinit var db: PoolDatabase
    private lateinit var repository: PoolRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(
                context,
                FirebaseOptions.Builder()
                    .setApplicationId("com.example.app")
                    .setProjectId("demo-test-project")
                    .setApiKey("fake-api-key")
                    .build()
            )
        }
        (context as? com.example.PoolApplication)?.repository?.close()
        File(context.filesDir, "crm_auto_backup.json").delete()
        context.getSharedPreferences("company_settings", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("initial_seed_completed", true)
            .remove("desktop_work_orders")
            .commit()
        db = Room.inMemoryDatabaseBuilder(context, PoolDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = PoolRepository(context, db)
    }

    @After
    fun tearDown() {
        repository.close()
        db.close()
        File(context.filesDir, "crm_auto_backup.json").delete()
    }

    @Test
    fun `completing or billing repair fails unless dedicated service report has work details and photos`() = runBlocking {
        val initial = WorkOrder(
            id = "wo_pump_101",
            customerId = "cust_1",
            customerName = "Crystal Cove",
            category = "Pump / Motor Repair",
            assignedTechnician = "Robert Offenbacker",
            estimate = 265.0,
            status = "OPEN",
            notes = "Leaking shaft seal on VS pump"
        )
        assertTrue(repository.upsertWorkOrder(initial).isSuccess)

        // Attempt to mark COMPLETED via upsertWorkOrder without photos -> rejected
        val prematureComplete = repository.upsertWorkOrder(initial.copy(status = "COMPLETED"))
        assertTrue(prematureComplete.isFailure)

        // Attempt to complete repair report with workPerformed only (0 photos) -> rejected
        val noPhotoReport = initial.effectiveReport().copy(
            workPerformed = "Replaced shaft seal",
            photos = emptyList()
        )
        val noPhotoResult = repository.saveRepairServiceReport(
            workOrderId = initial.id,
            report = noPhotoReport,
            markWorkOrderComplete = true
        )
        assertTrue(noPhotoResult.isFailure)

        // Draft save with 1 photo succeeds while staying IN_PROGRESS
        val draftWithPhoto = noPhotoReport.copy(
            photos = listOf("data:image/jpeg;base64,/9j/4AAQSkZJRgABAQAAAQABAAD/")
        )
        val draftResult = repository.saveRepairServiceReport(
            workOrderId = initial.id,
            report = draftWithPhoto,
            markWorkOrderComplete = false
        )
        assertTrue(draftResult.isSuccess)
        assertEquals("IN_PROGRESS", draftResult.getOrNull()?.status)

        // Complete with both workPerformed + photo -> succeeds, gets separate wo_rep_ ID, leaves weekly stops/reports untouched
        val completeResult = repository.saveRepairServiceReport(
            workOrderId = initial.id,
            report = draftWithPhoto,
            markWorkOrderComplete = true
        )
        assertTrue(completeResult.isSuccess)
        val completedWo = completeResult.getOrNull()!!
        assertEquals("COMPLETED", completedWo.status)
        assertEquals("wo_rep_wo_pump_101", completedWo.effectiveReport().id)
        assertEquals(1, completedWo.effectiveReport().photos.size)
        assertTrue(completedWo.isRepairReportCompleteReady())

        // Ensure weekly service_reports and route_stops were NOT mutated
        assertTrue(db.serviceReportDao().getAllReportsDirect().isEmpty())
        assertTrue(db.routeStopDao().getAllStopsDirect().isEmpty())
    }

    @Test
    fun `workOrderJsonCodec round-trips assigned serviceReport and photos cleanly`() {
        val wo = WorkOrder(
            id = "wo_heater_7",
            customerId = "cust_7",
            customerName = "Suncoast Villa",
            category = "Heater Repair",
            priority = "High",
            assignedTechnician = "Alex Rivera",
            estimate = 410.0,
            status = "COMPLETED",
            notes = "Replace thermal regulator",
            serviceReport = WorkOrderServiceReport(
                id = "wo_rep_wo_heater_7",
                workOrderId = "wo_heater_7",
                customerId = "cust_7",
                customerName = "Suncoast Villa",
                category = "Heater Repair",
                technicianName = "Alex Rivera",
                workPerformed = "Installed new brass thermal regulator and verified 104F rise",
                partsReplaced = "Pentair MasterTemp thermal regulator kit",
                equipmentTested = true,
                customerNotified = true,
                photos = listOf("data:image/jpeg;base64,AAA", "data:image/jpeg;base64,BBB"),
                completedAt = 1700000000000L
            )
        )
        val raw = WorkOrderJsonCodec.toJsonArrayString(listOf(wo))
        val parsed = WorkOrderJsonCodec.fromJsonArrayString(raw)
        assertEquals(1, parsed.size)
        val restored = parsed.first()
        assertEquals("COMPLETED", restored.status)
        assertEquals("wo_rep_wo_heater_7", restored.effectiveReport().id)
        assertEquals(2, restored.effectiveReport().photos.size)
        assertTrue(restored.effectiveReport().equipmentTested)
        assertFalse(restored.missingCompletionRequirements().isNotEmpty())
    }

    @Test
    fun `buildRouteEvapPrompt handles percent symbols safely without crashing`() {
        val stops = listOf(
            Customer(
                id = "c_pct",
                name = "100% Pure Pool & 50% Spa",
                phone = "555-0199",
                email = "pure@example.com",
                address = "99% Chlorine Blvd #20%B, Tampa, FL",
                latitude = 27.95,
                longitude = -82.45,
                poolGallons = 22500,
                poolType = "Saltwater"
            )
        )
        val prompt = GeminiPoolService().buildRouteEvapPrompt("Tuesday", stops)
        assertTrue(prompt.contains("22,500"))
        assertTrue(prompt.contains("100% Pure Pool"))
        assertTrue(prompt.contains("Tuesday"))
    }

    @Test
    fun `archived work orders move out of active filter and pipeline metrics while keeping report intact`() = runBlocking {
        val openWo = WorkOrder(
            id = "wo_open_1",
            customerId = "cust_1",
            customerName = "Marcus & Elena",
            category = "Filter Service",
            estimate = 120.0,
            status = "OPEN"
        )
        val billedWo = WorkOrder(
            id = "wo_billed_2",
            customerId = "cust_2",
            customerName = "Suncoast Villa",
            category = "Salt Cell Service",
            estimate = 350.0,
            status = "BILLED",
            serviceReport = WorkOrderServiceReport(
                id = "wo_rep_wo_billed_2",
                workOrderId = "wo_billed_2",
                customerId = "cust_2",
                customerName = "Suncoast Villa",
                category = "Salt Cell Service",
                technicianName = "Robert Offenbacker",
                workPerformed = "Acid washed salt cell",
                photos = listOf("data:image/jpeg;base64,AAA")
            )
        )
        assertTrue(repository.upsertWorkOrder(openWo).isSuccess)
        assertTrue(repository.upsertWorkOrder(billedWo).isSuccess)

        // Archive the billed work order
        val archivedResult = repository.upsertWorkOrder(billedWo.copy(status = "ARCHIVED"))
        assertTrue(archivedResult.isSuccess)
        val archivedWo = archivedResult.getOrNull()!!
        assertEquals("ARCHIVED", archivedWo.status)
        assertEquals(1, archivedWo.effectiveReport().photos.size)

        // Default "ALL" (Active) hides ARCHIVED; "ARCHIVED" shows only archived tickets
        assertTrue(openWo.matchesStatusFilter("ALL"))
        assertFalse(archivedWo.matchesStatusFilter("ALL"))
        assertTrue(archivedWo.matchesStatusFilter("ARCHIVED"))
        assertFalse(openWo.matchesStatusFilter("ARCHIVED"))

        val summary = WorkOrder.computeSummary(listOf(openWo, archivedWo))
        assertEquals(2, summary.totalCount)
        assertEquals(1, summary.nonArchivedCount)
        assertEquals(1, summary.archivedCount)
        assertEquals(120.0, summary.totalPipelineValue, 0.01)
        assertEquals(120.0, summary.activePipelineTotal, 0.01)

        // Updating repair report on an archived ticket preserves ARCHIVED status
        val updatedReportResult = repository.saveRepairServiceReport(
            workOrderId = archivedWo.id,
            report = archivedWo.effectiveReport().copy(partsReplaced = "O-ring kit"),
            markWorkOrderComplete = true
        )
        assertTrue(updatedReportResult.isSuccess)
        assertEquals("ARCHIVED", updatedReportResult.getOrNull()?.status)
    }
}
