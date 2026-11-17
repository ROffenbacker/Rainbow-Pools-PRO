package com.example.ui

import android.app.Application
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.PoolApplication
import com.example.data.model.ChemicalEntity
import com.example.data.model.CompanyChemicalParameters
import com.example.data.model.Customer
import com.example.data.model.Technician
import com.example.data.repository.SyncInfo
import com.example.ui.screens.ChemicalsScreenContent
import com.example.ui.screens.CustomerManageCard
import com.example.ui.screens.CustomerProfileDialog
import com.example.ui.screens.RouteStopCard
import com.example.ui.screens.getCustomerVisualTheme
import com.example.ui.theme.MyApplicationTheme
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp")
class RoleAccessControlTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: PoolApplication

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Application>()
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
        app = context as PoolApplication
    }

    @Test
    fun `nonLeadBottomBarHidesAllAdminDestinations`() {
        composeRule.setContent {
            MyApplicationTheme {
                MainBottomNavBar(
                    destination = NavigationDestination.ROUTE,
                    hasAdminAccess = false,
                    onNavigate = {},
                    onOpenWaterChemistry = {}
                )
            }
        }

        // Field tech tabs are visible
        composeRule.onNodeWithTag("nav_item_route").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_item_service").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_item_water_chemistry").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_item_chemicals").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_item_tech_dashboard").assertIsDisplayed()

        // Admin tabs & labels are completely absent
        composeRule.onNodeWithTag("nav_item_admin_routes").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_item_customers").assertDoesNotExist()
        composeRule.onNodeWithText("Admin").assertDoesNotExist()
        composeRule.onNodeWithText("Accounts").assertDoesNotExist()
        composeRule.onNodeWithText("Billing").assertDoesNotExist()
        composeRule.onNodeWithText("Settings").assertDoesNotExist()
    }

    @Test
    fun `nonLeadTabletRailAndTopBarHideAdminActions`() {
        var isAdmin by androidx.compose.runtime.mutableStateOf(false)

        composeRule.setContent {
            MyApplicationTheme {
                androidx.compose.foundation.layout.Column {
                    MainTopAppBar(
                        destination = NavigationDestination.ROUTE,
                        currentTechFirstName = if (isAdmin) "Robert" else "Alex",
                        hasAdminAccess = isAdmin,
                        syncInfo = SyncInfo(),
                        onTechBadgeClick = {},
                        onAccountClick = {},
                        onWaterChemistryClick = {},
                        onChemicalsClick = {},
                        onSyncClick = {},
                        onSettingsClick = {}
                    )
                    MainSideNavigationRail(
                        destination = NavigationDestination.ROUTE,
                        hasAdminAccess = isAdmin,
                        onNavigate = {},
                        onOpenWaterChemistry = {}
                    )
                }
            }
        }

        // Non-admin: admin rail items & top bar admin controls do NOT exist
        composeRule.onNodeWithTag("top_action_water_chemistry").assertIsDisplayed()
        composeRule.onNodeWithTag("top_action_chemicals").assertIsDisplayed()
        composeRule.onNodeWithTag("top_action_cloud_sync").assertDoesNotExist()
        composeRule.onNodeWithTag("top_action_settings").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_rail_customers").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_rail_customer_management").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_rail_admin_routes").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_rail_invoices").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_rail_portal").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_rail_settings").assertDoesNotExist()

        // Switch to Admin: all admin controls appear
        composeRule.runOnIdle { isAdmin = true }
        composeRule.onNodeWithTag("top_action_cloud_sync").assertIsDisplayed()
        composeRule.onNodeWithTag("top_action_settings").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_rail_customers").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("nav_rail_customer_management").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("nav_rail_admin_routes").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("nav_rail_invoices").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("nav_rail_portal").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("nav_rail_settings").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `chemicalsScreenShowsOnlyStockAndFormulasForNonAdmin`() {
        var hasAdmin by androidx.compose.runtime.mutableStateOf(false)
        val inventory = listOf(
            ChemicalEntity("chem_1", "10.5% Liquid Chlorine", "Sanitizer", 14.0, "Gallons", 4.0)
        )

        composeRule.setContent {
            MyApplicationTheme {
                ChemicalsScreenContent(
                    chemicalInventory = inventory,
                    allReports = emptyList(),
                    companyParams = CompanyChemicalParameters(),
                    hasAdminAccess = hasAdmin,
                    onUpdateChemicalStock = { _, _ -> },
                    onRestockChemical = { _, _ -> },
                    onSelectUnitPreset = {},
                    onUpdateCompanyParameters = {}
                )
            }
        }

        composeRule.onNodeWithTag("chem_tab_stock").assertIsDisplayed()
        composeRule.onNodeWithTag("chem_tab_formulas").assertIsDisplayed()
        composeRule.onNodeWithTag("chem_tab_usage").assertDoesNotExist()
        composeRule.onNodeWithTag("chem_tab_units").assertDoesNotExist()

        composeRule.runOnIdle { hasAdmin = true }
        composeRule.onNodeWithTag("chem_tab_stock").assertIsDisplayed()
        composeRule.onNodeWithTag("chem_tab_usage").assertIsDisplayed()
        composeRule.onNodeWithTag("chem_tab_units").assertIsDisplayed()
        composeRule.onNodeWithTag("chem_tab_formulas").assertIsDisplayed()
    }

    @Test
    fun `customerProfileDialogHidesBillingEditAndReassignmentForNonAdmin`() {
        val sampleCustomer = Customer(
            id = "c_role_1",
            name = "Marcus Vance",
            phone = "813-555-0101",
            email = "marcus@example.com",
            address = "1420 Bloomingdale Ave, Valrico, FL",
            latitude = 27.9384,
            longitude = -82.2480,
            gateCode = "#4412",
            monthlyRate = 185.0,
            serviceDayOfWeek = "Monday",
            assignedTechnician = "Alex Martinez"
        )
        val techs = listOf(
            Technician(id = "t1", name = "Robert Offenbacker", isLead = true),
            Technician(id = "t2", name = "Alex Martinez", isLead = false)
        )

        composeRule.setContent {
            MyApplicationTheme {
                CustomerProfileDialog(
                    customer = sampleCustomer,
                    serviceReports = emptyList(),
                    technicians = techs,
                    hasAdminAccess = false,
                    onDismiss = {},
                    onStartService = {},
                    onEdit = {},
                    onOpenPortal = {},
                    onAssignTechnician = {},
                    onReassignDay = {},
                    onLogWaterChemistry = {}
                )
            }
        }

        // Billing / edit / admin assignment controls are hidden for non-admin
        composeRule.onNodeWithTag("profile_rate_badge").assertDoesNotExist()
        composeRule.onNodeWithTag("profile_edit_btn").assertDoesNotExist()
        composeRule.onNodeWithTag("profile_admin_assignment_card").assertDoesNotExist()

        // Field tech operational controls stay visible
        composeRule.onNodeWithTag("dialog_service_pool_button").assertIsDisplayed()
        composeRule.onNodeWithTag("dialog_water_chemistry_button").assertIsDisplayed()
        composeRule.onNodeWithText("Gate & Backyard Access").assertIsDisplayed()
    }

    @Test
    fun `mainViewModelBlocksAdminNavigationWhenSwitchedToNonLeadTech`() {
        val viewModel = MainViewModel(app)
        val robertLead = Technician(id = "t1", name = "Robert Offenbacker", truckNumber = "Truck #1", isLead = true)
        val alexTech = Technician(id = "t2", name = "Alex Martinez", truckNumber = "Truck #2", isLead = false)

        viewModel.authenticateTechnician(robertLead)
        assertTrue(viewModel.hasAdminAccess.value)
        viewModel.navigateTo(NavigationDestination.ADMIN_ROUTES)
        assertEquals(NavigationDestination.ADMIN_ROUTES, viewModel.currentDestination.value)

        // Switch to non-lead technician: revokes admin, redirects to ROUTE
        viewModel.authenticateTechnician(alexTech)
        assertFalse(viewModel.hasAdminAccess.value)
        assertEquals(NavigationDestination.ROUTE, viewModel.currentDestination.value)

        val dummyCust = Customer("c_x", "Test Pool", "555", "t@e.com", "Addr", 27.9, -82.2, assignedTechnician = "Alex Martinez")

        // Attempting admin navigation or admin shortcuts stays on ROUTE
        viewModel.navigateTo(NavigationDestination.INVOICES)
        assertEquals(NavigationDestination.ROUTE, viewModel.currentDestination.value)

        viewModel.navigateTo(NavigationDestination.SETTINGS)
        assertEquals(NavigationDestination.ROUTE, viewModel.currentDestination.value)

        viewModel.navigateTo(NavigationDestination.CUSTOMER_MANAGEMENT)
        assertEquals(NavigationDestination.ROUTE, viewModel.currentDestination.value)

        viewModel.navigateTo(NavigationDestination.CUSTOMERS)
        assertEquals(NavigationDestination.ROUTE, viewModel.currentDestination.value)

        viewModel.navigateTo(NavigationDestination.ADMIN_ROUTES)
        assertEquals(NavigationDestination.ROUTE, viewModel.currentDestination.value)

        viewModel.editCustomerFromProfile(dummyCust)
        assertEquals(NavigationDestination.ROUTE, viewModel.currentDestination.value)

        viewModel.openCustomerPortal(dummyCust)
        assertEquals(NavigationDestination.ROUTE, viewModel.currentDestination.value)
    }

    @Test
    fun `mainViewModelFiltersVisibleCustomersStrictlyToAssignedTechnician`() {
        val db = app.database
        val robertCust = Customer("c_rob", "Robert Account", "555-1", "r@e.com", "101 A St", 27.93, -82.24, assignedTechnician = "Robert Offenbacker")
        val derekCust = Customer("c_derek", "Derek Account", "555-2", "d@e.com", "202 B St", 27.91, -82.25, assignedTechnician = "Derek Fields")
        val jordanCust = Customer("c_jor", "Jordan Account", "555-3", "j@e.com", "303 C St", 27.92, -82.26, assignedTechnician = "Jordan Taylor")
        val robertLead = Technician(id = "t1", name = "Robert Offenbacker", truckNumber = "Truck #1", isLead = true)
        val derekTech = Technician(id = "t_derek", name = "Derek Fields", truckNumber = "Truck #9", isLead = false)
        val noraTech = Technician(id = "t_nora", name = "Nora Lane", truckNumber = "Truck #8", isLead = false)

        runBlocking(Dispatchers.IO) {
            // Ensure Room onCreate callback triggers before inserting isolated test accounts
            db.customerDao().getCustomerCount()
            db.customerDao().insertCustomers(listOf(robertCust, derekCust, jordanCust))
            db.technicianDao().insertTechnicians(listOf(robertLead, derekTech, noraTech))
        }

        val viewModel = MainViewModel(app)
        var capturedWeeklyNames by androidx.compose.runtime.mutableStateOf<List<String>>(emptyList())
        composeRule.setContent {
            val collected by viewModel.weeklyProgressSummary.collectAsState()
            capturedWeeklyNames = collected.teamEntries.map { it.technicianName }
        }

        // Lead / Admin sees all accounts including unassigned/other techs' accounts
        viewModel.authenticateTechnician(robertLead)
        composeRule.waitUntil(timeoutMillis = 5000) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            val ids = viewModel.visibleCustomers.value.map { it.id }.toSet()
            ids.containsAll(listOf("c_rob", "c_derek", "c_jor"))
        }

        // Start servicing Robert's account as lead
        viewModel.startServiceForCustomer(robertCust)
        assertEquals("c_rob", viewModel.activeReportCustomer.value?.id)

        // Switch to Derek Fields: sees ONLY Derek's assigned account, previous Robert selection cleared
        viewModel.authenticateTechnician(derekTech)
        composeRule.waitUntil(timeoutMillis = 5000) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            viewModel.visibleCustomers.value.map { it.id } == listOf("c_derek")
        }
        assertEquals(listOf("c_derek"), viewModel.visibleCustomers.value.map { it.id })
        assertNull(viewModel.activeReportCustomer.value)

        // Direct attempt by Derek to open/service Robert's or Jordan's account is blocked
        viewModel.openCustomerProfile(robertCust)
        assertNull(viewModel.selectedCustomerProfile.value)
        viewModel.startServiceForCustomer(jordanCust)
        assertNull(viewModel.activeReportCustomer.value)
        viewModel.openWaterChemistryForCustomer(robertCust)
        assertNull(viewModel.chemistryCustomer.value)

        // Switch to Nora Lane (0 assigned accounts): sees 0 accounts, never falls back to whole DB
        viewModel.authenticateTechnician(noraTech)
        composeRule.waitUntil(timeoutMillis = 5000) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            viewModel.visibleCustomers.value.isEmpty() && capturedWeeklyNames == listOf("Nora Lane")
        }
        assertTrue(viewModel.visibleCustomers.value.isEmpty())
        assertEquals(listOf("Nora Lane"), capturedWeeklyNames)
    }

    @Test
    fun `customerVisualThemesDifferentiateAdjacentCustomersAndCardsRenderProfoundly`() {
        val customerA = Customer(
            id = "cust_alpha",
            name = "Marcus Vance",
            phone = "813-555-0101",
            email = "marcus@example.com",
            address = "100 Blue Lagoon Way",
            latitude = 27.93,
            longitude = -82.24,
            poolGallons = 15000,
            poolType = "Chlorine",
            surfaceType = "Plaster",
            gateCode = "#1234",
            petWarning = "Friendly golden retriever"
        )
        val customerB = Customer(
            id = "cust_beta",
            name = "Clara Sterling",
            phone = "813-555-0202",
            email = "clara@example.com",
            address = "405 Bayshore Terrace",
            latitude = 27.94,
            longitude = -82.25,
            poolGallons = 18000,
            poolType = "Chlorine",
            surfaceType = "Plaster"
        )
        val themeA = getCustomerVisualTheme(customerA)
        val themeB = getCustomerVisualTheme(customerB)
        assertNotEquals(themeA.variantId, themeB.variantId)
        assertNotEquals(themeA.primaryColor, themeB.primaryColor)

        composeRule.setContent {
            MyApplicationTheme {
                androidx.compose.foundation.layout.Column(
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    RouteStopCard(
                        stopNumber = 1,
                        customer = customerA,
                        onNavigate = {},
                        onStartService = {},
                        onSendReminder = {}
                    )
                    CustomerManageCard(
                        customer = customerB,
                        serviceReports = emptyList(),
                        hasAdminAccess = false,
                        onStartService = {},
                        onOpenPortal = {},
                        onEdit = {},
                        onDelete = {},
                        onCreateInvoice = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("route_stop_card_cust_alpha").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("start_service_button_cust_alpha").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("customer_card_cust_beta").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("service_customer_button_cust_beta").performScrollTo().assertIsDisplayed()
    }
}
