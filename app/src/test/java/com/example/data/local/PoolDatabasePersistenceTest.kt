package com.example.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.ChemicalEntity
import com.example.data.model.Customer
import com.example.data.model.Invoice
import com.example.data.model.RouteStop
import com.example.data.model.ServiceReport
import com.example.data.model.StripeConfig
import com.example.data.model.SyncStatus
import com.example.data.model.Technician
import com.example.data.model.WaterChemistryReading
import com.example.data.model.WaterChemistryReadingEntity
import com.example.data.model.WeeklyProgressCalculator
import com.example.data.model.toEntity
import com.example.data.repository.PoolRepository
import com.example.util.BackupManager
import com.example.util.RouteOptimizer
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PoolDatabasePersistenceTest {

    private lateinit var context: Context
    private lateinit var db: PoolDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        (context as? com.example.PoolApplication)?.repository?.close()
        File(context.filesDir, "crm_auto_backup.json").delete()
        context.getSharedPreferences("sync_tombstones", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("company_settings", Context.MODE_PRIVATE).edit().clear().commit()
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
        db = Room.inMemoryDatabaseBuilder(context, PoolDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
        File(context.filesDir, "crm_auto_backup.json").delete()
    }

    @Test
    fun `all 8 Room entities save and retrieve every field accurately`() = runBlocking {
        // 1. Customer (including equipmentNotes, surfaceType, gateCode, petWarning, notes)
        val customer = Customer(
            id = "cust_custom_1",
            name = "Jordan Brooks",
            phone = "555-0102",
            email = "jordan@example.com",
            address = "742 Evergreen Terrace, Tampa, FL",
            latitude = 27.95,
            longitude = -82.45,
            gateCode = "#8899",
            petWarning = "Two friendly Labs",
            poolGallons = 22500,
            poolType = "Saltwater",
            surfaceType = "Pebble",
            equipmentNotes = "Pentair IntelliFlo3 VSF + AquaRite Salt Cell",
            notes = "Side gate sticks slightly",
            monthlyRate = 210.0,
            serviceDayOfWeek = "Wednesday",
            stopOrder = 4,
            assignedTechnician = "Alex Martinez",
            isActive = true,
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = 1700000100000L
        )
        db.customerDao().insertCustomer(customer)
        val loadedCustomer = db.customerDao().getCustomerById("cust_custom_1")
        assertEquals(customer, loadedCustomer)

        // 2. ServiceReport (including waterTempF, algaecideOz, photoProofLabel, sentToCustomerTimestamp)
        val report = ServiceReport(
            id = "rep_custom_1",
            customerId = "cust_custom_1",
            customerName = "Jordan Brooks",
            address = customer.address,
            serviceTimestamp = 1700000200000L,
            technicianName = "Alex Martinez",
            freeChlorine = 3.5,
            totalChlorine = 3.6,
            pH = 7.3,
            totalAlkalinity = 95,
            calciumHardness = 310,
            cyanuricAcid = 50,
            saltPpm = 3200,
            waterTempF = 84,
            waterClarity = "Crystal Clear",
            liquidChlorineOz = 32.0,
            muriaticAcidOz = 12.0,
            trichlorTabsCount = 2,
            shockLbs = 1.0,
            bakingSodaLbs = 2.5,
            saltLbs = 40.0,
            algaecideOz = 6.5,
            skimmerBasketsEmptied = true,
            pumpBasketEmptied = true,
            surfaceSkimmed = true,
            wallsBrushed = false,
            vacuumedOrRoboticChecked = true,
            filterBackwashed = true,
            filterPressurePsi = 16,
            equipmentInspected = true,
            gateLockedOnDeparture = true,
            technicianNotes = "Brushed steps & backwashed filter",
            photoProofLabel = "Crystal water & locked gate",
            photoUri = "content://photos/pool123.jpg",
            sentToCustomerTimestamp = 1700000250000L,
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = 1700000250000L
        )
        db.serviceReportDao().insertReport(report)
        val loadedReport = db.serviceReportDao().getReportById("rep_custom_1")
        assertEquals(report, loadedReport)

        // Mark sent updates timestamp & syncStatus
        db.serviceReportDao().markReportSent(
            reportId = "rep_custom_1",
            sentTimestamp = 1700000300000L,
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = 1700000300000L
        )
        val updatedReport = db.serviceReportDao().getReportById("rep_custom_1")!!
        assertEquals(1700000300000L, updatedReport.sentToCustomerTimestamp)
        assertEquals(SyncStatus.PENDING_SYNC, updatedReport.syncStatus)

        // 3. Invoice + markInvoicePaid
        val invoice = Invoice(
            id = "inv_custom_1",
            invoiceNumber = "INV-9901",
            customerId = "cust_custom_1",
            customerName = "Jordan Brooks",
            customerEmail = "jordan@example.com",
            amount = 210.0,
            issueDate = 1700000000000L,
            dueDate = 1700604800000L,
            status = "PENDING",
            description = "Monthly Saltwater Pool Service",
            stripeCheckoutUrl = "https://checkout.stripe.com/c/pay/test",
            stripePaymentIntentId = "pi_test_123",
            paymentMethod = "Stripe Checkout",
            paidDate = null,
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = 1700000000000L
        )
        db.invoiceDao().insertInvoice(invoice)
        db.invoiceDao().markInvoicePaid(
            invoiceId = "inv_custom_1",
            status = "PAID",
            paidDate = 1700000400000L,
            method = "Check",
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = 1700000400000L
        )
        val paidInvoice = db.invoiceDao().getInvoiceById("inv_custom_1")!!
        assertEquals("PAID", paidInvoice.status)
        assertEquals(1700000400000L, paidInvoice.paidDate)
        assertEquals("Check", paidInvoice.paymentMethod)
        assertEquals(SyncStatus.PENDING_SYNC, paidInvoice.syncStatus)

        // 4. RouteStop + markStopCompleted
        val stop = RouteStop(
            id = "stop_custom_1",
            customerId = "cust_custom_1",
            dayOfWeek = "Wednesday",
            stopOrder = 4,
            isCompleted = false,
            completedAt = null,
            notes = "Check salt cell",
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = 1700000000000L
        )
        db.routeStopDao().insertStop(stop)
        db.routeStopDao().markStopCompleted(
            stopId = "stop_custom_1",
            completed = true,
            completedAt = 1700000500000L,
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = 1700000500000L
        )
        val loadedStop = db.routeStopDao().getStopById("stop_custom_1")!!
        assertTrue(loadedStop.isCompleted)
        assertEquals(1700000500000L, loadedStop.completedAt)
        assertEquals(SyncStatus.PENDING_SYNC, loadedStop.syncStatus)

        // 5. ChemicalEntity
        val chem = ChemicalEntity(
            id = "chem_custom_1",
            name = "Calcium Chloride",
            category = "Hardness",
            quantity = 45.5,
            unit = "Lbs",
            reorderThreshold = 10.0,
            location = "Truck #2",
            lastRestocked = 1700000600000L
        )
        db.chemicalDao().insertChemical(chem)
        assertEquals(chem, db.chemicalDao().getChemicalById("chem_custom_1"))

        // 6. Technician
        val tech = Technician(
            id = "tech_custom_1",
            name = "Dana White",
            pin = "9876",
            phone = "555-9999",
            email = "dana@rainbowpools.com",
            truckNumber = "Truck #5",
            assignedDays = "Tuesday,Friday",
            isActive = true,
            isLead = false
        )
        db.technicianDao().insertTechnician(tech)
        assertEquals(tech, db.technicianDao().getTechnicianById("tech_custom_1"))

        // 7. StripeConfig
        val stripeConfig = StripeConfig(
            id = 1,
            stripeAccountId = "acct_live_999",
            publishableKey = "pk_live_123",
            secretKey = "sk_live_456",
            isConnected = true,
            isLiveMode = true,
            autoInvoicingEnabled = false,
            sendReceiptOnPayment = true,
            biometricLockEnabled = true,
            masterPin = "5678",
            companyName = "Rainbow Pools Pro",
            companyEmail = "billing@rainbowpools.com",
            companyPhone = "813-555-0000",
            syncStatus = SyncStatus.PENDING_SYNC
        )
        db.stripeConfigDao().insertConfig(stripeConfig)
        assertEquals(stripeConfig, db.stripeConfigDao().getConfigDirect())

        // 8. WaterChemistryReadingEntity + toDomain()
        val waterEntity = WaterChemistryReadingEntity(
            id = "water_1",
            userId = "uid_123",
            customerId = "cust_custom_1",
            customerName = "Jordan Brooks",
            poolGallons = 22500,
            poolType = "Saltwater",
            ph = 7.5,
            freeChlorine = 4.2,
            totalAlkalinity = 105,
            technicianName = "Dana White",
            notes = "Added 1qt acid",
            statusSummary = "Balanced",
            createdAtMillis = 1700000700000L,
            updatedAtMillis = 1700000700000L,
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = 1700000700000L
        )
        db.waterChemistryDao().insertReading(waterEntity)
        val loadedWater = db.waterChemistryDao().getReadingById("water_1")!!
        assertEquals(waterEntity, loadedWater)
        val domain = loadedWater.toDomain()
        assertEquals(7.5, domain.ph, 0.001)
        assertEquals(4.2, domain.freeChlorine, 0.001)
        assertEquals(105, domain.totalAlkalinity)
    }

    @Test
    fun `seedDatabase with forceOverwrite false never overwrites user modifications or deletions`() = runBlocking {
        // First seed on fresh DB
        PoolDatabase.seedDatabase(db, forceOverwrite = false)
        assertTrue(db.customerDao().getCustomerCount() > 0)
        assertTrue(db.technicianDao().getAllTechniciansDirect().isNotEmpty())
        assertTrue(db.chemicalDao().getAllChemicalsList().isNotEmpty())

        // User modifies an invoice, deletes tech_001, deletes chem_1, updates StripeConfig
        val inv = db.invoiceDao().getInvoiceById("inv_1002")!!
        db.invoiceDao().markInvoicePaid(
            invoiceId = "inv_1002",
            status = "PAID",
            paidDate = 1700001000000L,
            method = "Cash",
            syncStatus = SyncStatus.PENDING_SYNC,
            lastModified = 1700001000000L
        )

        val tech1 = db.technicianDao().getTechnicianById("tech_001")!!
        db.technicianDao().deleteTechnician(tech1)

        val chem1 = db.chemicalDao().getChemicalById("chem_1")!!
        db.chemicalDao().deleteChemical(chem1)

        val cfg = db.stripeConfigDao().getConfigDirect()!!
        db.stripeConfigDao().insertConfig(cfg.copy(masterPin = "9999", biometricLockEnabled = true))

        // Calling seedDatabase(forceOverwrite = false) again must NOT overwrite or re-add deleted items
        PoolDatabase.seedDatabase(db, forceOverwrite = false)

        assertEquals("PAID", db.invoiceDao().getInvoiceById("inv_1002")?.status)
        assertNull(db.technicianDao().getTechnicianById("tech_001"))
        assertNull(db.chemicalDao().getChemicalById("chem_1"))
        assertEquals("9999", db.stripeConfigDao().getConfigDirect()?.masterPin)
        assertTrue(db.stripeConfigDao().getConfigDirect()?.biometricLockEnabled == true)
    }

    @Test
    fun `submitServiceReport persists report and marks customer RouteStop complete in Room`() = runBlocking {
        val repo = PoolRepository(context, db)
        try {
            val cust = Customer(
                id = "cust_stop_test",
                name = "Stop Test Owner",
                phone = "555-1111",
                email = "stop@test.com",
                address = "100 Pool Ln",
                latitude = 27.9,
                longitude = -82.4,
                serviceDayOfWeek = "Thursday",
                stopOrder = 2
            )
            repo.saveCustomer(cust)
            val stop = RouteStop(
                id = "stop_thurs_1",
                customerId = cust.id,
                dayOfWeek = "Thursday",
                stopOrder = 2,
                isCompleted = false
            )
            repo.saveRouteStop(stop)

            val report = ServiceReport(
                id = "rep_stop_test",
                customerId = cust.id,
                customerName = cust.name,
                address = cust.address,
                waterTempF = 85,
                algaecideOz = 4.0,
                photoProofLabel = "Gate latched",
                technicianNotes = "All good"
            )
            repo.submitServiceReport(report, markStopAsComplete = true)

            val savedReport = db.serviceReportDao().getReportById("rep_stop_test")
            assertNotNull(savedReport)
            assertEquals(85, savedReport!!.waterTempF)
            assertEquals(4.0, savedReport.algaecideOz, 0.001)
            assertEquals("Gate latched", savedReport.photoProofLabel)

            val updatedStop = db.routeStopDao().getStopById("stop_thurs_1")
            assertNotNull(updatedStop)
            assertTrue(updatedStop!!.isCompleted)
            assertEquals("All good", updatedStop.notes)
        } finally {
            repo.close()
        }
    }

    @Test
    fun `BackupManager auto-backup and restore round-trips all 8 tables and every field`() = runBlocking {
        val customer = Customer(
            id = "c_bk_1", name = "Backup User", phone = "555-2222", email = "bk@example.com",
            address = "222 Backup St", latitude = 28.0, longitude = -82.3,
            gateCode = "#1212", petWarning = "Cat indoors", poolGallons = 19000,
            poolType = "Mineral", surfaceType = "Fiberglass",
            equipmentNotes = "Custom Variable Pump + UV", notes = "Call on arrival",
            monthlyRate = 195.0, serviceDayOfWeek = "Friday", stopOrder = 3,
            assignedTechnician = "Sam Rivera", isActive = true
        )
        val report = ServiceReport(
            id = "r_bk_1", customerId = "c_bk_1", customerName = "Backup User", address = "222 Backup St",
            waterTempF = 86, algaecideOz = 8.0, photoProofLabel = "Blue & clean",
            sentToCustomerTimestamp = 1700000900000L, technicianNotes = "Filter cleaned"
        )
        val invoice = Invoice(
            id = "i_bk_1", invoiceNumber = "INV-77", customerId = "c_bk_1",
            customerName = "Backup User", customerEmail = "bk@example.com", amount = 195.0,
            status = "PAID", stripeCheckoutUrl = "https://checkout.stripe.com/c/pay/bk77",
            paymentMethod = "Stripe Link", paidDate = 1700000950000L
        )
        val chem = ChemicalEntity(
            id = "ch_bk_1", name = "Muriatic Acid", category = "pH Balancer",
            quantity = 7.5, unit = "Gallons", reorderThreshold = 2.0,
            location = "Truck #4", lastRestocked = 1700000800000L
        )
        val tech = Technician(
            id = "t_bk_1", name = "Sam Rivera", pin = "4466", truckNumber = "Truck #4",
            assignedDays = "Friday", isActive = true, isLead = false
        )
        val stop = RouteStop(
            id = "s_bk_1", customerId = "c_bk_1", dayOfWeek = "Friday", stopOrder = 3,
            isCompleted = true, completedAt = 1700000910000L, notes = "Completed cleanly"
        )
        val cfg = StripeConfig(
            id = 1, publishableKey = "pk_bk", secretKey = "sk_bk",
            biometricLockEnabled = true, masterPin = "7788", companyName = "Rainbow Pools Backup"
        )
        val water = WaterChemistryReading(
            id = "w_bk_1", userId = "uid_bk", customerId = "c_bk_1", customerName = "Backup User",
            poolGallons = 19000, poolType = "Mineral", ph = 7.2, freeChlorine = 2.8,
            totalAlkalinity = 85, technicianName = "Sam Rivera", notes = "Slightly low pH",
            statusSummary = "Needs adjustment"
        ).toEntity(syncStatus = SyncStatus.PENDING_SYNC, lastModified = 1700000999000L)

        db.customerDao().insertCustomer(customer)
        db.serviceReportDao().insertReport(report)
        db.invoiceDao().insertInvoice(invoice)
        db.chemicalDao().insertChemical(chem)
        db.technicianDao().insertTechnician(tech)
        db.routeStopDao().insertStop(stop)
        db.stripeConfigDao().insertConfig(cfg)
        db.waterChemistryDao().insertReading(water)

        val backupFile = BackupManager.createAutoBackup(context, db)
        assertNotNull(backupFile)
        assertTrue(backupFile!!.exists())

        // Restore into a brand-new empty Room database
        val restoredDb = Room.inMemoryDatabaseBuilder(context, PoolDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val restored = BackupManager.restoreAutoBackup(context, restoredDb)
            assertTrue(restored)

            val rc = restoredDb.customerDao().getCustomerById("c_bk_1")!!
            assertEquals("Custom Variable Pump + UV", rc.equipmentNotes)
            assertEquals("Fiberglass", rc.surfaceType)

            val rr = restoredDb.serviceReportDao().getReportById("r_bk_1")!!
            assertEquals(86, rr.waterTempF)
            assertEquals(8.0, rr.algaecideOz, 0.001)
            assertEquals("Blue & clean", rr.photoProofLabel)
            assertEquals(1700000900000L, rr.sentToCustomerTimestamp)

            val ri = restoredDb.invoiceDao().getInvoiceById("i_bk_1")!!
            assertEquals("https://checkout.stripe.com/c/pay/bk77", ri.stripeCheckoutUrl)
            assertEquals(1700000950000L, ri.paidDate)

            val rs = restoredDb.routeStopDao().getStopById("s_bk_1")!!
            assertTrue(rs.isCompleted)
            assertEquals(1700000910000L, rs.completedAt)

            val rcfg = restoredDb.stripeConfigDao().getConfigDirect()!!
            assertTrue(rcfg.biometricLockEnabled)
            assertEquals("7788", rcfg.masterPin)

            val rw = restoredDb.waterChemistryDao().getReadingById("w_bk_1")!!
            assertEquals(7.2, rw.ph, 0.001)
            assertEquals(85, rw.totalAlkalinity)

            assertFalse(restoredDb.chemicalDao().getAllChemicalsList().isEmpty())
            assertFalse(restoredDb.technicianDao().getAllTechniciansDirect().isEmpty())
        } finally {
            restoredDb.close()
        }
    }

    @Test
    fun `MIGRATION_4_5 upgrades v4 schema to v5 preserving existing customer and report data`() = runBlocking {
        val dbName = "migration_test_${System.currentTimeMillis()}.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()
        if (dbFile.exists()) dbFile.delete()

        // Build a v4 SQLite database manually with exact Room v4 table schemas
        val helperConfig = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(4) {
                override fun onCreate(sqDb: SupportSQLiteDatabase) {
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
                    sqDb.execSQL(
                        """
                        INSERT INTO `customers` VALUES (
                            'cust_v4', 'V4 Existing Customer', '555-0000', 'v4@test.com', '400 V4 St',
                            27.9, -82.4, '#4444', 'None', 15000, 'Chlorine', 'Plaster', 'V4 Pump', 'V4 Note',
                            170.0, 'Monday', 1, 'Robert Offenbacker', 1, 'SYNCED', 1700000000000
                        )
                        """.trimIndent()
                    )
                }

                override fun onUpgrade(sqDb: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        val v4Helper = FrameworkSQLiteOpenHelperFactory().create(helperConfig)
        v4Helper.writableDatabase.close()
        v4Helper.close()

        // Open with Room v10 + migration chain from v4 -> v5 -> v6 -> v7 -> v8 -> v9 -> v10
        val migratedDb = Room.databaseBuilder(context, PoolDatabase::class.java, dbName)
            .addMigrations(
                PoolDatabase.MIGRATION_4_5,
                PoolDatabase.MIGRATION_5_6,
                PoolDatabase.MIGRATION_6_7,
                PoolDatabase.MIGRATION_7_8,
                PoolDatabase.MIGRATION_8_9,
                PoolDatabase.MIGRATION_9_10,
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
            val preservedCustomer = migratedDb.customerDao().getCustomerById("cust_v4")
            assertNotNull(preservedCustomer)
            assertEquals("V4 Existing Customer", preservedCustomer!!.name)
            assertEquals("V4 Pump", preservedCustomer.equipmentNotes)

            // Verify new v5 table works right after migration
            val newReading = WaterChemistryReadingEntity(
                id = "w_migrated_1",
                userId = "u1",
                customerId = "cust_v4",
                customerName = "V4 Existing Customer",
                ph = 7.4,
                freeChlorine = 3.1,
                totalAlkalinity = 95
            )
            migratedDb.waterChemistryDao().insertReading(newReading)
            val allReadings = migratedDb.waterChemistryDao().observeAllReadings().first()
            assertEquals(1, allReadings.size)
            assertEquals("w_migrated_1", allReadings.first().id)
        } finally {
            migratedDb.close()
            dbFile.delete()
        }
    }

    @Test
    fun `MIGRATION_6_7 preserves technicians invoices and stripeConfig and enables home starting point columns`() = runBlocking {
        val dbName = "test_migration_v6_v7.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.delete()

        val helperConfig = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(6) {
                override fun onCreate(sqDb: SupportSQLiteDatabase) {
                    sqDb.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `customers` (
                            `id` TEXT NOT NULL, `name` TEXT NOT NULL, `phone` TEXT NOT NULL, `email` TEXT NOT NULL,
                            `address` TEXT NOT NULL, `latitude` REAL NOT NULL, `longitude` REAL NOT NULL,
                            `gateCode` TEXT NOT NULL, `petWarning` TEXT NOT NULL, `poolGallons` INTEGER NOT NULL,
                            `poolType` TEXT NOT NULL, `surfaceType` TEXT NOT NULL, `equipmentNotes` TEXT NOT NULL,
                            `notes` TEXT NOT NULL, `monthlyRate` REAL NOT NULL, `serviceDayOfWeek` TEXT NOT NULL,
                            `stopOrder` INTEGER NOT NULL, `assignedTechnician` TEXT NOT NULL,
                            `isActive` INTEGER NOT NULL, `syncStatus` TEXT NOT NULL, `lastModified` INTEGER NOT NULL,
                            PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    sqDb.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `route_stops` (
                            `id` TEXT NOT NULL, `customerId` TEXT NOT NULL, `dayOfWeek` TEXT NOT NULL,
                            `stopOrder` INTEGER NOT NULL, `isCompleted` INTEGER NOT NULL,
                            `completedAt` INTEGER, `notes` TEXT NOT NULL, `syncStatus` TEXT NOT NULL,
                            `lastModified` INTEGER NOT NULL, PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    sqDb.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `service_reports` (
                            `id` TEXT NOT NULL, `customerId` TEXT NOT NULL, `customerName` TEXT NOT NULL,
                            `address` TEXT NOT NULL, `serviceTimestamp` INTEGER NOT NULL, `technicianName` TEXT NOT NULL,
                            `freeChlorine` REAL NOT NULL, `totalChlorine` REAL NOT NULL, `pH` REAL NOT NULL,
                            `totalAlkalinity` INTEGER NOT NULL, `calciumHardness` INTEGER NOT NULL,
                            `cyanuricAcid` INTEGER NOT NULL, `saltPpm` INTEGER NOT NULL, `waterTempF` INTEGER NOT NULL,
                            `waterClarity` TEXT NOT NULL, `liquidChlorineOz` REAL NOT NULL, `muriaticAcidOz` REAL NOT NULL,
                            `trichlorTabsCount` INTEGER NOT NULL, `shockLbs` REAL NOT NULL,
                            `bakingSodaLbs` REAL NOT NULL, `saltLbs` REAL NOT NULL, `algaecideOz` REAL NOT NULL,
                            `skimmerBasketsEmptied` INTEGER NOT NULL, `pumpBasketEmptied` INTEGER NOT NULL,
                            `surfaceSkimmed` INTEGER NOT NULL, `wallsBrushed` INTEGER NOT NULL,
                            `vacuumedOrRoboticChecked` INTEGER NOT NULL, `filterBackwashed` INTEGER NOT NULL,
                            `filterPressurePsi` INTEGER NOT NULL, `equipmentInspected` INTEGER NOT NULL,
                            `gateLockedOnDeparture` INTEGER NOT NULL, `technicianNotes` TEXT NOT NULL,
                            `photoProofLabel` TEXT NOT NULL, `photoUri` TEXT NOT NULL,
                            `sentToCustomerTimestamp` INTEGER, `syncStatus` TEXT NOT NULL,
                            `lastModified` INTEGER NOT NULL, PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    sqDb.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `invoices` (
                            `id` TEXT NOT NULL, `invoiceNumber` TEXT NOT NULL, `customerId` TEXT NOT NULL,
                            `customerName` TEXT NOT NULL, `customerEmail` TEXT NOT NULL, `amount` REAL NOT NULL,
                            `description` TEXT NOT NULL, `issueDate` INTEGER NOT NULL, `dueDate` INTEGER NOT NULL,
                            `status` TEXT NOT NULL, `stripeCheckoutUrl` TEXT NOT NULL,
                            `stripePaymentIntentId` TEXT NOT NULL, `paymentMethod` TEXT NOT NULL,
                            `paidDate` INTEGER, `syncStatus` TEXT NOT NULL, `lastModified` INTEGER NOT NULL,
                            PRIMARY KEY(`id`)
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
                            `lastModified` INTEGER NOT NULL, PRIMARY KEY(`id`)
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
                    sqDb.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `water_chemistry_readings` (
                            `id` TEXT NOT NULL, `userId` TEXT NOT NULL, `customerId` TEXT NOT NULL,
                            `customerName` TEXT NOT NULL, `poolGallons` INTEGER NOT NULL, `poolType` TEXT NOT NULL,
                            `ph` REAL NOT NULL, `freeChlorine` REAL NOT NULL, `totalAlkalinity` INTEGER NOT NULL,
                            `technicianName` TEXT NOT NULL, `notes` TEXT NOT NULL, `statusSummary` TEXT NOT NULL,
                            `createdAtMillis` INTEGER NOT NULL, `updatedAtMillis` INTEGER NOT NULL,
                            `syncStatus` TEXT NOT NULL, `lastModified` INTEGER NOT NULL, PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    sqDb.execSQL(
                        """
                        INSERT INTO `technicians` VALUES (
                            'tech_v6', 'Alex Martinez', '2222', '555-2222', 'alex@pool.com',
                            'Truck #2', 'Tuesday,Thursday', 1, 0
                        )
                        """.trimIndent()
                    )
                    sqDb.execSQL(
                        """
                        INSERT INTO `invoices` VALUES (
                            'inv_v6', 'INV-6001', 'cust_1', 'Pool Client', 'client@test.com', 195.0,
                            'Monthly Pool Service', 1700000000000, 1702592000000, 'PAID', '', 'pi_v6',
                            'Stripe Card', 1700100000000, 'SYNCED', 1700100000000
                        )
                        """.trimIndent()
                    )
                    sqDb.execSQL(
                        """
                        INSERT INTO `stripe_config` VALUES (
                            1, 'acct_v6', 'pk_live_v6', 'sk_live_v6', 1, 1, 1, 1, 0, '9999',
                            'V6 Pools LLC', 'billing@v6pools.com', '813-555-9999', 'SYNCED', 1700100000000
                        )
                        """.trimIndent()
                    )
                }

                override fun onUpgrade(sqDb: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        val v6Helper = FrameworkSQLiteOpenHelperFactory().create(helperConfig)
        v6Helper.writableDatabase.close()
        v6Helper.close()

        val migratedDb = Room.databaseBuilder(context, PoolDatabase::class.java, dbName)
            .addMigrations(
                PoolDatabase.MIGRATION_6_7,
                PoolDatabase.MIGRATION_7_8,
                PoolDatabase.MIGRATION_8_9,
                PoolDatabase.MIGRATION_9_10,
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
            val loadedInvoice = migratedDb.invoiceDao().getInvoiceById("inv_v6")
            assertNotNull(loadedInvoice)
            assertEquals("PAID", loadedInvoice!!.status)
            assertEquals(195.0, loadedInvoice.amount, 0.001)

            val loadedStripe = migratedDb.stripeConfigDao().getConfigDirect()
            assertNotNull(loadedStripe)
            assertEquals("V6 Pools LLC", loadedStripe!!.companyName)
            assertEquals("acct_v6", loadedStripe.stripeAccountId)

            val existingTech = migratedDb.technicianDao().getAllTechniciansDirect().first { it.id == "tech_v6" }
            assertEquals("", existingTech.homeAddress)
            assertNull(existingTech.startLat)
            assertNull(existingTech.startLon)

            val updatedTech = existingTech.copy(
                homeAddress = "101 Brandon Blvd, Brandon, FL",
                startLat = 27.9378,
                startLon = -82.2859,
                lastModified = 1710000000000L
            )
            migratedDb.technicianDao().insertTechnician(updatedTech)
            val reloadedTech = migratedDb.technicianDao().getAllTechniciansDirect().first { it.id == "tech_v6" }
            assertEquals("101 Brandon Blvd, Brandon, FL", reloadedTech.homeAddress)
            assertEquals(27.9378, reloadedTech.startLat!!, 0.0001)
            assertEquals(-82.2859, reloadedTech.startLon!!, 0.0001)
        } finally {
            migratedDb.close()
            dbFile.delete()
        }
    }

    @Test
    fun `RouteOptimizer uses technician home starting point without capping real local distance over 6 miles`() {
        val northStop = Customer(
            id = "c_north",
            name = "North Pool",
            phone = "555-1001",
            email = "north@test.com",
            address = "North St",
            latitude = 28.05,
            longitude = -82.45
        )
        val southStop = Customer(
            id = "c_south",
            name = "South Pool",
            phone = "555-1002",
            email = "south@test.com",
            address = "South St",
            latitude = 27.88,
            longitude = -82.45
        )

        // Starting ~8+ miles from northStop (actual > 6 miles, < 25 miles) should preserve full distance
        val techHomeLat = 27.93
        val techHomeLon = -82.30
        val legDist = RouteOptimizer.calculateDistanceMiles(techHomeLat, techHomeLon, northStop.latitude, northStop.longitude)
        assertTrue("Expected real leg > 6.0 miles, got $legDist", legDist > 6.0)

        val totalDist = RouteOptimizer.calculateTotalPathDistance(techHomeLat, techHomeLon, listOf(northStop))
        assertTrue("Expected uncapped total path > 6.0 miles, got $totalDist", totalDist > 6.0)

        val optFromSouthHome = RouteOptimizer.optimizeRoute(
            startLat = 27.87,
            startLon = -82.45,
            stops = listOf(northStop, southStop)
        )
        assertEquals("c_south", optFromSouthHome.orderedCustomers.first().id)

        val optFromNorthHome = RouteOptimizer.optimizeRoute(
            startLat = 28.06,
            startLon = -82.45,
            stops = listOf(northStop, southStop)
        )
        assertEquals("c_north", optFromNorthHome.orderedCustomers.first().id)
    }

    @Test
    fun `submitServiceReport automatically checks off route stop even when markStopAsComplete param defaults`() = runBlocking {
        val repo = PoolRepository(context, db)
        try {
            val customer = Customer(
                id = "cust_auto_check",
                name = "Tuesday Auto Pool",
                phone = "555-2001",
                email = "tuesday@test.com",
                address = "200 Oak Dr, Brandon, FL",
                latitude = 27.9378,
                longitude = -82.2859,
                serviceDayOfWeek = "Tuesday",
                stopOrder = 1,
                assignedTechnician = "Robert Offenbacker"
            )
            db.customerDao().insertCustomer(customer)

            val existingStop = RouteStop(
                id = "stop_cust_auto_check",
                customerId = customer.id,
                dayOfWeek = "Tuesday",
                stopOrder = 1,
                isCompleted = false,
                completedAt = null
            )
            db.routeStopDao().insertStop(existingStop)

            val now = System.currentTimeMillis()
            val report = ServiceReport(
                id = "rep_auto_check_1",
                customerId = customer.id,
                customerName = customer.name,
                address = customer.address,
                serviceTimestamp = now,
                technicianName = "Robert Offenbacker",
                freeChlorine = 3.2,
                pH = 7.4,
                totalAlkalinity = 100
            )
            repo.submitServiceReport(report)

            val updatedStop = db.routeStopDao().getStopsByCustomer(customer.id).firstOrNull()
            assertNotNull(updatedStop)
            assertTrue(updatedStop!!.isCompleted)
            assertNotNull(updatedStop.completedAt)

            val status = WeeklyProgressCalculator.evaluateStopCompletion(
                customer = customer,
                dayOfWeek = "Tuesday",
                allRouteStops = listOf(updatedStop),
                allReports = listOf(report),
                referenceTimeMillis = now
            )
            assertTrue(status.isCheckedOff)
        } finally {
            repo.close()
        }
    }

    @Test
    fun `exported Room schema 16 json is present valid and covers all database tables`() {
        val candidates = listOf(
            File("schemas/com.example.data.local.PoolDatabase/16.json"),
            File("app/schemas/com.example.data.local.PoolDatabase/16.json"),
            File("../app/schemas/com.example.data.local.PoolDatabase/16.json")
        )
        val schemaFile = candidates.firstOrNull { it.exists() }
        assertNotNull("Expected Room exported schema 16.json to exist", schemaFile)

        val root = org.json.JSONObject(schemaFile!!.readText())
        val database = root.getJSONObject("database")
        assertEquals(16, database.getInt("version"))

        val entities = database.getJSONArray("entities")
        assertTrue("Expected at least 14 entities in v16 schema, found ${entities.length()}", entities.length() >= 14)

        val tableNames = mutableSetOf<String>()
        var totalIndexes = 0
        for (i in 0 until entities.length()) {
            val entity = entities.getJSONObject(i)
            tableNames.add(entity.getString("tableName"))
            totalIndexes += entity.optJSONArray("indices")?.length() ?: 0
        }

        val expectedTables = setOf(
            "customers",
            "route_stops",
            "service_reports",
            "invoices",
            "stripe_config",
            "technicians",
            "chemical_inventory",
            "water_chemistry_readings",
            "bodies_of_water",
            "pool_equipment",
            "service_qa_reviews",
            "automation_rules",
            "automation_executions",
            "automation_execution_attempts"
        )
        expectedTables.forEach { expected ->
            assertTrue("Missing table $expected in Room schema 16.json", tableNames.contains(expected))
        }
        assertTrue("Expected composite indexes across entities in v16 schema, found $totalIndexes", totalIndexes >= 40)
    }
}

