package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.room.migration.Migration
import com.example.data.model.ChemicalEntity
import com.example.data.model.Customer
import com.example.data.model.Invoice
import com.example.data.model.RouteStop
import com.example.data.model.ServiceReport
import com.example.data.model.StripeConfig
import com.example.data.model.SyncStatus
import com.example.data.model.Technician
import com.example.data.model.WaterChemistryReadingEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        Customer::class,
        RouteStop::class,
        ServiceReport::class,
        Invoice::class,
        StripeConfig::class,
        Technician::class,
        ChemicalEntity::class,
        WaterChemistryReadingEntity::class
    ],
    version = 5,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class PoolDatabase : RoomDatabase() {

    abstract fun customerDao(): CustomerDao
    abstract fun routeStopDao(): RouteStopDao
    abstract fun serviceReportDao(): ServiceReportDao
    abstract fun invoiceDao(): InvoiceDao
    abstract fun stripeConfigDao(): StripeConfigDao
    abstract fun technicianDao(): TechnicianDao
    abstract fun chemicalDao(): ChemicalDao
    abstract fun waterChemistryDao(): WaterChemistryDao

    companion object {
        @Volatile
        private var INSTANCE: PoolDatabase? = null

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `water_chemistry_readings` (
                        `id` TEXT NOT NULL,
                        `userId` TEXT NOT NULL,
                        `customerId` TEXT NOT NULL,
                        `customerName` TEXT NOT NULL,
                        `poolGallons` INTEGER NOT NULL,
                        `poolType` TEXT NOT NULL,
                        `ph` REAL NOT NULL,
                        `freeChlorine` REAL NOT NULL,
                        `totalAlkalinity` INTEGER NOT NULL,
                        `technicianName` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `statusSummary` TEXT NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        `syncStatus` TEXT NOT NULL,
                        `lastModified` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): PoolDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    PoolDatabase::class.java,
                    "pool_pro_crm.db"
                )
                    .addMigrations(MIGRATION_4_5)
                    .fallbackToDestructiveMigrationOnDowngrade()
                    .addCallback(DatabaseCallback())
                    .build()
                INSTANCE = instance
                instance
            }
        }

        private class DatabaseCallback : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                CoroutineScope(Dispatchers.IO).launch {
                    INSTANCE?.let { seedDatabase(it, forceOverwrite = false) }
                }
            }

            override fun onDestructiveMigration(db: SupportSQLiteDatabase) {
                super.onDestructiveMigration(db)
                CoroutineScope(Dispatchers.IO).launch {
                    INSTANCE?.let { seedDatabase(it, forceOverwrite = false) }
                }
            }
        }

        suspend fun seedDatabase(db: PoolDatabase, forceOverwrite: Boolean = false) {
            val customerDao = db.customerDao()
            val routeStopDao = db.routeStopDao()
            val invoiceDao = db.invoiceDao()
            val serviceReportDao = db.serviceReportDao()
            val stripeConfigDao = db.stripeConfigDao()
            val technicianDao = db.technicianDao()
            val chemicalDao = db.chemicalDao()

            if (forceOverwrite || chemicalDao.getAllChemicalsList().isEmpty()) {
                val defaultChemicals = listOf(
                    ChemicalEntity("chem_1", "10.5% Liquid Chlorine", "Sanitizer", 14.0, "Gallons", 4.0),
                    ChemicalEntity("chem_2", "31.45% Muriatic Acid", "pH Balancer", 8.0, "Gallons", 2.0),
                    ChemicalEntity("chem_3", "3\" Trichlor Tablets", "Sanitizer", 120.0, "Tabs", 30.0),
                    ChemicalEntity("chem_4", "Cal-Hypo 73% Shock", "Shock", 25.0, "Lbs", 5.0),
                    ChemicalEntity("chem_5", "Sodium Bicarbonate", "Alkalinity", 40.0, "Lbs", 10.0),
                    ChemicalEntity("chem_6", "Pure Pool Solar Salt", "Salt", 8.0, "Bags (40lb)", 2.0),
                    ChemicalEntity("chem_7", "60% Poly Algaecide", "Specialty", 6.0, "Quarts", 2.0),
                    ChemicalEntity("chem_8", "Soda Ash (pH Up)", "pH Balancer", 15.0, "Lbs", 5.0)
                )
                chemicalDao.insertChemicals(defaultChemicals)
            }

            if (forceOverwrite || technicianDao.getAllTechniciansDirect().isEmpty()) {
                val defaultTechs = listOf(
                    Technician(
                        id = "tech_001",
                        name = "Robert Offenbacker",
                        pin = "1234",
                        phone = "(813) 701-4485",
                        email = "Robert.Offenbacker@gmail.com",
                        truckNumber = "Truck #1",
                        assignedDays = "Monday,Wednesday,Friday",
                        isActive = true,
                        isLead = true
                    ),
                    Technician(
                        id = "tech_002",
                        name = "Alex Martinez",
                        pin = "2244",
                        phone = "(813) 555-0192",
                        email = "alex.martinez@rainbowpools.com",
                        truckNumber = "Truck #2",
                        assignedDays = "Monday,Thursday",
                        isActive = true,
                        isLead = false
                    ),
                    Technician(
                        id = "tech_003",
                        name = "Jordan Taylor",
                        pin = "3355",
                        phone = "(813) 555-0148",
                        email = "jordan.taylor@rainbowpools.com",
                        truckNumber = "Truck #3",
                        assignedDays = "Tuesday,Thursday",
                        isActive = true,
                        isLead = false
                    ),
                    Technician(
                        id = "tech_004",
                        name = "Sam Rivera",
                        pin = "4466",
                        phone = "(813) 555-0177",
                        email = "sam.rivera@rainbowpools.com",
                        truckNumber = "Truck #4",
                        assignedDays = "Saturday",
                        isActive = true,
                        isLead = false
                    )
                )
                technicianDao.insertTechnicians(defaultTechs)
            }

            if (forceOverwrite || stripeConfigDao.getConfigDirect() == null) {
                stripeConfigDao.insertConfig(
                    StripeConfig(
                        id = 1,
                        stripeAccountId = "acct_1N9PoolPro789",
                        publishableKey = "pk_test_51MzPoolCleaningLiveSec99",
                        secretKey = "sk_test_51MzPoolCleaningSecretKey",
                        isConnected = true,
                        isLiveMode = false,
                        autoInvoicingEnabled = true,
                        sendReceiptOnPayment = true,
                        biometricLockEnabled = false,
                        masterPin = "1234",
                        companyName = "Rainbow Pools",
                        companyEmail = "service@rainbowpools.com",
                        companyPhone = "(555) 438-7665",
                        syncStatus = SyncStatus.SYNCED
                    )
                )
            }

            if (!forceOverwrite && customerDao.getCustomerCount() > 0) {
                return
            }

            // Seed sample customers with genuine route locations and pool specs
            val sampleCustomers = listOf(
                Customer(
                    id = "cust_001",
                    name = "Marcus & Elena Vance",
                    phone = "(813) 234-5678",
                    email = "elena.vance@example.com",
                    address = "1420 Bloomingdale Ave, Valrico, FL",
                    latitude = 27.9384,
                    longitude = -82.2480,
                    gateCode = "#4412",
                    petWarning = "Golden Retriever inside yard (friendly)",
                    poolGallons = 18000,
                    poolType = "Saltwater",
                    surfaceType = "Pebble",
                    equipmentNotes = "Pentair IntelliFlo Variable Speed, Hayward T-Cell-15",
                    monthlyRate = 185.0,
                    serviceDayOfWeek = "Monday",
                    stopOrder = 1
                ),
                Customer(
                    id = "cust_002",
                    name = "Sarah Jenkins",
                    phone = "(813) 345-6789",
                    email = "s.jenkins@example.com",
                    address = "2855 Providence Lakes Blvd, Brandon, FL",
                    latitude = 27.9212,
                    longitude = -82.2995,
                    gateCode = "Side latch unlock (no code)",
                    petWarning = "No pets",
                    poolGallons = 14500,
                    poolType = "Chlorine",
                    surfaceType = "Plaster",
                    equipmentNotes = "Hayward Super Pump 1.5HP, DE Filter 48 sqft",
                    monthlyRate = 160.0,
                    serviceDayOfWeek = "Monday",
                    stopOrder = 2
                ),
                Customer(
                    id = "cust_003",
                    name = "David & Karen Miller",
                    phone = "(813) 456-7890",
                    email = "karen.m@example.com",
                    address = "494 Crystal Dr, Madeira Beach, FL",
                    latitude = 27.9718,
                    longitude = -82.2642,
                    gateCode = "#7821",
                    petWarning = "German Shepherd in house, gate must remain latched",
                    poolGallons = 24000,
                    poolType = "Chlorine",
                    surfaceType = "Pebble",
                    equipmentNotes = "Jandy ePump 2.0HP, Cartridge Filter Quad 100",
                    monthlyRate = 220.0,
                    serviceDayOfWeek = "Monday",
                    stopOrder = 3
                ),
                Customer(
                    id = "cust_004",
                    name = "Robert Sterling",
                    phone = "(813) 567-8901",
                    email = "rsterling@example.com",
                    address = "4205 Parsons Ave, Seffner, FL",
                    latitude = 27.9942,
                    longitude = -82.2715,
                    gateCode = "Key in lockbox: 9901",
                    petWarning = "Two small poodles (bark loudly, safe)",
                    poolGallons = 16000,
                    poolType = "Saltwater",
                    surfaceType = "Plaster",
                    equipmentNotes = "Hayward TriStar VS, Autopilot Salt Generator",
                    monthlyRate = 175.0,
                    serviceDayOfWeek = "Monday",
                    stopOrder = 4
                ),
                Customer(
                    id = "cust_005",
                    name = "Amanda & Chris Taylor",
                    phone = "(813) 678-9012",
                    email = "amanda.taylor@example.com",
                    address = "5112 Lithia Pinecrest Rd, Valrico, FL",
                    latitude = 27.9056,
                    longitude = -82.2385,
                    gateCode = "Electric Gate: #1055",
                    petWarning = "No pets",
                    poolGallons = 30000,
                    poolType = "Chlorine",
                    surfaceType = "Pebble",
                    equipmentNotes = "Pentair MasterTemp 400 Heater, Dual VS Pumps, Sand Filter",
                    monthlyRate = 260.0,
                    serviceDayOfWeek = "Tuesday",
                    stopOrder = 1,
                    assignedTechnician = "Alex Martinez"
                ),
                Customer(
                    id = "cust_006",
                    name = "Brian O'Connor",
                    phone = "(813) 789-0123",
                    email = "brian.oc@example.com",
                    address = "6024 Mango Rd, Seffner, FL",
                    latitude = 28.0065,
                    longitude = -82.2912,
                    gateCode = "#3309",
                    petWarning = "No pets",
                    poolGallons = 12000,
                    poolType = "Chlorine",
                    surfaceType = "Fiberglass",
                    equipmentNotes = "Pentair SuperFlo 1HP, Cartridge Clean & Clear 150",
                    monthlyRate = 145.0,
                    serviceDayOfWeek = "Tuesday",
                    stopOrder = 2,
                    assignedTechnician = "Jordan Taylor"
                )
            )

            customerDao.insertCustomers(sampleCustomers)

            // Seed Route Stops for Monday
            val mondayStops = listOf(
                RouteStop(
                    id = "stop_001",
                    customerId = "cust_001",
                    dayOfWeek = "Monday",
                    stopOrder = 1,
                    isCompleted = true,
                    completedAt = System.currentTimeMillis() - 7200000,
                    notes = "Skimmer was heavy with mesquite leaves. Balanced chlorine."
                ),
                RouteStop(
                    id = "stop_002",
                    customerId = "cust_002",
                    dayOfWeek = "Monday",
                    stopOrder = 2,
                    isCompleted = false,
                    notes = "Backwash DE filter this visit if pressure > 18 PSI."
                ),
                RouteStop(
                    id = "stop_003",
                    customerId = "cust_003",
                    dayOfWeek = "Monday",
                    stopOrder = 3,
                    isCompleted = false,
                    notes = "Check auto-chlorinator tab feeder."
                ),
                RouteStop(
                    id = "stop_004",
                    customerId = "cust_004",
                    dayOfWeek = "Monday",
                    stopOrder = 4,
                    isCompleted = false,
                    notes = "Test salt ppm, calibrate cell."
                )
            )
            routeStopDao.insertStops(mondayStops)

            // Seed a past service report for Marcus & Elena Vance
            serviceReportDao.insertReport(
                ServiceReport(
                    id = "rep_001",
                    customerId = "cust_001",
                    customerName = "Marcus & Elena Vance",
                    address = "1420 Blue Lagoon Dr, Phoenix, AZ",
                    serviceTimestamp = System.currentTimeMillis() - 7200000,
                    technicianName = "Robert (Rainbow Pools)",
                    freeChlorine = 3.2,
                    totalChlorine = 3.2,
                    pH = 7.4,
                    totalAlkalinity = 90,
                    calciumHardness = 280,
                    cyanuricAcid = 45,
                    saltPpm = 3100,
                    waterTempF = 81,
                    waterClarity = "Crystal Clear",
                    liquidChlorineOz = 0.0,
                    muriaticAcidOz = 16.0,
                    trichlorTabsCount = 0,
                    shockLbs = 0.0,
                    bakingSodaLbs = 0.0,
                    saltLbs = 0.0,
                    skimmerBasketsEmptied = true,
                    pumpBasketEmptied = true,
                    surfaceSkimmed = true,
                    wallsBrushed = true,
                    vacuumedOrRoboticChecked = true,
                    filterBackwashed = false,
                    filterPressurePsi = 14,
                    equipmentInspected = true,
                    gateLockedOnDeparture = true,
                    technicianNotes = "Water is in pristine condition. Salt generator operating at 65%. Emptied heavy leaves from surface and baskets. Added 16oz muriatic acid to maintain optimal 7.4 pH.",
                    sentToCustomerTimestamp = System.currentTimeMillis() - 7000000
                )
            )

            // Seed Invoices (with Stripe payment links)
            val sampleInvoices = listOf(
                Invoice(
                    id = "inv_1001",
                    invoiceNumber = "INV-2026-001",
                    customerId = "cust_001",
                    customerName = "Marcus & Elena Vance",
                    customerEmail = "elena.vance@example.com",
                    amount = 185.00,
                    issueDate = System.currentTimeMillis() - 604800000L,
                    dueDate = System.currentTimeMillis() + 604800000L,
                    status = "PAID",
                    description = "Monthly Saltwater Pool Maintenance & Chemical Balancing",
                    stripeCheckoutUrl = "https://checkout.stripe.com/c/pay/cs_live_sampleMarcus01",
                    stripePaymentIntentId = "pi_3MvSampleMarcus99",
                    paymentMethod = "Stripe Auto-Pay (Visa •••• 4242)",
                    paidDate = System.currentTimeMillis() - 400000000L
                ),
                Invoice(
                    id = "inv_1002",
                    invoiceNumber = "INV-2026-002",
                    customerId = "cust_002",
                    customerName = "Sarah Jenkins",
                    customerEmail = "s.jenkins@example.com",
                    amount = 160.00,
                    issueDate = System.currentTimeMillis() - 259200000L,
                    dueDate = System.currentTimeMillis() + 345600000L,
                    status = "PENDING",
                    description = "Monthly Chlorine Pool Maintenance & DE Filter Service",
                    stripeCheckoutUrl = "https://checkout.stripe.com/c/pay/cs_live_sampleSarah02",
                    stripePaymentIntentId = "pi_3MvSampleSarah88",
                    paymentMethod = "Stripe Checkout"
                ),
                Invoice(
                    id = "inv_1003",
                    invoiceNumber = "INV-2026-003",
                    customerId = "cust_003",
                    customerName = "David & Karen Miller",
                    customerEmail = "karen.m@example.com",
                    amount = 220.00,
                    issueDate = System.currentTimeMillis() - 864000000L,
                    dueDate = System.currentTimeMillis() - 86400000L,
                    status = "OVERDUE",
                    description = "Monthly Pool Care (24,000 Gallons) + Spring Algaecide Treatment",
                    stripeCheckoutUrl = "https://checkout.stripe.com/c/pay/cs_live_sampleMiller03",
                    stripePaymentIntentId = "pi_3MvSampleMiller77",
                    paymentMethod = "Stripe Link"
                ),
                Invoice(
                    id = "inv_1004",
                    invoiceNumber = "INV-2026-004",
                    customerId = "cust_005",
                    customerName = "Amanda & Chris Taylor",
                    customerEmail = "amanda.taylor@example.com",
                    amount = 260.00,
                    issueDate = System.currentTimeMillis() - 172800000L,
                    dueDate = System.currentTimeMillis() + 864000000L,
                    status = "PENDING",
                    description = "Monthly Estate Pool & Spa Care + Heater System Inspection",
                    stripeCheckoutUrl = "https://checkout.stripe.com/c/pay/cs_live_sampleTaylor04",
                    stripePaymentIntentId = "pi_3MvSampleTaylor66",
                    paymentMethod = "Stripe ACH Transfer"
                )
            )

            invoiceDao.insertInvoices(sampleInvoices)
        }
    }
}
