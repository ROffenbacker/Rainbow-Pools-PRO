package com.example.util

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PoolDatabase
import com.example.data.model.Customer
import com.example.data.model.Invoice
import com.example.data.model.ServiceReport
import com.example.data.repository.PoolRepository
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MonthlyBillingPlannerTest {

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
        File(context.filesDir, "crm_auto_backup.json").delete()
        db = Room.inMemoryDatabaseBuilder(context, PoolDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = PoolRepository(context, db)
        runBlocking {
            repository.awaitInitialization()
        }
        db.clearAllTables()
    }

    @After
    fun tearDown() {
        repository.close()
        db.close()
        File(context.filesDir, "crm_auto_backup.json").delete()
    }

    private fun monthMillis(year: Int, monthZeroBased: Int, day: Int = 5): Long {
        return Calendar.getInstance().apply {
            set(year, monthZeroBased, day, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun sampleCustomer(
        id: String,
        name: String,
        rate: Double = 185.0,
        active: Boolean = true
    ) = Customer(
        id = id,
        name = name,
        phone = "555-0100",
        email = "$id@example.com",
        address = "100 Pool Ln, Valrico, FL",
        latitude = 27.95,
        longitude = -82.45,
        monthlyRate = rate,
        serviceDayOfWeek = "Monday",
        isActive = active
    )

    @Test
    fun `service reports never generate per-visit invoices and monthly billing bills once per month`() = runBlocking {
        val c1 = sampleCustomer("cust_1", "Alice Pool", rate = 175.0, active = true)
        val c2 = sampleCustomer("cust_2", "Bob Pool", rate = 210.0, active = true)
        val cInactive = sampleCustomer("cust_3", "Paused Customer", rate = 160.0, active = false)
        val cZero = sampleCustomer("cust_4", "Comp Pool", rate = 0.0, active = true)

        db.customerDao().insertCustomers(listOf(c1, c2, cInactive, cZero))

        // Log multiple weekly service reports in the same month — must NOT create per-visit invoices
        val oct5 = monthMillis(2026, Calendar.OCTOBER, 5)
        val oct12 = monthMillis(2026, Calendar.OCTOBER, 12)
        repository.submitServiceReport(
            ServiceReport(
                id = "rep_visit_1",
                customerId = c1.id,
                customerName = c1.name,
                address = c1.address,
                serviceTimestamp = oct5
            ),
            markStopAsComplete = false
        )
        repository.submitServiceReport(
            ServiceReport(
                id = "rep_visit_2",
                customerId = c1.id,
                customerName = c1.name,
                address = c1.address,
                serviceTimestamp = oct12
            ),
            markStopAsComplete = false
        )
        assertTrue(
            "Completing service visits must not create per-visit invoices",
            db.invoiceDao().getAllInvoicesDirect().isEmpty()
        )

        // Generate October monthly invoices -> should create exactly 2 (c1 + c2), skip inactive/zero
        val firstRun = repository.generateMonthlyInvoices(nowMillis = oct5)
        assertEquals("October 2026", firstRun.monthLabel)
        assertEquals(2, firstRun.createdInvoices.size)
        assertEquals(0, firstRun.skippedAlreadyBilledCount)
        assertEquals(2, db.invoiceDao().getAllInvoicesDirect().size)
        assertTrue(firstRun.createdInvoices.all { it.description.contains("Monthly Pool Service — October 2026") })

        // Calling generateMonthlyInvoices again in October creates 0 duplicates
        val duplicateRun = repository.generateMonthlyInvoices(nowMillis = oct12)
        assertEquals(0, duplicateRun.createdInvoices.size)
        assertEquals(2, duplicateRun.skippedAlreadyBilledCount)
        assertEquals(2, db.invoiceDao().getAllInvoicesDirect().size)

        // Next month (November) bills both active customers cleanly once again
        val nov3 = monthMillis(2026, Calendar.NOVEMBER, 3)
        val novemberRun = repository.generateMonthlyInvoices(nowMillis = nov3)
        assertEquals("November 2026", novemberRun.monthLabel)
        assertEquals(2, novemberRun.createdInvoices.size)
        assertEquals(0, novemberRun.skippedAlreadyBilledCount)
        assertEquals(4, db.invoiceDao().getAllInvoicesDirect().size)
    }

    @Test
    fun `repair invoice in same month does not block monthly recurring invoice`() {
        val c1 = sampleCustomer("cust_1", "Alice Pool", rate = 175.0, active = true)
        val c2 = sampleCustomer("cust_2", "Bob Pool", rate = 200.0, active = true)
        val oct8 = monthMillis(2026, Calendar.OCTOBER, 8)

        val existingInvoices = listOf(
            // One-off repair invoice for Alice in October — should NOT block her monthly bill
            Invoice(
                id = "inv_repair_1",
                invoiceNumber = "INV-1001",
                customerId = c1.id,
                customerName = c1.name,
                customerEmail = c1.email,
                amount = 145.0,
                issueDate = oct8,
                dueDate = oct8 + 86400000L * 14,
                description = "Filter Clean & Cartridges Replacement"
            ),
            // Bob already got a monthly service invoice in October — MUST be skipped
            Invoice(
                id = "inv_monthly_bob",
                invoiceNumber = "INV-1002",
                customerId = c2.id,
                customerName = c2.name,
                customerEmail = c2.email,
                amount = 200.0,
                issueDate = oct8,
                dueDate = oct8 + 86400000L * 14,
                description = "Monthly Pool Service — October 2026"
            )
        )

        val preview = MonthlyBillingPlanner.buildPreview(
            customers = listOf(c1, c2),
            invoices = existingInvoices,
            nowMillis = oct8
        )
        assertEquals(listOf(c1), preview.customersDue)
        assertEquals(1, preview.alreadyBilledCount)
        assertEquals(175.0, preview.totalAmount, 0.01)
    }

    @Test
    fun `monthly invoices always anchor issueDate to the first of the month with canonical IDs`() = runBlocking {
        val c1 = sampleCustomer("cust_anchor_1", "Lagoon Oasis", rate = 195.0, active = true)
        db.customerDao().insertCustomer(c1)

        val midMonth = monthMillis(2026, Calendar.DECEMBER, 18)
        val result = repository.generateMonthlyInvoices(nowMillis = midMonth)
        assertEquals(1, result.createdInvoices.size)

        val created = result.createdInvoices.first()
        val cal = Calendar.getInstance().apply { timeInMillis = created.issueDate }
        assertEquals(2026, cal.get(Calendar.YEAR))
        assertEquals(Calendar.DECEMBER, cal.get(Calendar.MONTH))
        assertEquals(1, cal.get(Calendar.DAY_OF_MONTH))
        assertEquals("inv_monthly_cust_anchor_1_2026_12", created.id)
    }

    @Test
    fun `deduplicateDuplicateInvoices removes duplicated monthly invoices while keeping paid invoice and distinct repair bills`() = runBlocking {
        val c1 = sampleCustomer("cust_dup_1", "Coral Oasis", rate = 185.0, active = true)
        db.customerDao().insertCustomer(c1)

        val oct1 = MonthlyBillingPlanner.firstOfMonthMillis(2026, Calendar.OCTOBER)
        val oct10 = monthMillis(2026, Calendar.OCTOBER, 10)

        val pendingDup = Invoice(
            id = "inv_pending_old",
            invoiceNumber = "INV-9001",
            customerId = c1.id,
            customerName = c1.name,
            customerEmail = c1.email,
            amount = 185.0,
            issueDate = oct10,
            dueDate = oct10 + 86400000L * 14,
            status = "PENDING",
            description = "Monthly Pool Service — October 2026",
            lastModified = oct10
        )
        val paidWinner = Invoice(
            id = "inv_monthly_cust_dup_1_2026_10",
            invoiceNumber = "INV-202610-DUP1",
            customerId = c1.id,
            customerName = c1.name,
            customerEmail = c1.email,
            amount = 185.0,
            issueDate = oct1,
            dueDate = oct1 + 86400000L * 14,
            paidDate = oct10,
            status = "PAID",
            description = "Monthly Pool Service — October 2026",
            lastModified = oct1
        )
        val repairBill = Invoice(
            id = "inv_repair_keep",
            invoiceNumber = "INV-9002",
            customerId = c1.id,
            customerName = c1.name,
            customerEmail = c1.email,
            amount = 95.0,
            issueDate = oct10,
            dueDate = oct10 + 86400000L * 14,
            status = "PENDING",
            description = "Salt Cell Cleaning",
            lastModified = oct10
        )
        db.invoiceDao().insertInvoices(listOf(pendingDup, paidWinner, repairBill))

        val removed = repository.deduplicateDuplicateInvoices()
        assertEquals(1, removed)

        val remaining = db.invoiceDao().getAllInvoicesDirect()
        assertEquals(2, remaining.size)
        assertTrue(remaining.any { it.id == paidWinner.id && it.status == "PAID" })
        assertTrue(remaining.any { it.id == repairBill.id })
        assertTrue(remaining.none { it.id == pendingDup.id })
    }

    @Test
    fun `deleting a monthly invoice tombstones canonical monthly id so auto-billing never resurrects it`() = runBlocking {
        val c1 = sampleCustomer("cust_del_1", "Lagoon Villas", rate = 190.0, active = true)
        db.customerDao().insertCustomer(c1)

        val nov1 = MonthlyBillingPlanner.firstOfMonthMillis(2026, Calendar.NOVEMBER)
        val legacyMonthly = Invoice(
            id = "inv_legacy_nov_1",
            invoiceNumber = "INV-1101",
            customerId = c1.id,
            customerName = c1.name,
            customerEmail = c1.email,
            amount = 190.0,
            issueDate = nov1,
            dueDate = nov1 + 14L * 86_400_000L,
            status = "PENDING",
            description = "Monthly Pool Service — November 2026",
            lastModified = nov1
        )
        db.invoiceDao().insertInvoice(legacyMonthly)

        repository.deleteInvoice(legacyMonthly)

        val canonicalId = MonthlyBillingPlanner.canonicalMonthlyInvoiceId(c1.id, 2026, Calendar.NOVEMBER)
        assertTrue(
            "Deleting legacy monthly invoice must tombstone canonical monthly ID too",
            BackupManager.getDeletedTimestamp(context, "invoices", canonicalId) > 0L
        )
        val rerun = repository.generateMonthlyInvoices(
            dueDays = 14,
            nowMillis = monthMillis(2026, Calendar.NOVEMBER, 21),
            respectDeletedCanonicalIds = true
        )
        assertEquals(0, rerun.createdInvoices.size)
        assertTrue(db.invoiceDao().getAllInvoicesDirect().isEmpty())
    }

    @Test
    fun `unidentified unknown customer invoices are never falsely deduplicated together`() {
        val nov1 = MonthlyBillingPlanner.firstOfMonthMillis(2026, Calendar.NOVEMBER)
        val unlinkedOne = Invoice(
            id = "inv_unlinked_1",
            invoiceNumber = "INV-U1",
            customerId = "",
            customerName = "",
            customerEmail = "",
            amount = 185.0,
            issueDate = nov1,
            dueDate = nov1 + 14L * 86_400_000L,
            status = "PAID",
            description = "Monthly Pool Service",
            lastModified = nov1
        )
        val unlinkedTwo = Invoice(
            id = "inv_unlinked_2",
            invoiceNumber = "INV-U2",
            customerId = "",
            customerName = "",
            customerEmail = "",
            amount = 185.0,
            issueDate = nov1,
            dueDate = nov1 + 14L * 86_400_000L,
            status = "PENDING",
            description = "Monthly Pool Service",
            lastModified = nov1
        )
        val dups = MonthlyBillingPlanner.findDuplicateInvoices(
            invoices = listOf(unlinkedOne, unlinkedTwo),
            customers = emptyList()
        )
        assertTrue("Invoices without identifiable customer keys must not be merged/deleted", dups.isEmpty())
    }
}
