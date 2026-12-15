package com.example.data.local

import android.content.Context
import android.util.Base64
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.Customer
import com.example.data.model.Invoice
import com.example.data.model.ServiceReport
import com.example.data.model.SyncStatus
import com.example.data.model.TenantConstants
import com.example.data.model.WorkOrder
import com.example.data.model.WorkOrderJsonCodec
import com.example.data.model.WorkOrderServiceReport
import com.example.util.DatabaseScalingHelper
import kotlinx.coroutines.flow.first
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DatabaseScaling100AccountsTest {

    private lateinit var context: Context
    private lateinit var db: PoolDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, PoolDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `120 customer accounts with 1200 reports and 250 invoices query accurately with 90d window and paging`() = runBlocking {
        val tenantId = TenantConstants.FOUNDING_TENANT_ID
        val now = System.currentTimeMillis()
        val dayMs = 24L * 60L * 60L * 1000L
        val days = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday")

        // 1. Insert 120 customers across 5 service days (24 stops/day)
        val customers = (1..120).map { idx ->
            val day = days[(idx - 1) % days.size]
            val order = ((idx - 1) / days.size) + 1
            Customer(
                id = "cust_scale_$idx",
                name = "Pool Account #$idx",
                phone = "(813) 555-%04d".format(idx),
                email = "account$idx@example.com",
                address = "$idx Bayshore Blvd, Tampa, FL",
                latitude = 27.90 + (idx * 0.001),
                longitude = -82.45 - (idx * 0.001),
                serviceDayOfWeek = day,
                stopOrder = order,
                tenantId = tenantId,
                syncStatus = SyncStatus.SYNCED,
                lastModified = now - (10 * dayMs)
            )
        }
        db.customerDao().insertCustomers(customers)

        val mondayRoute = db.customerDao().getCustomersForDayForTenant(tenantId, "Monday").first()
        assertEquals(24, mondayRoute.size)
        assertEquals(1, mondayRoute.first().stopOrder)
        assertEquals(24, mondayRoute.last().stopOrder)

        // 2. Insert 1,200 service reports (10 per customer: 5 within last 90d, 5 archived >120d)
        val reports = buildList {
            for (cIdx in 1..120) {
                for (rIdx in 1..10) {
                    val ageDays = if (rIdx <= 5) rIdx * 7L else 120L + (rIdx * 7L)
                    add(
                        ServiceReport(
                            id = "rep_${cIdx}_$rIdx",
                            customerId = "cust_scale_$cIdx",
                            customerName = "Pool Account #$cIdx",
                            address = "$cIdx Bayshore Blvd, Tampa, FL",
                            serviceTimestamp = now - (ageDays * dayMs),
                            tenantId = tenantId,
                            syncStatus = SyncStatus.SYNCED,
                            lastModified = now - (ageDays * dayMs)
                        )
                    )
                }
            }
        }
        db.serviceReportDao().insertReports(reports)

        val cutoff90d = DatabaseScalingHelper.computeHistoryWindowStartMillis(90, now)
        val recentReports = db.serviceReportDao().getRecentServiceReportsForTenant(tenantId, cutoff90d).first()
        val totalReportCount = db.serviceReportDao().getReportCountForTenant(tenantId).first()
        assertEquals(1200, totalReportCount)
        assertEquals(600, recentReports.size)

        // Verify per-customer pagination returns newest first cleanly
        val page1 = db.serviceReportDao().getReportsForCustomerPagedForTenant(tenantId, "cust_scale_1", limit = 4, offset = 0)
        val page2 = db.serviceReportDao().getReportsForCustomerPagedForTenant(tenantId, "cust_scale_1", limit = 4, offset = 4)
        assertEquals(4, page1.size)
        assertEquals(4, page2.size)
        assertTrue(page1.first().serviceTimestamp > page1.last().serviceTimestamp)
        assertTrue(page1.last().serviceTimestamp > page2.first().serviceTimestamp)

        // 3. Insert 250 invoices: 120 recent PAID + 120 archived (>120d) PAID + 10 archived (>120d) OVERDUE
        val invoices = buildList {
            for (i in 1..120) {
                add(
                    Invoice(
                        id = "inv_recent_$i",
                        invoiceNumber = "INV-R-$i",
                        customerId = "cust_scale_$i",
                        customerName = "Pool Account #$i",
                        customerEmail = "account$i@example.com",
                        amount = 175.0,
                        issueDate = now - (15 * dayMs),
                        dueDate = now - (1 * dayMs),
                        status = "PAID",
                        tenantId = tenantId
                    )
                )
                add(
                    Invoice(
                        id = "inv_old_paid_$i",
                        invoiceNumber = "INV-OP-$i",
                        customerId = "cust_scale_$i",
                        customerName = "Pool Account #$i",
                        customerEmail = "account$i@example.com",
                        amount = 175.0,
                        issueDate = now - (150 * dayMs),
                        dueDate = now - (136 * dayMs),
                        status = "PAID",
                        tenantId = tenantId
                    )
                )
            }
            for (i in 1..10) {
                add(
                    Invoice(
                        id = "inv_old_overdue_$i",
                        invoiceNumber = "INV-OO-$i",
                        customerId = "cust_scale_$i",
                        customerName = "Pool Account #$i",
                        customerEmail = "account$i@example.com",
                        amount = 225.0,
                        issueDate = now - (140 * dayMs),
                        dueDate = now - (126 * dayMs),
                        status = "OVERDUE",
                        tenantId = tenantId
                    )
                )
            }
        }
        db.invoiceDao().insertInvoices(invoices)

        val totalInvoices = db.invoiceDao().getInvoiceCountForTenant(tenantId).first()
        val windowedInvoices = db.invoiceDao().getRecentOrOpenInvoicesForTenant(tenantId, cutoff90d).first()
        assertEquals(250, totalInvoices)
        // Must include all 120 recent PAID + all 10 old OVERDUE (130 total), excluding 120 old PAID
        assertEquals(130, windowedInvoices.size)
        assertEquals(10, windowedInvoices.count { it.status == "OVERDUE" })
    }

    @Test
    fun `composite indexes exist in sqlite_master after schema creation`() {
        val indexNames = mutableSetOf<String>()
        db.openHelper.readableDatabase.query("SELECT name FROM sqlite_master WHERE type = 'index'").use { cursor ->
            while (cursor.moveToNext()) {
                indexNames += cursor.getString(0)
            }
        }
        val expectedIndexes = listOf(
            "index_customers_tenant_day_active_order",
            "index_customers_tenant_syncStatus",
            "index_service_reports_tenant_cust_time",
            "index_service_reports_tenant_time",
            "index_service_reports_tenant_syncStatus",
            "index_water_chemistry_tenant_cust_time",
            "index_water_chemistry_tenant_time",
            "index_invoices_tenant_cust_issue",
            "index_invoices_tenant_status_issue",
            "index_invoices_tenant_issue",
            "index_route_stops_tenant_day_order",
            "index_route_stops_tenant_customer",
            "index_customers_tenant_active_name",
            "index_customers_tenant_tech_day",
            "index_chemical_inventory_tenant_cat_name",
            "index_chemical_inventory_tenant_location",
            "index_technicians_tenant_active_lead_name",
            "index_invoices_tenant_syncStatus",
            "index_route_stops_tenant_syncStatus",
            "index_water_chemistry_tenant_syncStatus",
            "index_bodies_of_water_tenant_syncStatus"
        )
        for (idx in expectedIndexes) {
            assertTrue("Expected composite index '$idx' to exist in sqlite_master", idx in indexNames)
        }
    }

    @Test
    fun `MIGRATION_10_11 adds composite indexes non-destructively on existing v10 database`() = runBlocking {
        val dbName = "migration_v10_v11_${System.currentTimeMillis()}.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()
        if (dbFile.exists()) dbFile.delete()

        val helperConfig = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(10) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    val sqDb = db
                    // Start from minimal v4 base + run v10 chain to produce an exact v10 DB
                    sqDb.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `customers` (
                            `id` TEXT NOT NULL, `name` TEXT NOT NULL, `phone` TEXT NOT NULL, `email` TEXT NOT NULL,
                            `address` TEXT NOT NULL, `latitude` REAL NOT NULL, `longitude` REAL NOT NULL,
                            `gateCode` TEXT NOT NULL, `petWarning` TEXT NOT NULL, `poolGallons` INTEGER NOT NULL,
                            `poolType` TEXT NOT NULL, `surfaceType` TEXT NOT NULL, `equipmentNotes` TEXT NOT NULL,
                            `notes` TEXT NOT NULL, `monthlyRate` REAL NOT NULL, `serviceDayOfWeek` TEXT NOT NULL,
                            `stopOrder` INTEGER NOT NULL, `assignedTechnician` TEXT NOT NULL, `isActive` INTEGER NOT NULL,
                            `syncStatus` TEXT NOT NULL, `lastModified` INTEGER NOT NULL, PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    sqDb.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `route_stops` (
                            `id` TEXT NOT NULL, `customerId` TEXT NOT NULL, `dayOfWeek` TEXT NOT NULL,
                            `stopOrder` INTEGER NOT NULL, `isCompleted` INTEGER NOT NULL, `completedAt` INTEGER,
                            `notes` TEXT NOT NULL, `syncStatus` TEXT NOT NULL, `lastModified` INTEGER NOT NULL,
                            PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    sqDb.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `service_reports` (
                            `id` TEXT NOT NULL, `customerId` TEXT NOT NULL, `customerName` TEXT NOT NULL,
                            `address` TEXT NOT NULL, `serviceTimestamp` INTEGER NOT NULL, `technicianName` TEXT NOT NULL,
                            `freeChlorine` REAL NOT NULL, `totalChlorine` REAL NOT NULL, `pH` REAL NOT NULL,
                            `totalAlkalinity` INTEGER NOT NULL, `calciumHardness` INTEGER NOT NULL, `cyanuricAcid` INTEGER NOT NULL,
                            `saltPpm` INTEGER NOT NULL, `waterTempF` INTEGER NOT NULL, `waterClarity` TEXT NOT NULL,
                            `liquidChlorineOz` REAL NOT NULL, `muriaticAcidOz` REAL NOT NULL, `trichlorTabsCount` INTEGER NOT NULL,
                            `shockLbs` REAL NOT NULL, `bakingSodaLbs` REAL NOT NULL, `saltLbs` REAL NOT NULL,
                            `algaecideOz` REAL NOT NULL, `skimmerBasketsEmptied` INTEGER NOT NULL, `pumpBasketEmptied` INTEGER NOT NULL,
                            `surfaceSkimmed` INTEGER NOT NULL, `wallsBrushed` INTEGER NOT NULL, `vacuumedOrRoboticChecked` INTEGER NOT NULL,
                            `filterBackwashed` INTEGER NOT NULL, `filterPressurePsi` INTEGER NOT NULL, `equipmentInspected` INTEGER NOT NULL,
                            `gateLockedOnDeparture` INTEGER NOT NULL, `technicianNotes` TEXT NOT NULL, `photoProofLabel` TEXT NOT NULL,
                            `photoUri` TEXT NOT NULL, `sentToCustomerTimestamp` INTEGER, `syncStatus` TEXT NOT NULL,
                            `lastModified` INTEGER NOT NULL, PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    sqDb.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `invoices` (
                            `id` TEXT NOT NULL, `invoiceNumber` TEXT NOT NULL, `customerId` TEXT NOT NULL,
                            `customerName` TEXT NOT NULL, `customerEmail` TEXT NOT NULL, `amount` REAL NOT NULL,
                            `issueDate` INTEGER NOT NULL, `dueDate` INTEGER NOT NULL, `status` TEXT NOT NULL,
                            `description` TEXT NOT NULL, `stripeCheckoutUrl` TEXT NOT NULL, `stripePaymentIntentId` TEXT NOT NULL,
                            `paymentMethod` TEXT NOT NULL, `paidDate` INTEGER, `syncStatus` TEXT NOT NULL,
                            `lastModified` INTEGER NOT NULL, PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    sqDb.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `stripe_config` (
                            `id` INTEGER NOT NULL, `stripeAccountId` TEXT NOT NULL, `publishableKey` TEXT NOT NULL,
                            `secretKey` TEXT NOT NULL, `isConnected` INTEGER NOT NULL, `isLiveMode` INTEGER NOT NULL,
                            `autoInvoicingEnabled` INTEGER NOT NULL, `sendReceiptOnPayment` INTEGER NOT NULL,
                            `biometricLockEnabled` INTEGER NOT NULL, `masterPin` TEXT NOT NULL, `companyName` TEXT NOT NULL,
                            `companyEmail` TEXT NOT NULL, `companyPhone` TEXT NOT NULL, `syncStatus` TEXT NOT NULL,
                            PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    sqDb.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `technicians` (
                            `id` TEXT NOT NULL, `name` TEXT NOT NULL, `pin` TEXT NOT NULL, `phone` TEXT NOT NULL,
                            `email` TEXT NOT NULL, `truckNumber` TEXT NOT NULL, `assignedDays` TEXT NOT NULL,
                            `isActive` INTEGER NOT NULL, `isLead` INTEGER NOT NULL, PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    sqDb.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `chemical_inventory` (
                            `id` TEXT NOT NULL, `name` TEXT NOT NULL, `category` TEXT NOT NULL,
                            `quantity` REAL NOT NULL, `unit` TEXT NOT NULL, `reorderThreshold` REAL NOT NULL,
                            `location` TEXT NOT NULL, `lastRestocked` INTEGER NOT NULL, PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    PoolDatabase.MIGRATION_4_10.migrate(sqDb)
                    sqDb.version = 10
                    sqDb.execSQL(
                        "INSERT INTO customers (id, name, phone, email, address, latitude, longitude, gateCode, petWarning, poolGallons, poolType, surfaceType, equipmentNotes, notes, monthlyRate, serviceDayOfWeek, stopOrder, assignedTechnician, isActive, syncStatus, lastModified, tenantId, propertyType, commercialFacilityName, pumpRoomCode) VALUES ('cust_v10_keep', 'V10 Chlorine Customer', '555', 'a@b.com', '123 Main', 27.9, -82.4, '', '', 15000, 'Chlorine', 'Plaster', '', '', 180.0, 'Monday', 1, 'Robert', 1, 'SYNCED', 1700000000000, 'tenant_rainbow_pools', 'RESIDENTIAL', '', '')"
                    )
                    sqDb.execSQL(
                        "INSERT INTO chemical_inventory (id, name, category, quantity, unit, reorderThreshold, location, lastRestocked, tenantId, unitCost) VALUES ('chem_v10', 'Liquid Chlorine', 'Sanitizer', 30.0, 'Gallons', 5.0, 'Truck #1', 1700000000000, 'tenant_rainbow_pools', 1.97)"
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        val rawHelper = FrameworkSQLiteOpenHelperFactory().create(helperConfig)
        rawHelper.writableDatabase.close()
        rawHelper.close()

        val migrated = Room.databaseBuilder(context, PoolDatabase::class.java, dbName)
            .addMigrations(
                PoolDatabase.MIGRATION_10_11,
                PoolDatabase.MIGRATION_11_12,
                PoolDatabase.MIGRATION_12_13,
                PoolDatabase.MIGRATION_13_14,
                PoolDatabase.MIGRATION_14_15,
                PoolDatabase.MIGRATION_15_16
            )
            .allowMainThreadQueries()
            .build()

        try {
            val cust = migrated.customerDao().getCustomerById("cust_v10_keep")
            assertEquals("V10 Chlorine Customer", cust?.name)
            assertEquals("", cust?.assignedTechnicianId)
            val chem = migrated.chemicalDao().getAllChemicalsList().first { it.id == "chem_v10" }
            assertEquals(30.0, chem.quantity, 0.001)
        } finally {
            migrated.close()
            dbFile.delete()
        }
    }

    @Test
    fun `MIGRATION_12_13 upgrades existing v12 database to v13 adding assignedTechnicianId and serviceDurationMinutes without data loss`() = runBlocking {
        val dbName = "migration_v12_v13_${System.currentTimeMillis()}.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()
        if (dbFile.exists()) dbFile.delete()

        val helperConfig = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(12) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    val sqDb = db
                    sqDb.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `customers` (
                            `id` TEXT NOT NULL, `name` TEXT NOT NULL, `phone` TEXT NOT NULL, `email` TEXT NOT NULL,
                            `address` TEXT NOT NULL, `latitude` REAL NOT NULL, `longitude` REAL NOT NULL,
                            `gateCode` TEXT NOT NULL, `petWarning` TEXT NOT NULL, `poolGallons` INTEGER NOT NULL,
                            `poolType` TEXT NOT NULL, `surfaceType` TEXT NOT NULL, `equipmentNotes` TEXT NOT NULL,
                            `notes` TEXT NOT NULL, `monthlyRate` REAL NOT NULL, `serviceDayOfWeek` TEXT NOT NULL,
                            `stopOrder` INTEGER NOT NULL, `assignedTechnician` TEXT NOT NULL, `isActive` INTEGER NOT NULL,
                            `syncStatus` TEXT NOT NULL, `lastModified` INTEGER NOT NULL, PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    sqDb.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `route_stops` (
                            `id` TEXT NOT NULL, `customerId` TEXT NOT NULL, `dayOfWeek` TEXT NOT NULL,
                            `stopOrder` INTEGER NOT NULL, `isCompleted` INTEGER NOT NULL, `completedAt` INTEGER,
                            `notes` TEXT NOT NULL, `syncStatus` TEXT NOT NULL, `lastModified` INTEGER NOT NULL,
                            PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    sqDb.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `service_reports` (
                            `id` TEXT NOT NULL, `customerId` TEXT NOT NULL, `customerName` TEXT NOT NULL,
                            `address` TEXT NOT NULL, `serviceTimestamp` INTEGER NOT NULL, `technicianName` TEXT NOT NULL,
                            `freeChlorine` REAL NOT NULL, `totalChlorine` REAL NOT NULL, `pH` REAL NOT NULL,
                            `totalAlkalinity` INTEGER NOT NULL, `calciumHardness` INTEGER NOT NULL, `cyanuricAcid` INTEGER NOT NULL,
                            `saltPpm` INTEGER NOT NULL, `waterTempF` INTEGER NOT NULL, `waterClarity` TEXT NOT NULL,
                            `liquidChlorineOz` REAL NOT NULL, `muriaticAcidOz` REAL NOT NULL, `trichlorTabsCount` INTEGER NOT NULL,
                            `shockLbs` REAL NOT NULL, `bakingSodaLbs` REAL NOT NULL, `saltLbs` REAL NOT NULL,
                            `algaecideOz` REAL NOT NULL, `skimmerBasketsEmptied` INTEGER NOT NULL, `pumpBasketEmptied` INTEGER NOT NULL,
                            `surfaceSkimmed` INTEGER NOT NULL, `wallsBrushed` INTEGER NOT NULL, `vacuumedOrRoboticChecked` INTEGER NOT NULL,
                            `filterBackwashed` INTEGER NOT NULL, `filterPressurePsi` INTEGER NOT NULL, `equipmentInspected` INTEGER NOT NULL,
                            `gateLockedOnDeparture` INTEGER NOT NULL, `technicianNotes` TEXT NOT NULL, `photoProofLabel` TEXT NOT NULL,
                            `photoUri` TEXT NOT NULL, `sentToCustomerTimestamp` INTEGER, `syncStatus` TEXT NOT NULL,
                            `lastModified` INTEGER NOT NULL, PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    sqDb.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `invoices` (
                            `id` TEXT NOT NULL, `invoiceNumber` TEXT NOT NULL, `customerId` TEXT NOT NULL,
                            `customerName` TEXT NOT NULL, `customerEmail` TEXT NOT NULL, `amount` REAL NOT NULL,
                            `issueDate` INTEGER NOT NULL, `dueDate` INTEGER NOT NULL, `status` TEXT NOT NULL,
                            `description` TEXT NOT NULL, `stripeCheckoutUrl` TEXT NOT NULL, `stripePaymentIntentId` TEXT NOT NULL,
                            `paymentMethod` TEXT NOT NULL, `paidDate` INTEGER, `syncStatus` TEXT NOT NULL,
                            `lastModified` INTEGER NOT NULL, PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    sqDb.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `stripe_config` (
                            `id` INTEGER NOT NULL, `stripeAccountId` TEXT NOT NULL, `publishableKey` TEXT NOT NULL,
                            `secretKey` TEXT NOT NULL, `isConnected` INTEGER NOT NULL, `isLiveMode` INTEGER NOT NULL,
                            `autoInvoicingEnabled` INTEGER NOT NULL, `sendReceiptOnPayment` INTEGER NOT NULL,
                            `biometricLockEnabled` INTEGER NOT NULL, `masterPin` TEXT NOT NULL, `companyName` TEXT NOT NULL,
                            `companyEmail` TEXT NOT NULL, `companyPhone` TEXT NOT NULL, `syncStatus` TEXT NOT NULL,
                            PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    sqDb.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `technicians` (
                            `id` TEXT NOT NULL, `name` TEXT NOT NULL, `pin` TEXT NOT NULL, `phone` TEXT NOT NULL,
                            `email` TEXT NOT NULL, `truckNumber` TEXT NOT NULL, `assignedDays` TEXT NOT NULL,
                            `isActive` INTEGER NOT NULL, `isLead` INTEGER NOT NULL, PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    sqDb.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `chemical_inventory` (
                            `id` TEXT NOT NULL, `name` TEXT NOT NULL, `category` TEXT NOT NULL,
                            `quantity` REAL NOT NULL, `unit` TEXT NOT NULL, `reorderThreshold` REAL NOT NULL,
                            `location` TEXT NOT NULL, `lastRestocked` INTEGER NOT NULL, PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    PoolDatabase.MIGRATION_1_12.migrate(sqDb)
                    sqDb.version = 12
                    sqDb.execSQL(
                        "INSERT INTO customers (id, name, phone, email, address, latitude, longitude, gateCode, petWarning, poolGallons, poolType, surfaceType, equipmentNotes, notes, monthlyRate, serviceDayOfWeek, stopOrder, assignedTechnician, isActive, syncStatus, lastModified, tenantId, propertyType, commercialFacilityName, pumpRoomCode) VALUES ('cust_v12_existing', 'V12 Existing Pool', '555', 'v12@b.com', '500 Palm Ave', 27.93, -82.25, '', '', 18000, 'Saltwater', 'Pebble', '', '', 195.0, 'Monday', 1, 'Robert Offenbacker', 1, 'SYNCED', 1730000000000, 'tenant_rainbow_pools', 'RESIDENTIAL', '', '')"
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        val rawHelper = FrameworkSQLiteOpenHelperFactory().create(helperConfig)
        rawHelper.writableDatabase.close()
        rawHelper.close()

        val migrated = Room.databaseBuilder(context, PoolDatabase::class.java, dbName)
            .addMigrations(PoolDatabase.MIGRATION_12_13, PoolDatabase.MIGRATION_13_14, PoolDatabase.MIGRATION_14_15, PoolDatabase.MIGRATION_15_16)
            .allowMainThreadQueries()
            .build()

        try {
            val cust = migrated.customerDao().getCustomerById("cust_v12_existing")
            assertEquals("V12 Existing Pool", cust?.name)
            assertEquals("", cust?.assignedTechnicianId)
        } finally {
            migrated.close()
            dbFile.delete()
        }
    }

    @Test
    fun `chunked batch partitioning and delta sync selection minimize Firestore writes`() {
        val ops = (1..1050).toList()
        val chunks = DatabaseScalingHelper.partitionForBatchCommit(ops)
        assertEquals(3, chunks.size)
        assertEquals(400, chunks[0].size)
        assertEquals(400, chunks[1].size)
        assertEquals(250, chunks[2].size)

        data class SampleDoc(val id: String, val lastModified: Long, val dirty: Boolean = false)
        val docs = listOf(
            SampleDoc("a", 1_000L),
            SampleDoc("b", 2_000L),
            SampleDoc("c", 3_500L),
            SampleDoc("d", 1_500L, dirty = true)
        )

        // First backup (watermark = 0) includes everything
        val firstRun = DatabaseScalingHelper.selectDeltaRecords(
            records = docs,
            lastSyncedTimestamp = 0L,
            forceFullSync = false,
            isUnsynced = { it.dirty },
            timestampSelector = { it.lastModified }
        )
        assertEquals(4, firstRun.size)

        // Incremental backup at watermark = 2_000L includes only newer ("c") + dirty ("d")
        val deltaRun = DatabaseScalingHelper.selectDeltaRecords(
            records = docs,
            lastSyncedTimestamp = 2_000L,
            forceFullSync = false,
            isUnsynced = { it.dirty },
            timestampSelector = { it.lastModified }
        )
        assertEquals(setOf("c", "d"), deltaRun.map { it.id }.toSet())
    }

    @Test
    fun `media guards externalize base64 photos to files and keep Firestore workOrdersJson under 1 MiB`() {
        // 1. Compact URIs pass untouched, oversized base64 stripped for cloud
        assertEquals(
            "https://storage.googleapis.com/bucket/pool1.jpg",
            DatabaseScalingHelper.sanitizePhotoUriForCloud("https://storage.googleapis.com/bucket/pool1.jpg")
        )
        val hugeInlinePhoto = "data:image/jpeg;base64," + "A".repeat(200_000)
        assertEquals("", DatabaseScalingHelper.sanitizePhotoUriForCloud(hugeInlinePhoto))

        // 2. Externalize real inline base64 bytes to local file:// URI
        val tinyBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte())
        val validDataUri = "data:image/jpeg;base64," + Base64.encodeToString(tinyBytes, Base64.NO_WRAP)
        val fileUri = DatabaseScalingHelper.externalizeInlinePhotoToFileUri(context, validDataUri, "rep_test")
        assertTrue(fileUri.startsWith("file://"))

        // 3. Oversized workOrdersJson gets inline base64 blobs stripped while preserving work orders & file/https URIs
        val bloatedOrder = WorkOrder(
            id = "wo_big_1",
            customerId = "cust_1",
            customerName = "Marcus Vance",
            category = "Pump / Motor Repair",
            status = "COMPLETED",
            serviceReport = WorkOrderServiceReport(
                id = "wo_rep_big_1",
                workOrderId = "wo_big_1",
                customerId = "cust_1",
                customerName = "Marcus Vance",
                category = "Pump / Motor Repair",
                technicianName = "Jake",
                workPerformed = "Replaced shaft seal",
                photos = listOf(hugeInlinePhoto, "file:///local/pump_ok.jpg")
            )
        )
        val rawJson = WorkOrderJsonCodec.toJsonArrayString(listOf(bloatedOrder))
        val safeCloudJson = DatabaseScalingHelper.sanitizeWorkOrdersJsonForCloud(rawJson)
        assertTrue(safeCloudJson.toByteArray(Charsets.UTF_8).size < DatabaseScalingHelper.MAX_WORK_ORDERS_CLOUD_JSON_BYTES)
        assertFalse(safeCloudJson.contains("data:image/jpeg;base64,AAAA"))
        val parsedBack = WorkOrderJsonCodec.fromJsonArrayString(safeCloudJson)
        assertEquals(1, parsedBack.size)
        assertEquals("Replaced shaft seal", parsedBack.first().serviceReport?.workPerformed)
        assertEquals(listOf("file:///local/pump_ok.jpg"), parsedBack.first().serviceReport?.photos)
    }

    @Test
    fun `pending sync COUNT queries and atomic BackupManager restoreFromJson process bulk updates accurately`() = runBlocking {
        val now = 1_765_000_000_000L
        val dayMs = 24L * 60L * 60L * 1000L

        db.customerDao().insertCustomers(
            listOf(
                Customer(
                    id = "c_sync_1",
                    name = "Synced Pool",
                    phone = "555-0001",
                    email = "s1@test.com",
                    address = "1 Main",
                    latitude = 27.95,
                    longitude = -82.45,
                    syncStatus = SyncStatus.SYNCED,
                    lastModified = now - 5 * dayMs
                ),
                Customer(
                    id = "c_sync_2",
                    name = "Pending Pool",
                    phone = "555-0002",
                    email = "s2@test.com",
                    address = "2 Main",
                    latitude = 27.95,
                    longitude = -82.45,
                    syncStatus = SyncStatus.PENDING_SYNC,
                    lastModified = now
                )
            )
        )

        db.serviceReportDao().insertReports(
            listOf(
                ServiceReport(
                    id = "rep_recent",
                    customerId = "c_sync_1",
                    customerName = "Synced Pool",
                    address = "1 Main",
                    serviceTimestamp = now - 2 * dayMs,
                    syncStatus = SyncStatus.PENDING_SYNC,
                    lastModified = now - 2 * dayMs
                ),
                ServiceReport(
                    id = "rep_historical",
                    customerId = "c_sync_1",
                    customerName = "Synced Pool",
                    address = "1 Main",
                    serviceTimestamp = now - 45 * dayMs,
                    syncStatus = SyncStatus.SYNCED,
                    lastModified = now - 45 * dayMs
                )
            )
        )

        assertEquals(1, db.customerDao().getPendingSyncCount())
        assertEquals(1, db.serviceReportDao().getPendingSyncCount())
        assertEquals(0, db.invoiceDao().getPendingSyncCount())
        assertEquals(0, db.routeStopDao().getPendingSyncCount())
        assertEquals(0, db.bodyOfWaterDao().getPendingSyncCount())
        assertEquals(0, db.waterChemistryDao().getPendingSyncCount())

        val activeWeekReports = db.serviceReportDao().getReportsSinceDirect(now - 8 * dayMs)
        assertEquals(listOf("rep_recent"), activeWeekReports.map { it.id })

        // Verify atomic restoreFromJson handles both priority updates and "service_reports" array key
        val incomingPayload = org.json.JSONObject().apply {
            put(
                "priority_edits",
                org.json.JSONObject().put("customers", org.json.JSONArray().put("c_sync_1"))
            )
            put(
                "customers",
                org.json.JSONArray().put(
                    org.json.JSONObject()
                        .put("id", "c_sync_1")
                        .put("name", "Synced Pool Updated via Web")
                        .put("phone", "555-0001")
                        .put("email", "s1@test.com")
                        .put("address", "1 Main")
                        .put("monthlyRate", 215.0)
                        .put("lastModified", now - 10 * dayMs) // Priority edit wins even with older client clock
                )
            )
            put(
                "service_reports",
                org.json.JSONArray().put(
                    org.json.JSONObject()
                        .put("id", "rep_field_scoped_1")
                        .put("customerId", "c_sync_1")
                        .put("customerName", "Synced Pool Updated via Web")
                        .put("address", "1 Main")
                        .put("serviceTimestamp", now)
                        .put("lastModified", now)
                )
            )
        }

        val applied = com.example.util.BackupManager.restoreFromJson(
            context = context,
            database = db,
            rootJson = incomingPayload,
            preserveNewerLocal = true
        )
        assertTrue(applied)
        val updatedCust = db.customerDao().getCustomerById("c_sync_1")
        assertEquals("Synced Pool Updated via Web", updatedCust?.name)
        assertEquals(215.0, updatedCust?.monthlyRate ?: 0.0, 0.001)
        assertEquals("rep_field_scoped_1", db.serviceReportDao().getReportById("rep_field_scoped_1")?.id)
    }
}
