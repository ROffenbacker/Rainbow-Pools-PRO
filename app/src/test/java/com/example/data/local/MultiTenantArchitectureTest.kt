package com.example.data.local

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.BodyOfWater
import com.example.data.model.ChemicalEntity
import com.example.data.model.CompanyBranding
import com.example.data.model.Customer
import com.example.data.model.Invoice
import com.example.data.model.PropertyType
import com.example.data.model.RouteStop
import com.example.data.model.ServiceReport
import com.example.data.model.SyncStatus
import com.example.data.model.Technician
import com.example.data.model.TenantConstants
import com.example.data.model.TenantMembership
import com.example.data.model.TenantRole
import com.example.data.model.WaterChemistryReadingEntity
import com.example.util.DailyDispatchCacheManager
import com.example.util.ServiceReportDeduplicator
import com.example.util.TenantContextManager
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MultiTenantArchitectureTest {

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
    fun `MIGRATION_7_8 preserves all Rainbow Pools records backfills founding tenantId and creates bodies_of_water table`() = runBlocking {
        val dbName = "test_migration_v7_v8.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.delete()

        val helperConfig = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(7) {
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
                            `isActive` INTEGER NOT NULL, `isLead` INTEGER NOT NULL,
                            `homeAddress` TEXT NOT NULL, `startLat` REAL, `startLon` REAL,
                            PRIMARY KEY(`id`)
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

                    // Seed legacy v7 Rainbow Pools rows across all 8 tables
                    sqDb.execSQL(
                        """
                        INSERT INTO `customers` VALUES (
                            'cust_rb_v7', 'Rainbow Founding Client', '813-555-0100', 'rb@test.com', '100 Rainbow Way',
                            27.95, -82.45, '#1234', 'Friendly Dog', 18000, 'Saltwater', 'Pebble', 'Pentair VSF', 'Keep gate closed',
                            185.0, 'Monday', 1, 'Robert Offenbacker', 1, 'SYNCED', 1730000000000
                        )
                        """.trimIndent()
                    )
                    sqDb.execSQL(
                        """
                        INSERT INTO `route_stops` VALUES (
                            'stop_rb_v7', 'cust_rb_v7', 'Monday', 1, 1, 1730000500000, 'Done', 'SYNCED', 1730000500000
                        )
                        """.trimIndent()
                    )
                    sqDb.execSQL(
                        """
                        INSERT INTO `service_reports` VALUES (
                            'rep_rb_v7', 'cust_rb_v7', 'Rainbow Founding Client', '100 Rainbow Way', 1730000500000,
                            'Robert Offenbacker', 3.2, 3.3, 7.4, 100, 300, 45, 3200, 82, 'Crystal Clear',
                            16.0, 4.0, 0, 0.0, 0.0, 0.0, 0.0, 1, 1, 1, 1, 1, 0, 18, 1, 1,
                            'All good', 'Pool Clear', '', NULL, 'SYNCED', 1730000500000
                        )
                        """.trimIndent()
                    )
                    sqDb.execSQL(
                        """
                        INSERT INTO `invoices` VALUES (
                            'inv_rb_v7', 'INV-7001', 'cust_rb_v7', 'Rainbow Founding Client', 'rb@test.com', 185.0,
                            'Monthly Service', 1730000000000, 1732592000000, 'PENDING', '', '', '', NULL,
                            'SYNCED', 1730000000000
                        )
                        """.trimIndent()
                    )
                    sqDb.execSQL(
                        """
                        INSERT INTO `stripe_config` VALUES (
                            1, 'acct_rb_v7', 'pk_test_rb', '', 1, 0, 1, 1, 0, 'pbkdf2_v1:salt:hash',
                            'Rainbow Pools', 'service@rainbowpools.com', '813-701-4485', 'SYNCED', 1730000000000
                        )
                        """.trimIndent()
                    )
                    sqDb.execSQL(
                        """
                        INSERT INTO `technicians` VALUES (
                            'tech_rb_v7', 'Robert Offenbacker', 'pbkdf2_v1:salt:hash', '813-555-0199', 'rob@rb.com',
                            'Truck #1', 'Monday,Tuesday', 1, 1, 'Tampa FL', 27.95, -82.45
                        )
                        """.trimIndent()
                    )
                    sqDb.execSQL(
                        """
                        INSERT INTO `chemical_inventory` VALUES (
                            'chem_rb_v7', 'Liquid Chlorine', 'Sanitizer', 25.0, 'gal', 5.0, 'Truck #1', 1730000000000
                        )
                        """.trimIndent()
                    )
                    sqDb.execSQL(
                        """
                        INSERT INTO `water_chemistry_readings` VALUES (
                            'wc_rb_v7', 'uid_rb', 'cust_rb_v7', 'Rainbow Founding Client', 18000, 'Saltwater',
                            7.4, 3.2, 100, 'Robert Offenbacker', 'Balanced', 'Balanced',
                            1730000500000, 1730000500000, 'SYNCED', 1730000500000
                        )
                        """.trimIndent()
                    )
                }

                override fun onUpgrade(sqDb: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        val v7Helper = FrameworkSQLiteOpenHelperFactory().create(helperConfig)
        v7Helper.writableDatabase.close()
        v7Helper.close()

        val migratedDb = Room.databaseBuilder(context, PoolDatabase::class.java, dbName)
            .addMigrations(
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
            val cust = migratedDb.customerDao().getCustomerById("cust_rb_v7")
            assertNotNull(cust)
            assertEquals(TenantConstants.FOUNDING_TENANT_ID, cust!!.tenantId)
            assertEquals(PropertyType.RESIDENTIAL.name, cust.propertyType)
            assertEquals("", cust.commercialFacilityName)
            assertEquals("", cust.pumpRoomCode)

            assertEquals(
                TenantConstants.FOUNDING_TENANT_ID,
                migratedDb.routeStopDao().getStopById("stop_rb_v7")!!.tenantId
            )
            assertEquals(
                TenantConstants.FOUNDING_TENANT_ID,
                migratedDb.serviceReportDao().getReportById("rep_rb_v7")!!.tenantId
            )
            assertEquals(
                TenantConstants.FOUNDING_TENANT_ID,
                migratedDb.invoiceDao().getInvoiceById("inv_rb_v7")!!.tenantId
            )
            assertEquals(
                TenantConstants.FOUNDING_TENANT_ID,
                migratedDb.stripeConfigDao().getConfigDirect()!!.tenantId
            )
            assertEquals(
                TenantConstants.FOUNDING_TENANT_ID,
                migratedDb.technicianDao().getTechnicianById("tech_rb_v7")!!.tenantId
            )
            assertEquals(
                TenantConstants.FOUNDING_TENANT_ID,
                migratedDb.chemicalDao().getChemicalById("chem_rb_v7")!!.tenantId
            )
            assertEquals(
                TenantConstants.FOUNDING_TENANT_ID,
                migratedDb.waterChemistryDao().getReadingById("wc_rb_v7")!!.tenantId
            )

            // Verify new commercial bodies_of_water table is operational after migration
            migratedDb.bodyOfWaterDao().insertBody(
                BodyOfWater(
                    id = "bow_after_mig",
                    tenantId = TenantConstants.FOUNDING_TENANT_ID,
                    customerId = "cust_rb_v7",
                    name = "Attached Spa",
                    waterType = "SPA",
                    gallons = 800
                )
            )
            val bodies = migratedDb.bodyOfWaterDao()
                .getBodiesForCustomerDirect(
                    customerId = "cust_rb_v7",
                    tenantId = TenantConstants.FOUNDING_TENANT_ID
                )
            assertEquals(1, bodies.size)
            assertEquals("Attached Spa", bodies.first().name)
        } finally {
            migratedDb.close()
            dbFile.delete()
        }
    }

    @Test
    fun `Room DAOs strictly isolate data between Rainbow Pools and secondary tenant companies`() = runBlocking {
        val tenantA = TenantConstants.FOUNDING_TENANT_ID
        val tenantB = "tenant_suncoast_aquatics"

        db.customerDao().insertCustomers(
            listOf(
                Customer(
                    id = "cust_a1",
                    tenantId = tenantA,
                    name = "Rainbow Residential",
                    phone = "813-555-1111",
                    email = "a@test.com",
                    address = "100 Main St",
                    latitude = 27.95,
                    longitude = -82.45,
                    serviceDayOfWeek = "Monday"
                ),
                Customer(
                    id = "cust_b1",
                    tenantId = tenantB,
                    name = "Suncoast Commercial HOA",
                    phone = "727-555-2222",
                    email = "b@test.com",
                    address = "200 Gulf Blvd",
                    latitude = 27.96,
                    longitude = -82.80,
                    serviceDayOfWeek = "Monday",
                    propertyType = PropertyType.COMMERCIAL.name,
                    commercialFacilityName = "Suncoast Club",
                    pumpRoomCode = "PR-88"
                )
            )
        )

        db.routeStopDao().insertStops(
            listOf(
                RouteStop(id = "stop_a1", tenantId = tenantA, customerId = "cust_a1", dayOfWeek = "Monday", stopOrder = 1),
                RouteStop(id = "stop_b1", tenantId = tenantB, customerId = "cust_b1", dayOfWeek = "Monday", stopOrder = 1)
            )
        )
        db.serviceReportDao().insertReports(
            listOf(
                ServiceReport(id = "rep_a1", tenantId = tenantA, customerId = "cust_a1", customerName = "Rainbow Residential", address = "100 Main St", serviceTimestamp = 1000L, technicianName = "Rob", freeChlorine = 3.0, totalChlorine = 3.0, pH = 7.4, totalAlkalinity = 100, calciumHardness = 300, cyanuricAcid = 45, saltPpm = 3200, waterTempF = 80, waterClarity = "Clear"),
                ServiceReport(id = "rep_b1", tenantId = tenantB, customerId = "cust_b1", customerName = "Suncoast Commercial HOA", address = "200 Gulf Blvd", serviceTimestamp = 2000L, technicianName = "Sam", freeChlorine = 3.5, totalChlorine = 3.5, pH = 7.3, totalAlkalinity = 95, calciumHardness = 280, cyanuricAcid = 40, saltPpm = 0, waterTempF = 82, waterClarity = "Clear")
            )
        )
        db.invoiceDao().insertInvoices(
            listOf(
                Invoice(id = "inv_a1", tenantId = tenantA, invoiceNumber = "INV-A1", customerId = "cust_a1", customerName = "Rainbow Residential", customerEmail = "a@test.com", amount = 175.0, description = "Service", issueDate = 1000L, dueDate = 2000L),
                Invoice(id = "inv_b1", tenantId = tenantB, invoiceNumber = "INV-B1", customerId = "cust_b1", customerName = "Suncoast Commercial HOA", customerEmail = "b@test.com", amount = 950.0, description = "HOA", issueDate = 1000L, dueDate = 2000L)
            )
        )
        db.technicianDao().insertTechnicians(
            listOf(
                Technician(id = "tech_a1", tenantId = tenantA, name = "Rob", pin = "hash_a", phone = "111", email = "r@a.com", truckNumber = "T1", assignedDays = "Monday"),
                Technician(id = "tech_b1", tenantId = tenantB, name = "Sam", pin = "hash_b", phone = "222", email = "s@b.com", truckNumber = "T2", assignedDays = "Monday")
            )
        )
        db.chemicalDao().insertChemicals(
            listOf(
                ChemicalEntity(id = "chem_a1", tenantId = tenantA, name = "Acid A", category = "Balancer", quantity = 10.0, unit = "gal", reorderThreshold = 2.0, location = "Truck 1", lastRestocked = 1000L),
                ChemicalEntity(id = "chem_b1", tenantId = tenantB, name = "Acid B", category = "Balancer", quantity = 20.0, unit = "gal", reorderThreshold = 4.0, location = "Depot B", lastRestocked = 1000L)
            )
        )
        db.waterChemistryDao().insertReadings(
            listOf(
                WaterChemistryReadingEntity(id = "wc_a1", tenantId = tenantA, userId = "uA", customerId = "cust_a1", customerName = "Rainbow Residential", ph = 7.4, freeChlorine = 3.0, totalAlkalinity = 100),
                WaterChemistryReadingEntity(id = "wc_b1", tenantId = tenantB, userId = "uB", customerId = "cust_b1", customerName = "Suncoast Commercial HOA", ph = 7.2, freeChlorine = 4.0, totalAlkalinity = 90)
            )
        )

        assertEquals(listOf("cust_a1"), db.customerDao().getAllActiveCustomersForTenant(tenantA).first().map { it.id })
        assertEquals(listOf("cust_b1"), db.customerDao().getAllActiveCustomersForTenant(tenantB).first().map { it.id })

        assertEquals(listOf("stop_a1"), db.routeStopDao().getStopsForDayForTenant(tenantA, "Monday").first().map { it.id })
        assertEquals(listOf("stop_b1"), db.routeStopDao().getStopsForDayForTenant(tenantB, "Monday").first().map { it.id })

        assertEquals(listOf("rep_a1"), db.serviceReportDao().getAllServiceReportsForTenant(tenantA).first().map { it.id })
        assertEquals(listOf("rep_b1"), db.serviceReportDao().getAllServiceReportsForTenant(tenantB).first().map { it.id })

        assertEquals(listOf("inv_a1"), db.invoiceDao().getAllInvoicesForTenant(tenantA).first().map { it.id })
        assertEquals(listOf("inv_b1"), db.invoiceDao().getAllInvoicesForTenant(tenantB).first().map { it.id })

        assertEquals(listOf("tech_a1"), db.technicianDao().getAllActiveTechniciansForTenant(tenantA).first().map { it.id })
        assertEquals(listOf("tech_b1"), db.technicianDao().getAllActiveTechniciansForTenant(tenantB).first().map { it.id })

        assertEquals(listOf("chem_a1"), db.chemicalDao().getAllChemicalsForTenant(tenantA).first().map { it.id })
        assertEquals(listOf("chem_b1"), db.chemicalDao().getAllChemicalsForTenant(tenantB).first().map { it.id })

        assertEquals(listOf("wc_a1"), db.waterChemistryDao().observeAllReadingsForTenant(tenantA).first().map { it.id })
        assertEquals(listOf("wc_b1"), db.waterChemistryDao().observeAllReadingsForTenant(tenantB).first().map { it.id })
    }

    @Test
    fun `Commercial multi-body-of-water records cascade delete when parent commercial customer is deleted`() = runBlocking {
        val commercialCust = Customer(
            id = "cust_resort_1",
            tenantId = TenantConstants.FOUNDING_TENANT_ID,
            name = "Grand Bay Resort",
            phone = "813-555-9999",
            email = "ops@grandbay.example",
            address = "1000 Resort Blvd",
            latitude = 27.95,
            longitude = -82.45,
            propertyType = PropertyType.COMMERCIAL.name,
            commercialFacilityName = "Grand Bay Aquatic Center",
            pumpRoomCode = "PUMP-4421"
        )
        db.customerDao().insertCustomer(commercialCust)

        db.bodyOfWaterDao().insertBodies(
            listOf(
                BodyOfWater(
                    id = "bow_lap_pool",
                    tenantId = TenantConstants.FOUNDING_TENANT_ID,
                    customerId = "cust_resort_1",
                    name = "Olympic Lap Pool",
                    waterType = "POOL",
                    gallons = 120000,
                    minFlowRateGpm = 350.0,
                    maxFilterPressurePsi = 35.0,
                    requiresDailyLog = true
                ),
                BodyOfWater(
                    id = "bow_spa_north",
                    tenantId = TenantConstants.FOUNDING_TENANT_ID,
                    customerId = "cust_resort_1",
                    name = "North Clubhouse Spa",
                    waterType = "SPA",
                    gallons = 1800,
                    targetChlorine = 4.0,
                    requiresDailyLog = true
                )
            )
        )

        val beforeDelete = db.bodyOfWaterDao()
            .getBodiesForCustomer(
                customerId = "cust_resort_1",
                tenantId = TenantConstants.FOUNDING_TENANT_ID
            )
            .first()
        assertEquals(2, beforeDelete.size)

        // ForeignKey ON DELETE CASCADE removes child bodies of water automatically
        db.customerDao().deleteCustomer(commercialCust)

        val afterDelete = db.bodyOfWaterDao()
            .getBodiesForCustomer(
                customerId = "cust_resort_1",
                tenantId = TenantConstants.FOUNDING_TENANT_ID
            )
            .first()
        assertTrue(afterDelete.isEmpty())
    }

    @Test
    fun `Offline dispatch cache and report deduplicator isolate tenants without altering founding tenant IDs`() {
        val tenantA = TenantConstants.FOUNDING_TENANT_ID
        val tenantB = "tenant_clearwater_pro"
        val ts = 1764400000000L

        // Founding tenant preserves exact legacy canonical report ID format
        val foundingId = ServiceReportDeduplicator.canonicalDailyReportId("cust_100", ts, tenantA)
        assertTrue(foundingId.startsWith("rep_cust_100_"))
        assertFalse(foundingId.contains("tenant_rainbow"))

        // Secondary tenant namespaces canonical report ID to guarantee zero collision
        val secondaryId = ServiceReportDeduplicator.canonicalDailyReportId("cust_100", ts, tenantB)
        assertTrue(secondaryId.startsWith("rep_tenant_clearwater_pro_cust_100_"))

        // Deduplicator never merges same-day reports belonging to different tenants
        val reportA = ServiceReport(id = "r1", tenantId = tenantA, customerId = "cust_100", customerName = "Client", address = "Addr", serviceTimestamp = ts, technicianName = "Rob", freeChlorine = 3.0, totalChlorine = 3.0, pH = 7.4, totalAlkalinity = 100, calciumHardness = 300, cyanuricAcid = 40, saltPpm = 3000, waterTempF = 80, waterClarity = "Clear")
        val reportB = reportA.copy(id = "r2", tenantId = tenantB)
        val crossTenantPlan = ServiceReportDeduplicator.buildDeduplicationPlan(listOf(reportA, reportB))
        assertFalse(crossTenantPlan.hasChanges)

        // DailyDispatchCacheManager partitions stops and queues per tenant
        val custA = Customer(id = "c1", tenantId = tenantA, name = "Rainbow Stop", phone = "", email = "", address = "1 A St", latitude = 27.9, longitude = -82.4, serviceDayOfWeek = "Tuesday")
        val custB = Customer(id = "c2", tenantId = tenantB, name = "Clearwater Stop", phone = "", email = "", address = "2 B St", latitude = 27.9, longitude = -82.4, serviceDayOfWeek = "Tuesday")

        val statusA = DailyDispatchCacheManager.cacheDailyDispatch(context, "Tuesday", listOf(custA, custB), emptyList(), ts, tenantA)
        val statusB = DailyDispatchCacheManager.cacheDailyDispatch(context, "Tuesday", listOf(custA, custB), emptyList(), ts, tenantB)
        assertEquals(1, statusA.stopCount)
        assertEquals(1, statusB.stopCount)

        val snapA = DailyDispatchCacheManager.getCachedDispatchSnapshotJson(context, tenantA).orEmpty()
        val snapB = DailyDispatchCacheManager.getCachedDispatchSnapshotJson(context, tenantB).orEmpty()
        assertTrue(snapA.contains("Rainbow Stop"))
        assertFalse(snapA.contains("Clearwater Stop"))
        assertTrue(snapB.contains("Clearwater Stop"))
        assertFalse(snapB.contains("Rainbow Stop"))

        DailyDispatchCacheManager.enqueuePhotoSync(context, "rep_a", "c1", "file:///a.jpg", ts, tenantA)
        DailyDispatchCacheManager.enqueuePhotoSync(context, "rep_b", "c2", "file:///b.jpg", ts, tenantB)
        assertEquals(listOf("rep_a"), DailyDispatchCacheManager.getPendingPhotoUploads(context, tenantA).map { it.reportId })
        assertEquals(listOf("rep_b"), DailyDispatchCacheManager.getPendingPhotoUploads(context, tenantB).map { it.reportId })
    }

    @Test
    fun `TenantContextManager defaults to Rainbow Pools supports multi-company switching and validates white-label hex colors`() {
        val manager = TenantContextManager(context)
        manager.resetToFoundingTenant()

        assertEquals(TenantConstants.FOUNDING_TENANT_ID, manager.activeTenantId.value)
        assertEquals(TenantConstants.FOUNDING_COMPANY_NAME, manager.activeBranding.value.companyName)
        assertFalse(manager.activeBranding.value.isCustomThemeEnabled)

        val suncoastBranding = CompanyBranding(
            companyName = "Suncoast Aquatics",
            primaryColorHex = "#0D9488",
            secondaryColorHex = "not-a-hex-color",
            accentColorHex = "#F59E0B",
            isCustomThemeEnabled = true
        )
        manager.setMemberships(
            listOf(
                TenantMembership(
                    tenantId = TenantConstants.FOUNDING_TENANT_ID,
                    userId = "u1",
                    companyName = "Rainbow Pools",
                    role = TenantRole.COMPANY_OWNER.name
                ),
                TenantMembership(
                    tenantId = "tenant_suncoast",
                    userId = "u1",
                    companyName = "Suncoast Aquatics",
                    role = TenantRole.COMPANY_MANAGER.name,
                    branding = suncoastBranding
                )
            )
        )

        manager.switchTenant("tenant_suncoast")
        assertEquals("tenant_suncoast", manager.activeTenantId.value)
        assertEquals(TenantRole.COMPANY_MANAGER, manager.activeRole.value)
        assertEquals("Suncoast Aquatics", manager.activeBranding.value.companyName)
        assertEquals("#0D9488", manager.activeBranding.value.primaryColorHex)
        // Invalid secondary hex falls back safely to founding hex
        assertEquals(TenantConstants.FOUNDING_SECONDARY_HEX, manager.activeBranding.value.secondaryColorHex)
        assertTrue(manager.activeBranding.value.isCustomThemeEnabled)

        // Persisted across new TenantContextManager instance
        val reloaded = TenantContextManager(context)
        assertEquals("tenant_suncoast", reloaded.activeTenantId.value)
        assertEquals("Suncoast Aquatics", reloaded.activeBranding.value.companyName)
        assertNull(com.example.ui.theme.parseBrandingColorOrNull("invalid"))
        assertNotNull(com.example.ui.theme.parseBrandingColorOrNull("#0D9488"))
    }

    @Test
    fun tenantContextManager_failsClosedWhenSwitchingWithoutActiveMembershipOrParsingIncompleteJson() {
        val manager = TenantContextManager(context)
        manager.setMemberships(
            listOf(
                TenantMembership(
                    tenantId = TenantConstants.FOUNDING_TENANT_ID,
                    userId = "owner_1",
                    companyName = "Rainbow Pools",
                    role = TenantRole.COMPANY_OWNER.name,
                    status = "ACTIVE"
                )
            )
        )
        assertEquals(TenantRole.COMPANY_OWNER, manager.activeRole.value)

        // Switching to a tenant with NO active membership must NOT inherit COMPANY_OWNER
        manager.switchTenant("tenant_unassigned")
        assertEquals(TenantRole.FIELD_TECHNICIAN, manager.activeRole.value)

        // Stored membership JSON missing role/status/tenantId must fail closed (never grant owner/ACTIVE)
        val rawCorrupt = org.json.JSONArray()
            .put(org.json.JSONObject().put("tenantId", ""))
            .put(org.json.JSONObject().put("tenantId", "tenant_missing_status"))
            .put(
                org.json.JSONObject()
                    .put("tenantId", "tenant_valid_tech")
                    .put("status", "ACTIVE")
                    .put("companyName", "Valid Pool Co")
            )
        context.getSharedPreferences("tenant_context_prefs", android.content.Context.MODE_PRIVATE)
            .edit()
            .putString("tenant_memberships_json", rawCorrupt.toString())
            .apply()

        val reloaded = TenantContextManager(context)
        assertEquals(1, reloaded.availableMemberships.value.size)
        val loaded = reloaded.availableMemberships.value.first()
        assertEquals("tenant_valid_tech", loaded.tenantId)
        assertEquals(TenantRole.FIELD_TECHNICIAN, loaded.resolvedRole())
    }
}
