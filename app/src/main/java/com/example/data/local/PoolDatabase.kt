package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.Customer
import com.example.data.model.Invoice
import com.example.data.model.RouteStop
import com.example.data.model.ServiceReport
import com.example.data.model.StripeConfig
import com.example.data.model.SyncStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        Customer::class,
        RouteStop::class,
        ServiceReport::class,
        Invoice::class,
        StripeConfig::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class PoolDatabase : RoomDatabase() {

    abstract fun customerDao(): CustomerDao
    abstract fun routeStopDao(): RouteStopDao
    abstract fun serviceReportDao(): ServiceReportDao
    abstract fun invoiceDao(): InvoiceDao
    abstract fun stripeConfigDao(): StripeConfigDao

    companion object {
        @Volatile
        private var INSTANCE: PoolDatabase? = null

        fun getInstance(context: Context): PoolDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    PoolDatabase::class.java,
                    "pool_pro_crm.db"
                )
                    .addCallback(DatabaseCallback())
                    .build()
                INSTANCE = instance
                instance
            }
        }

        private class DatabaseCallback : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                INSTANCE?.let { database ->
                    CoroutineScope(Dispatchers.IO).launch {
                        seedDatabase(database)
                    }
                }
            }
        }

        suspend fun seedDatabase(db: PoolDatabase) {
            val customerDao = db.customerDao()
            val routeStopDao = db.routeStopDao()
            val invoiceDao = db.invoiceDao()
            val serviceReportDao = db.serviceReportDao()
            val stripeConfigDao = db.stripeConfigDao()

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

            // Seed sample customers with genuine route locations and pool specs
            val sampleCustomers = listOf(
                Customer(
                    id = "cust_001",
                    name = "Marcus & Elena Vance",
                    phone = "(555) 234-5678",
                    email = "elena.vance@example.com",
                    address = "1420 Blue Lagoon Dr, Phoenix, AZ",
                    latitude = 33.4510,
                    longitude = -112.0720,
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
                    phone = "(555) 345-6789",
                    email = "s.jenkins@example.com",
                    address = "2855 Palm Canyon Way, Phoenix, AZ",
                    latitude = 33.4680,
                    longitude = -112.0610,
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
                    phone = "(555) 456-7890",
                    email = "karen.m@example.com",
                    address = "3910 Saguaro Crest Ct, Scottsdale, AZ",
                    latitude = 33.4890,
                    longitude = -112.0450,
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
                    phone = "(555) 567-8901",
                    email = "rsterling@example.com",
                    address = "4205 Whispering Palms Blvd, Scottsdale, AZ",
                    latitude = 33.5120,
                    longitude = -112.0280,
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
                    phone = "(555) 678-9012",
                    email = "amanda.taylor@example.com",
                    address = "5112 Desert Oasis Ln, Paradise Valley, AZ",
                    latitude = 33.5350,
                    longitude = -112.0150,
                    gateCode = "Electric Gate: #1055",
                    petWarning = "No pets",
                    poolGallons = 30000,
                    poolType = "Chlorine",
                    surfaceType = "Pebble",
                    equipmentNotes = "Pentair MasterTemp 400 Heater, Dual VS Pumps, Sand Filter",
                    monthlyRate = 260.0,
                    serviceDayOfWeek = "Tuesday",
                    stopOrder = 1
                ),
                Customer(
                    id = "cust_006",
                    name = "Brian O'Connor",
                    phone = "(555) 789-0123",
                    email = "brian.oc@example.com",
                    address = "6024 Camelback Vista, Phoenix, AZ",
                    latitude = 33.5150,
                    longitude = -112.0520,
                    gateCode = "#3309",
                    petWarning = "No pets",
                    poolGallons = 12000,
                    poolType = "Chlorine",
                    surfaceType = "Fiberglass",
                    equipmentNotes = "Pentair SuperFlo 1HP, Cartridge Clean & Clear 150",
                    monthlyRate = 145.0,
                    serviceDayOfWeek = "Tuesday",
                    stopOrder = 2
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
