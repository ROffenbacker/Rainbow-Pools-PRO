package com.example.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PoolDatabase
import com.example.data.model.BodyOfWater
import com.example.data.model.Customer
import com.example.data.model.PropertyType
import com.example.data.model.ServiceReport
import com.example.data.model.TenantConstants
import com.example.ui.components.BodiesOfWaterManagerSection
import com.example.ui.components.CommercialBodySwitcherStrip
import com.example.ui.components.CommercialComplianceEvaluator
import com.example.ui.components.CommercialComplianceStatus
import com.example.ui.components.CommercialTelemetryComplianceCard
import com.example.ui.components.DailyComplianceLogCard
import com.example.ui.theme.MyApplicationTheme
import com.example.util.ReportShareHelper
import com.example.util.ServiceReportDeduplicator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class CommercialMultiBodyFlowTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun migration8To9_isNonDestructive_andAddsCommercialColumnsWithSafeDefaults() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val dbName = "test_migration_8_9_${System.currentTimeMillis()}.db"
        val factory = FrameworkSQLiteOpenHelperFactory()
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(8) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE `customers` (`id` TEXT NOT NULL PRIMARY KEY, `name` TEXT NOT NULL, `tenantId` TEXT NOT NULL DEFAULT 'tenant_rainbow_pools')
                        """.trimIndent()
                    )
                    db.execSQL("CREATE TABLE `route_stops` (`id` TEXT NOT NULL PRIMARY KEY, `tenantId` TEXT NOT NULL DEFAULT 'tenant_rainbow_pools')")
                    db.execSQL("CREATE TABLE `invoices` (`id` TEXT NOT NULL PRIMARY KEY, `tenantId` TEXT NOT NULL DEFAULT 'tenant_rainbow_pools')")
                    db.execSQL("CREATE TABLE `stripe_config` (`id` TEXT NOT NULL PRIMARY KEY, `tenantId` TEXT NOT NULL DEFAULT 'tenant_rainbow_pools')")
                    db.execSQL("CREATE TABLE `technicians` (`id` TEXT NOT NULL PRIMARY KEY, `tenantId` TEXT NOT NULL DEFAULT 'tenant_rainbow_pools')")
                    db.execSQL("CREATE TABLE `chemical_inventory` (`id` TEXT NOT NULL PRIMARY KEY, `tenantId` TEXT NOT NULL DEFAULT 'tenant_rainbow_pools')")
                    db.execSQL(
                        """
                        CREATE TABLE `service_reports` (
                            `id` TEXT NOT NULL PRIMARY KEY,
                            `customerId` TEXT NOT NULL,
                            `customerName` TEXT NOT NULL,
                            `filterPressurePsi` INTEGER NOT NULL DEFAULT 14,
                            `tenantId` TEXT NOT NULL DEFAULT 'tenant_rainbow_pools'
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        "INSERT INTO `service_reports` (`id`, `customerId`, `customerName`, `filterPressurePsi`, `tenantId`) " +
                            "VALUES ('rep_legacy_1', 'cust_rainbow_1', 'Legacy Rainbow Client', 16, 'tenant_rainbow_pools')"
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        val helper = factory.create(config)
        val db = helper.writableDatabase
        try {
            PoolDatabase.MIGRATION_8_9.migrate(db)

            db.query(
                "SELECT id, customerName, filterPressurePsi, flowRateGpm, bodyOfWaterId, bodyOfWaterName FROM service_reports WHERE id = 'rep_legacy_1'"
            ).use { cursor ->
                assertTrue("Existing Rainbow Pools service report must survive migration", cursor.moveToFirst())
                assertEquals("Legacy Rainbow Client", cursor.getString(1))
                assertEquals(16, cursor.getInt(2))
                assertEquals(0.0, cursor.getDouble(3), 0.0001)
                assertEquals("", cursor.getString(4))
                assertEquals("", cursor.getString(5))
            }
        } finally {
            db.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun deduplicator_preservesSeparateBodiesSameDay_andPreservesLegacyResidentialIds() {
        val ts = 1_735_689_600_000L // deterministic day
        val residentialId = ServiceReportDeduplicator.canonicalDailyReportId(
            customerId = "cust_res_1",
            serviceTimestamp = ts,
            tenantId = TenantConstants.FOUNDING_TENANT_ID
        )
        assertEquals("rep_cust_res_1_${ServiceReportDeduplicator.dayKey(ts)}", residentialId)

        val lapPoolReport = ServiceReport(
            id = ServiceReportDeduplicator.canonicalDailyReportId("cust_hoa_1", ts, TenantConstants.FOUNDING_TENANT_ID, "bow_lap"),
            customerId = "cust_hoa_1",
            customerName = "Sunset Palms HOA",
            address = "500 Resort Way",
            serviceTimestamp = ts,
            bodyOfWaterId = "bow_lap",
            bodyOfWaterName = "Main Lap Pool",
            flowRateGpm = 145.0,
            filterPressurePsi = 18
        )
        val spaReport = ServiceReport(
            id = ServiceReportDeduplicator.canonicalDailyReportId("cust_hoa_1", ts + 1800_000L, TenantConstants.FOUNDING_TENANT_ID, "bow_spa"),
            customerId = "cust_hoa_1",
            customerName = "Sunset Palms HOA",
            address = "500 Resort Way",
            serviceTimestamp = ts + 1800_000L,
            bodyOfWaterId = "bow_spa",
            bodyOfWaterName = "North Hydro Spa",
            flowRateGpm = 62.0,
            filterPressurePsi = 15
        )
        assertFalse("Different bodies of water must get distinct daily IDs", lapPoolReport.id == spaReport.id)

        val planDistinctBodies = ServiceReportDeduplicator.buildDeduplicationPlan(listOf(lapPoolReport, spaReport))
        assertFalse("Separate commercial bodies on same day must NOT collide", planDistinctBodies.hasChanges)

        val duplicateLap = lapPoolReport.copy(id = "uuid_lap_dup", lastModified = lapPoolReport.lastModified + 5000L, flowRateGpm = 150.0)
        val planSameBody = ServiceReportDeduplicator.buildDeduplicationPlan(listOf(lapPoolReport, duplicateLap, spaReport))
        assertTrue(planSameBody.hasChanges)
        assertEquals(listOf("uuid_lap_dup"), planSameBody.duplicateIdsToDelete)
        assertEquals(150.0, planSameBody.canonicalUpdates.first().flowRateGpm, 0.01)
    }

    @Test
    fun complianceEvaluator_flagsLowFlowAndHighPsiAccurately() {
        val lowFlow = CommercialComplianceEvaluator.evaluateFlowCompliance(95.0, 120.0)
        assertEquals(CommercialComplianceStatus.ALERT, lowFlow.status)
        assertEquals("LOW FLOW", lowFlow.badgeText)

        val optimalFlow = CommercialComplianceEvaluator.evaluateFlowCompliance(145.0, 120.0)
        assertEquals(CommercialComplianceStatus.OPTIMAL, optimalFlow.status)

        val highPsi = CommercialComplianceEvaluator.evaluatePressureCompliance(26, 25.0)
        assertEquals(CommercialComplianceStatus.ALERT, highPsi.status)

        val nearPsi = CommercialComplianceEvaluator.evaluatePressureCompliance(23, 25.0)
        assertEquals(CommercialComplianceStatus.WARNING, nearPsi.status)

        val optimalPsi = CommercialComplianceEvaluator.evaluatePressureCompliance(16, 25.0)
        assertEquals(CommercialComplianceStatus.OPTIMAL, optimalPsi.status)
    }

    @Test
    fun commercialMultiBodyUi_switchesBodies_updatesTelemetryBadges_andAddsNewBody() {
        val hoaCustomer = Customer(
            id = "cust_hoa_1",
            name = "Sunset Palms HOA",
            phone = "813-555-0199",
            email = "board@sunsetpalms.org",
            address = "500 Resort Way, Tampa, FL",
            latitude = 27.9506,
            longitude = -82.4572,
            propertyType = PropertyType.COMMERCIAL.name,
            commercialFacilityName = "Sunset Palms Aquatic Center",
            pumpRoomCode = "#4028"
        )
        val initialBodies = listOf(
            BodyOfWater(
                id = "bow_lap",
                customerId = hoaCustomer.id,
                name = "Main Lap Pool",
                waterType = "POOL",
                gallons = 85000,
                minFlowRateGpm = 120.0,
                maxFilterPressurePsi = 25.0,
                requiresDailyLog = true
            ),
            BodyOfWater(
                id = "bow_spa",
                customerId = hoaCustomer.id,
                name = "North Hydro Spa",
                waterType = "SPA",
                gallons = 4000,
                minFlowRateGpm = 50.0,
                maxFilterPressurePsi = 22.0,
                requiresDailyLog = true
            )
        )
        val logs = listOf(
            ServiceReport(
                id = "rep_lap_1",
                customerId = hoaCustomer.id,
                customerName = hoaCustomer.name,
                address = hoaCustomer.address,
                bodyOfWaterId = "bow_lap",
                bodyOfWaterName = "Main Lap Pool",
                flowRateGpm = 142.0,
                filterPressurePsi = 18,
                freeChlorine = 3.2,
                pH = 7.4
            ),
            ServiceReport(
                id = "rep_spa_1",
                customerId = hoaCustomer.id,
                customerName = hoaCustomer.name,
                address = hoaCustomer.address,
                bodyOfWaterId = "bow_spa",
                bodyOfWaterName = "North Hydro Spa",
                flowRateGpm = 58.0,
                filterPressurePsi = 14,
                freeChlorine = 4.0,
                pH = 7.5
            )
        )

        var savedBodiesCount = initialBodies.size

        composeRule.setContent {
            MyApplicationTheme {
                var bodies by remember { mutableStateOf(initialBodies) }
                var selectedId by remember { mutableStateOf("bow_lap") }
                var gpm by remember { mutableDoubleStateOf(145.0) }
                var psi by remember { mutableIntStateOf(18) }
                val selectedBody = bodies.firstOrNull { it.id == selectedId }

                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    CommercialBodySwitcherStrip(
                        customer = hoaCustomer,
                        bodiesOfWater = bodies,
                        selectedBodyId = selectedId,
                        onSelectBody = { body ->
                            selectedId = body.id
                            gpm = body.minFlowRateGpm
                        }
                    )
                    CommercialTelemetryComplianceCard(
                        selectedBody = selectedBody,
                        flowRateGpm = gpm,
                        filterPressurePsi = psi,
                        onFlowRateChange = { gpm = it },
                        onFilterPsiChange = { psi = it }
                    )
                    DailyComplianceLogCard(
                        reports = logs,
                        bodiesOfWater = bodies,
                        selectedBodyId = selectedId
                    )
                    BodiesOfWaterManagerSection(
                        customer = hoaCustomer,
                        bodiesOfWater = bodies,
                        hasAdminAccess = true,
                        onSaveBody = { added ->
                            bodies = bodies + added
                            savedBodiesCount = bodies.size
                        },
                        onDeleteBody = { removed ->
                            bodies = bodies.filterNot { it.id == removed.id }
                            savedBodiesCount = bodies.size
                        }
                    )
                }
            }
        }

        // Verify facility header & optimal initial badges
        composeRule.onNodeWithText("Sunset Palms Aquatic Center").assertIsDisplayed()
        composeRule.onNodeWithTag("commercial_flow_status_badge").assertTextContains("OPTIMAL", substring = true)
        composeRule.onNodeWithTag("commercial_psi_status_badge").assertTextContains("OPTIMAL", substring = true)

        // Drop GPM below 120 GPM threshold -> LOW FLOW alert
        composeRule.onNodeWithTag("commercial_flow_gpm_input").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("commercial_flow_gpm_input").performTextInput("80")
        composeRule.onNodeWithTag("commercial_flow_status_badge").assertTextContains("LOW FLOW")

        // Switch to North Hydro Spa -> minFlow is 50 GPM so 50 GPM is OPTIMAL
        composeRule.onNodeWithTag("body_switcher_chip_bow_spa").performScrollTo().performClick()
        composeRule.onNodeWithTag("commercial_flow_status_badge").assertTextContains("OPTIMAL", substring = true)
        composeRule.onNodeWithTag("compliance_log_row_rep_spa_1").performScrollTo().assertIsDisplayed()

        // Add a third body of water (Kids Splash Pad) via the manager dialog
        composeRule.onNodeWithTag("commercial_add_body_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("body_dialog_name_input").performTextInput("Kids Splash Pad")
        composeRule.onNodeWithTag("body_dialog_type_SPLASH_PAD").performClick()
        composeRule.onNodeWithTag("body_dialog_save_btn").performClick()

        composeRule.waitForIdle()
        assertEquals(3, savedBodiesCount)
    }

    @Test
    fun htmlReport_includesCommercialBadgesOnlyWhenPresent() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val commercialReport = ServiceReport(
            id = "rep_comm_1",
            customerId = "cust_hoa_1",
            customerName = "Sunset Palms HOA",
            address = "500 Resort Way, Tampa, FL",
            bodyOfWaterId = "bow_lap",
            bodyOfWaterName = "Main Lap Pool",
            flowRateGpm = 145.0,
            filterPressurePsi = 18
        )
        val commercialHtml = ReportShareHelper.formatHtmlReport(report = commercialReport, context = context)
        assertTrue(commercialHtml.contains("Main Lap Pool"))
        assertTrue(commercialHtml.contains("145 GPM"))

        val residentialReport = ServiceReport(
            id = "rep_res_1",
            customerId = "cust_res_1",
            customerName = "Jane Doe",
            address = "101 Oak St, Brandon, FL",
            filterPressurePsi = 14
        )
        val residentialHtml = ReportShareHelper.formatHtmlReport(report = residentialReport, context = context)
        assertFalse("Residential HTML reports should not display commercial Body badge", residentialHtml.contains("Body:"))
        assertFalse("Residential HTML reports should not display 0 GPM badge", residentialHtml.contains("GPM"))
    }
}
