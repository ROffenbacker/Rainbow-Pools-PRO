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
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.PoolApplication
import com.example.data.model.ChemicalEntity
import com.example.data.model.CompanyChemicalParameters
import com.example.data.model.Customer
import com.example.data.model.Invoice
import com.example.data.model.Technician
import com.example.data.model.WorkOrder
import com.example.data.repository.SyncInfo
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.example.ui.screens.ChemicalsScreenContent
import com.example.ui.screens.CustomerManageCard
import com.example.ui.screens.CustomerProfileDialog
import com.example.ui.screens.RouteStopCard
import com.example.ui.screens.TechnicianLoginScreen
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

        // Field tech tabs are focused & clean (Route, Maps, Service only — Progress/Analytics is Admin-only)
        composeRule.onNodeWithTag("nav_item_route").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_item_maps").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_item_service").assertIsDisplayed()

        // Progress, Standalone Water/Chemical log, Truck & Depot Chemical Stock, & Admin tabs/labels are completely absent for non-admin Field Techs
        composeRule.onNodeWithTag("nav_item_tech_dashboard").assertDoesNotExist()
        composeRule.onNodeWithText("Progress").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_item_water_chemistry").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_item_chemicals").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_item_admin_routes").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_item_customers").assertDoesNotExist()
        composeRule.onNodeWithText("Water").assertDoesNotExist()
        composeRule.onNodeWithText("Chems").assertDoesNotExist()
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

        // Non-admin: Route & Maps rail items visible; header cloud/admin/AI & Progress controls do NOT exist
        composeRule.onNodeWithTag("nav_rail_route").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_rail_maps").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_rail_tech_dashboard").assertDoesNotExist()
        composeRule.onNodeWithTag("top_action_google_account").assertDoesNotExist()
        composeRule.onNodeWithTag("top_action_water_chemistry").assertDoesNotExist()
        composeRule.onNodeWithTag("top_action_chemicals").assertDoesNotExist()
        composeRule.onNodeWithTag("top_action_cloud_sync").assertDoesNotExist()
        composeRule.onNodeWithTag("top_action_settings").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_rail_chemicals").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_rail_gemini_ai").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_rail_customers").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_rail_customer_management").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_rail_admin_routes").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_rail_invoices").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_rail_portal").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_rail_settings").assertDoesNotExist()

        // Switch to Admin: all admin controls (including Progress rail item) appear
        composeRule.runOnIdle { isAdmin = true }
        composeRule.onNodeWithTag("top_action_google_account").assertIsDisplayed()
        composeRule.onNodeWithTag("top_action_cloud_sync").assertIsDisplayed()
        composeRule.onNodeWithTag("top_action_settings").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_rail_tech_dashboard").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("nav_rail_chemicals").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("nav_rail_gemini_ai").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("nav_rail_customers").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("nav_rail_customer_management").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("nav_rail_admin_routes").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("nav_rail_invoices").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("nav_rail_portal").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("nav_rail_settings").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `clickingAdminOpensDedicatedFullScreenWithOwnMenus`() {
        val db = app.database
        val robertLead = Technician(id = "t1", name = "Robert Offenbacker", truckNumber = "Truck #1", isLead = true, isActive = true)
        runBlocking(Dispatchers.IO) {
            db.customerDao().getCustomerCount()
            db.technicianDao().insertTechnicians(listOf(robertLead))
        }

        val viewModel = MainViewModel(app)
        viewModel.unlockAppBiometricSuccess()
        viewModel.authenticateTechnician(robertLead)

        composeRule.setContent {
            MyApplicationTheme {
                MainScreen(
                    viewModel = viewModel,
                    onTriggerBiometric = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Field bar is visible on Route; click "Admin"
        composeRule.onNodeWithTag("pool_water_header").assertIsDisplayed()
        composeRule.onNodeWithTag("bottom_nav_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_item_admin_routes").performClick()
        composeRule.waitForIdle()

        // Opens dedicated full-screen Admin screen with its own top/bottom menus, hiding field bars
        composeRule.onNodeWithTag("admin_dedicated_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_command_top_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_bottom_nav_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("bottom_nav_bar").assertDoesNotExist()
        composeRule.onNodeWithTag("pool_water_header").assertDoesNotExist()
        composeRule.onNodeWithTag("admin_menu_card_routes").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_chem_logs_space_card").assertIsDisplayed()

        // Open a specific sub-menu (Team & PINs) and return cleanly to Admin Menu
        composeRule.onNodeWithTag("admin_menu_lazy_column")
            .performScrollToNode(hasTestTag("admin_menu_card_techs"))
        composeRule.onNodeWithTag("admin_menu_card_techs").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Field Service Technicians").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_open_menu_btn").assertIsDisplayed()

        composeRule.onNodeWithTag("admin_back_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_menu_card_routes").assertIsDisplayed()

        // Exit Admin returns to the Field App cleanly
        composeRule.onNodeWithTag("admin_exit_to_field_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pool_water_header").assertIsDisplayed()
        composeRule.onNodeWithTag("bottom_nav_bar").assertIsDisplayed()
    }

    @Test
    fun `routeScreenUsesCalendarDayPickerInsteadOfDayStripAndHidesLargeWeatherBanner`() {
        val app = ApplicationProvider.getApplicationContext<PoolApplication>()
        val db = app.database
        val alexTech = Technician(id = "t_cal", name = "Alex Tech", truckNumber = "Truck #2", isLead = false, isActive = true)
        runBlocking(Dispatchers.IO) {
            db.technicianDao().insertTechnicians(listOf(alexTech))
        }
        val viewModel = MainViewModel(app)
        viewModel.unlockAppBiometricSuccess()
        viewModel.authenticateTechnician(alexTech)

        composeRule.setContent {
            MyApplicationTheme {
                MainScreen(
                    viewModel = viewModel,
                    onTriggerBiometric = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Bulky day-of-week chip row and large red weather banner are gone
        composeRule.onNodeWithTag("day_selector_row").assertDoesNotExist()
        composeRule.onNodeWithTag("major_weather_alert_banner").assertDoesNotExist()

        // Compact calendar icon day picker is visible and switches route day cleanly
        composeRule.onNodeWithTag("route_day_calendar_button").assertIsDisplayed()
        composeRule.onNodeWithTag("route_day_calendar_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("route_day_picker_menu").assertIsDisplayed()
        composeRule.onNodeWithTag("day_chip_Friday").performClick()
        composeRule.waitForIdle()
        assertEquals("Friday", viewModel.selectedDay.value)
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

        // Billing / edit / admin assignment & standalone chemical log button are hidden
        composeRule.onNodeWithTag("profile_rate_badge").assertDoesNotExist()
        composeRule.onNodeWithTag("profile_edit_btn").assertDoesNotExist()
        composeRule.onNodeWithTag("profile_admin_assignment_card").assertDoesNotExist()
        composeRule.onNodeWithTag("dialog_water_chemistry_button").assertDoesNotExist()

        // Field tech operational controls stay visible (Service Pool opens Service Report / visit)
        composeRule.onNodeWithTag("dialog_service_pool_button").assertIsDisplayed()
        composeRule.onNodeWithText("Gate & Backyard", substring = true).assertIsDisplayed()
    }

    @Test
    fun customerProfileDialogDisplaysLinkedInvoicesAndWorkOrders() {
        val sampleCustomer = Customer(
            id = "c_link",
            name = "Jordan & Casey",
            phone = "555-1234",
            email = "jordan@example.com",
            address = "770 Palm Way, Tampa, FL",
            latitude = 27.95,
            longitude = -82.45
        )
        val invoices = listOf(
            Invoice(
                id = "inv_1",
                invoiceNumber = "INV-2026-901",
                customerId = "c_link",
                customerName = "Jordan & Casey",
                customerEmail = "jordan@example.com",
                amount = 175.0,
                status = "PENDING",
                description = "Monthly Pool Care"
            )
        )
        val workOrders = listOf(
            WorkOrder(
                id = "wo_1",
                customerId = "c_link",
                customerName = "Jordan & Casey",
                category = "Pump / Motor Repair",
                priority = "Urgent",
                status = "SCHEDULED"
            )
        )

        composeRule.setContent {
            MyApplicationTheme {
                CustomerProfileDialog(
                    customer = sampleCustomer,
                    serviceReports = emptyList(),
                    technicians = emptyList(),
                    hasAdminAccess = true,
                    customerInvoices = invoices,
                    customerWorkOrders = workOrders,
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

        composeRule.onNodeWithTag("profile_lazy_column").performScrollToNode(hasTestTag("profile_invoices_card"))
        composeRule.onNodeWithTag("profile_invoices_card").assertIsDisplayed()
        composeRule.onNodeWithText("Linked Billing & Invoices (1)", substring = true).assertIsDisplayed()

        composeRule.onNodeWithTag("profile_lazy_column").performScrollToNode(hasTestTag("profile_work_orders_card"))
        composeRule.onNodeWithTag("profile_work_orders_card").assertIsDisplayed()
        composeRule.onNodeWithText("Work Orders & Repairs (1)", substring = true).assertIsDisplayed()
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

        viewModel.navigateTo(NavigationDestination.CHEMICALS)
        assertEquals(NavigationDestination.ROUTE, viewModel.currentDestination.value)

        viewModel.navigateTo(NavigationDestination.TECH_DASHBOARD)
        assertEquals(NavigationDestination.ROUTE, viewModel.currentDestination.value)

        viewModel.editCustomerFromProfile(dummyCust)
        assertEquals(NavigationDestination.ROUTE, viewModel.currentDestination.value)

        // Maps destination IS allowed for non-lead technicians
        viewModel.navigateTo(NavigationDestination.MAPS)
        assertEquals(NavigationDestination.MAPS, viewModel.currentDestination.value)

        viewModel.openCustomerPortal(dummyCust)
        assertEquals(NavigationDestination.MAPS, viewModel.currentDestination.value)

        // Switching back to Admin allows TECH_DASHBOARD (Progress)
        viewModel.authenticateTechnician(robertLead)
        assertTrue(viewModel.hasAdminAccess.value)
        viewModel.navigateTo(NavigationDestination.TECH_DASHBOARD)
        assertEquals(NavigationDestination.TECH_DASHBOARD, viewModel.currentDestination.value)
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
        assertNull(viewModel.activeReportCustomer.value)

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

    @Test
    fun `routeScreenDeclutteredAndMapsCardMovedToDedicatedMapsScreen`() {
        val viewModel = MainViewModel(app)
        var showMaps by androidx.compose.runtime.mutableStateOf(false)

        composeRule.setContent {
            MyApplicationTheme {
                if (!showMaps) {
                    com.example.ui.screens.RouteScreen(
                        viewModel = viewModel,
                        onStartService = {},
                        hasAdminAccess = false
                    )
                } else {
                    com.example.ui.screens.MapsScreen(
                        viewModel = viewModel,
                        hasAdminAccess = false,
                        onStartService = {},
                        onNavigateBackToRoute = { showMaps = false }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        // RouteScreen shows daily stops first, removes busy Distance/Drive Time tiles, and hides admin clutter from Field Techs
        composeRule.onNodeWithTag("daily_route_stops_header").assertIsDisplayed()
        composeRule.onNodeWithText("Distance").assertDoesNotExist()
        composeRule.onNodeWithText("Drive Time").assertDoesNotExist()
        composeRule.onNodeWithTag("route_screen_lazy_column")
            .performScrollToNode(hasTestTag("route_metrics_card"))
        composeRule.onNodeWithTag("route_metrics_card").assertIsDisplayed()
        composeRule.onNodeWithTag("gps_optimize_button").assertIsDisplayed()
        composeRule.onNodeWithTag("open_maps_section_button").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_weather_evap_button").assertDoesNotExist()
        composeRule.onNodeWithTag("schedule_alert_button").assertDoesNotExist()
        composeRule.onNodeWithTag("route_start_point_label").assertDoesNotExist()
        composeRule.onNodeWithTag("daily_route_map_card").assertDoesNotExist()
        composeRule.onNodeWithTag("weekly_schedule_viz_card").assertDoesNotExist()

        // Dedicated MapsScreen renders the map card cleanly
        composeRule.runOnIdle { showMaps = true }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("maps_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("daily_route_map_card").assertIsDisplayed()
    }

    @Test
    fun `introLoginScreenSeparatesFieldTechAndAdminPortals`() {
        val db = app.database
        val robertLead = Technician(id = "t1", name = "Robert Offenbacker", truckNumber = "Truck #1", isLead = true, isActive = true)
        val alexTech = Technician(id = "t2", name = "Alex Martinez", truckNumber = "Truck #2", isLead = false, isActive = true)

        runBlocking(Dispatchers.IO) {
            db.customerDao().getCustomerCount()
            db.technicianDao().insertTechnicians(listOf(robertLead, alexTech))
        }

        val viewModel = MainViewModel(app)
        composeRule.setContent {
            MyApplicationTheme {
                TechnicianLoginScreen(viewModel = viewModel)
            }
        }

        composeRule.waitUntil(timeoutMillis = 5000) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            viewModel.allTechnicians.value.any { it.id == "t2" }
        }

        composeRule.onNodeWithTag("intro_login_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("intro_role_selector").assertIsDisplayed()
        composeRule.onNodeWithTag("role_door_tech").assertIsDisplayed()
        composeRule.onNodeWithTag("role_door_admin").assertIsDisplayed()

        // Login screen defaults directly to the 4-digit PIN keypad
        composeRule.onNodeWithTag("pin_key_1").assertIsDisplayed()
        composeRule.onNodeWithTag("tech_profile_t2").assertDoesNotExist()

        // Tapping Show Profiles reveals Field Tech door profiles and hides admin profile
        composeRule.onNodeWithTag("toggle_pin_keypad_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tech_profile_t2").assertIsDisplayed()
        composeRule.onNodeWithTag("tech_profile_t1").assertDoesNotExist()

        // Switching to Admin Portal door reveals Admin profile and hides Field Tech profiles
        composeRule.onNodeWithTag("role_door_admin").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tech_profile_t1").assertIsDisplayed()
        composeRule.onNodeWithTag("tech_profile_t2").assertDoesNotExist()
    }

    @Test
    fun `adminAndFieldTechLoginsTriggerAnimatedPortalDoor`() {
        val db = app.database
        val robertLead = Technician(id = "t1", name = "Robert Offenbacker", pin = "1234", truckNumber = "Truck #1", isLead = true, isActive = true)
        val alexTech = Technician(id = "t2", name = "Alex Martinez", pin = "2222", truckNumber = "Truck #2", isLead = false, isActive = true)

        runBlocking(Dispatchers.IO) {
            db.customerDao().getCustomerCount()
            db.stripeConfigDao().insertConfig(
                com.example.data.model.StripeConfig(id = 1, masterPin = "1234", biometricLockEnabled = false)
            )
            db.technicianDao().insertTechnicians(listOf(robertLead, alexTech))
        }

        val viewModel = MainViewModel(app)
        viewModel.unlockAppBiometricSuccess()
        composeRule.setContent {
            MyApplicationTheme {
                MainScreen(
                    viewModel = viewModel,
                    onTriggerBiometric = {}
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 5000) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            viewModel.allTechnicians.value.any { it.id == "t1" }
        }

        // Open Admin Portal door and sign in directly with Admin PIN on default PIN Keypad
        composeRule.onNodeWithTag("role_door_admin").performClick()
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithTag("pin_key_1").performClick()
        composeRule.onNodeWithTag("pin_key_2").performClick()
        composeRule.onNodeWithTag("pin_key_3").performClick()
        composeRule.onNodeWithTag("pin_key_4").performClick()

        composeRule.waitUntil(timeoutMillis = 5000) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            composeRule.mainClock.advanceTimeBy(40)
            viewModel.isTechnicianAuthenticated.value && viewModel.showAdminPortalDoor.value
        }

        // Animated Admin Portal Door opens cleanly over the workspace
        composeRule.onNodeWithTag("admin_portal_door_overlay").assertIsDisplayed()
        composeRule.onNodeWithText("ADMIN PORTAL UNLOCKED").assertIsDisplayed()

        // Tapping skip enters the live Admin workspace cleanly
        composeRule.onNodeWithTag("admin_portal_door_skip_btn").performClick()
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_portal_door_overlay").assertDoesNotExist()
        composeRule.onNodeWithTag("pool_water_header").assertIsDisplayed()
        composeRule.onNodeWithTag("top_action_google_account").assertIsDisplayed()

        // Sign out and sign in directly as Field Tech on default PIN Keypad -> Tailored Field Portal Door triggers smoothly!
        composeRule.runOnIdle { viewModel.logoutTechnician() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("role_door_tech").performClick()
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithTag("pin_key_2").performClick()
        composeRule.onNodeWithTag("pin_key_2").performClick()
        composeRule.onNodeWithTag("pin_key_2").performClick()
        composeRule.onNodeWithTag("pin_key_2").performClick()

        composeRule.waitUntil(timeoutMillis = 5000) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            composeRule.mainClock.advanceTimeBy(40)
            viewModel.isTechnicianAuthenticated.value && viewModel.showAdminPortalDoor.value
        }

        composeRule.onNodeWithTag("admin_portal_door_overlay").assertIsDisplayed()
        composeRule.onNodeWithText("FIELD PORTAL UNLOCKED").assertIsDisplayed()

        composeRule.onNodeWithTag("admin_portal_door_skip_btn").performClick()
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_portal_door_overlay").assertDoesNotExist()
        composeRule.onNodeWithTag("pool_water_header").assertIsDisplayed()

        // Verify bundled webadmin portal also includes the 3D animated portal door for both Admin and Field Tech
        val webHtml = app.assets.open("webadmin/index.html").bufferedReader().use { it.readText() }
        assertTrue(webHtml.contains("admin-portal-door-overlay"))
        assertTrue(webHtml.contains("playAdminPortalDoorAnimation"))
        assertTrue(webHtml.contains("Field Portal Unlocked"))
    }

    @Test
    fun `customAdminMasterPinEnforcedAcrossKeypadAndAdminVerification`() {
        val db = app.database
        runBlocking(Dispatchers.IO) {
            db.technicianDao().getAllTechniciansDirect().forEach {
                db.technicianDao().deleteTechnician(it)
            }
            com.example.data.local.PoolDatabase.seedDatabase(db, forceOverwrite = true)
        }

        try {
            val viewModel = MainViewModel(app)
            composeRule.waitUntil(timeoutMillis = 5000) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                viewModel.stripeConfig.value != null && viewModel.allTechnicians.value.any { it.isLead }
            }

            // Seeded defaults carry minimal timestamp 1L so remote/cloud saves aren't overwritten on reinstall
            assertEquals(1L, runBlocking(Dispatchers.IO) { db.stripeConfigDao().getConfigDirect()?.lastModified })
            assertEquals(1L, runBlocking(Dispatchers.IO) { db.technicianDao().getTechnicianById("tech_001")?.lastModified })

            // Admin updates PIN to 9142
            viewModel.updateAdminPin("9142")
            composeRule.waitUntil(timeoutMillis = 5000) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                com.example.util.CredentialHasher.verifyPin("9142", viewModel.stripeConfig.value?.masterPin.orEmpty()) &&
                    com.example.util.CredentialHasher.verifyPin("9142", viewModel.allTechnicians.value.firstOrNull { it.id == "tech_001" }?.pin.orEmpty())
            }

            // Old default 1234 MUST be rejected everywhere once 9142 is configured
            val oldLoginResult = runBlocking { viewModel.loginWithPin("1234") }
            assertFalse(oldLoginResult)
            assertFalse(viewModel.verifyAdminPin("1234"))
            assertFalse(viewModel.unlockAppWithPin("1234"))

            // New PIN 9142 MUST succeed everywhere
            val newLoginResult = runBlocking { viewModel.loginWithPin("9142") }
            assertTrue(newLoginResult)
            assertTrue(viewModel.hasAdminAccess.value)
            assertTrue(viewModel.verifyAdminPin("9142"))
            assertTrue(viewModel.unlockAppWithPin("9142"))

            // Even if tech_001 still had "1234" from an older snapshot while stripeConfig.masterPin is "9142",
            // 9142 must unlock Admin and stale 1234 must remain blocked.
            runBlocking(Dispatchers.IO) {
                val lead = db.technicianDao().getTechnicianById("tech_001")!!
                db.technicianDao().insertTechnician(lead.copy(pin = "1234", lastModified = 1L))
            }
            composeRule.waitUntil(timeoutMillis = 5000) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                viewModel.allTechnicians.value.firstOrNull { it.id == "tech_001" }?.pin == "1234"
            }
            assertFalse(runBlocking { viewModel.loginWithPin("1234") })
            assertTrue(runBlocking { viewModel.loginWithPin("9142") })
        } finally {
            runBlocking(Dispatchers.IO) {
                db.technicianDao().getAllTechniciansDirect().forEach {
                    db.technicianDao().deleteTechnician(it)
                }
                com.example.data.local.PoolDatabase.seedDatabase(db, forceOverwrite = true)
            }
        }
    }

    @Test
    fun `themeModesResolveCleanlyAndFieldTechCanCycleThemeWithoutHourRestrictions`() {
        // 1. Standard theme modes follow Auto (system), Dark, and Light cleanly
        assertTrue(
            com.example.ui.theme.resolveDarkTheme(
                themeMode = com.example.ui.theme.AppThemeMode.DARK,
                systemInDarkTheme = false
            )
        )
        assertFalse(
            com.example.ui.theme.resolveDarkTheme(
                themeMode = com.example.ui.theme.AppThemeMode.LIGHT,
                systemInDarkTheme = true
            )
        )
        assertTrue(
            com.example.ui.theme.resolveDarkTheme(
                themeMode = com.example.ui.theme.AppThemeMode.AUTO,
                systemInDarkTheme = true
            )
        )
        assertFalse(
            com.example.ui.theme.resolveDarkTheme(
                themeMode = com.example.ui.theme.AppThemeMode.AUTO,
                systemInDarkTheme = false
            )
        )

        // 2. Compose MyApplicationTheme reacts dynamically to themeMode changes
        var selectedMode by mutableStateOf(com.example.ui.theme.AppThemeMode.LIGHT)
        var observedDark = true

        composeRule.setContent {
            MyApplicationTheme(themeMode = selectedMode) {
                observedDark = com.example.ui.theme.LocalIsDarkTheme.current
            }
        }

        composeRule.runOnIdle {
            assertFalse("LIGHT mode should render Light theme", observedDark)
            selectedMode = com.example.ui.theme.AppThemeMode.DARK
        }
        composeRule.runOnIdle {
            assertTrue("DARK mode should render Dark theme", observedDark)
        }

        // 3. Field tech can freely cycle through all themes via the Light/Dark theme button
        val viewModel = MainViewModel(app)
        viewModel.setAppThemeMode(com.example.ui.theme.AppThemeMode.AUTO)
        val fieldTech = Technician(
            id = "tech_field_theme",
            name = "Alex Rivera",
            pin = "5678",
            isLead = false,
            isActive = true
        )
        viewModel.authenticateTechnician(fieldTech)
        assertFalse(viewModel.hasAdminAccess.value)

        // New custom themes resolve expected dark/light luminance
        assertFalse(com.example.ui.theme.resolveDarkTheme(com.example.ui.theme.AppThemeMode.EMERALD_OASIS, systemInDarkTheme = true))
        assertFalse(com.example.ui.theme.resolveDarkTheme(com.example.ui.theme.AppThemeMode.SUNSET_CORAL, systemInDarkTheme = true))
        assertTrue(com.example.ui.theme.resolveDarkTheme(com.example.ui.theme.AppThemeMode.OBSIDIAN_CARBON, systemInDarkTheme = false))
        assertTrue(com.example.ui.theme.resolveDarkTheme(com.example.ui.theme.AppThemeMode.DEEP_REEF, systemInDarkTheme = false))

        viewModel.cycleAppThemeMode()
        assertEquals(com.example.ui.theme.AppThemeMode.DARK, viewModel.appThemeMode.value)
        viewModel.cycleAppThemeMode()
        assertEquals(com.example.ui.theme.AppThemeMode.LIGHT, viewModel.appThemeMode.value)
        viewModel.cycleAppThemeMode()
        assertEquals(com.example.ui.theme.AppThemeMode.EMERALD_OASIS, viewModel.appThemeMode.value)
        viewModel.cycleAppThemeMode()
        assertEquals(com.example.ui.theme.AppThemeMode.SUNSET_CORAL, viewModel.appThemeMode.value)
        viewModel.cycleAppThemeMode()
        assertEquals(com.example.ui.theme.AppThemeMode.OBSIDIAN_CARBON, viewModel.appThemeMode.value)
        viewModel.cycleAppThemeMode()
        assertEquals(com.example.ui.theme.AppThemeMode.DEEP_REEF, viewModel.appThemeMode.value)
        viewModel.cycleAppThemeMode()
        assertEquals(com.example.ui.theme.AppThemeMode.SUN_GLARE, viewModel.appThemeMode.value)
        viewModel.cycleAppThemeMode()
        assertEquals(com.example.ui.theme.AppThemeMode.AUTO, viewModel.appThemeMode.value)
    }
}
