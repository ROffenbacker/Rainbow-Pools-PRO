package com.example.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.example.data.model.Customer
import com.example.data.repository.SyncInfo
import com.example.ui.MainTopAppBar
import com.example.ui.NavigationDestination
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp")
class CompactPhoneCardLayoutTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `getCustomerInitials ignores ampersands and punctuation tokens`() {
        assertEquals("AC", getCustomerInitials("Amanda & Christopher Williams"))
        assertEquals("BC", getCustomerInitials("Benson Court Estates"))
        assertEquals("RS", getCustomerInitials("Robert and Sarah"))
        assertEquals("RP", getCustomerInitials("   "))
    }

    @Test
    fun `CustomerManageCard on 360dp phone gives full space to Service Pool and Profile buttons`() {
        val customer = Customer(
            id = "cust_amanda",
            name = "Amanda & Christopher Williams",
            phone = "813-555-0199",
            email = "amanda@example.com",
            address = "6610 E Whiteway Dr, Temple Terrace, FL 33617",
            latitude = 28.0353,
            longitude = -82.3892,
            poolGallons = 30000,
            poolType = "Saltwater",
            surfaceType = "Pebble",
            monthlyRate = 260.0,
            serviceDayOfWeek = "Tuesday",
            stopOrder = 1,
            gateCode = "Electric Gate: #1055",
            petWarning = "No pets",
            assignedTechnician = "Robert"
        )

        composeRule.setContent {
            MyApplicationTheme(darkTheme = true) {
                Box(modifier = Modifier.width(360.dp).padding(12.dp)) {
                    CustomerManageCard(
                        customer = customer,
                        serviceReports = emptyList(),
                        hasAdminAccess = true,
                        onCardClick = {},
                        onStartService = {},
                        onOpenPortal = {},
                        onEdit = {},
                        onDelete = {},
                        onLogWaterChemistry = {},
                        onCreateInvoice = {}
                    )
                }
            }
        }

        // Initials should be "AC", never "A&"
        composeRule.onNodeWithText("AC").assertIsDisplayed()
        composeRule.onNodeWithText("Amanda & Christopher Williams").assertIsDisplayed()
        composeRule.onNodeWithText("6610 E Whiteway Dr, Temple Terrace, FL 33617").assertIsDisplayed()
        composeRule.onNodeWithText("Service Pool").assertIsDisplayed()
        composeRule.onNodeWithText("Profile").assertIsDisplayed()
        composeRule.onNodeWithText("Call").assertIsDisplayed()
        composeRule.onNodeWithText("Edit").assertIsDisplayed()
        composeRule.onNodeWithText("Bill").assertIsDisplayed()

        val serviceBtnWidth = composeRule
            .onNodeWithTag("service_customer_button_cust_amanda")
            .getUnclippedBoundsInRoot()
            .width
        val profileBtnWidth = composeRule
            .onNodeWithTag("view_profile_btn_cust_amanda")
            .getUnclippedBoundsInRoot()
            .width

        assertTrue(
            "Service Pool button should be wide enough to display full label (was $serviceBtnWidth)",
            serviceBtnWidth >= 120.dp
        )
        assertTrue(
            "Profile button should be wide enough to display full label (was $profileBtnWidth)",
            profileBtnWidth >= 100.dp
        )
    }

    @Test
    fun `MainTopAppBar on 360dp phone keeps Rainbow Pools title and destination readable`() {
        composeRule.setContent {
            MyApplicationTheme(darkTheme = true) {
                Box(modifier = Modifier.width(360.dp)) {
                    MainTopAppBar(
                        destination = NavigationDestination.CUSTOMERS,
                        showBackButton = true,
                        onBackClick = {},
                        currentTechFirstName = "Robert",
                        hasAdminAccess = true,
                        syncInfo = SyncInfo(isOnline = true, isSyncing = false, pendingCount = 0),
                        isGoogleConnected = true,
                        onTechBadgeClick = {},
                        onAccountClick = {},
                        onSyncClick = {},
                        onSettingsClick = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("pool_water_header").assertIsDisplayed()
        composeRule.onNodeWithTag("top_nav_back_button").assertIsDisplayed()
        composeRule.onNodeWithTag("top_tech_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("top_action_google_account").assertIsDisplayed()
        composeRule.onNodeWithTag("top_action_cloud_sync").assertIsDisplayed()
        composeRule.onNodeWithTag("top_action_settings").assertIsDisplayed()
        composeRule.onNodeWithTag("top_last_sync_indicator").assertIsDisplayed()
        composeRule.onNodeWithTag("top_offline_mode_indicator").assertDoesNotExist()
        composeRule.onNodeWithTag("top_greeting_date_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("top_weather_radar_pill").assertIsDisplayed()
        val weatherPillBounds = composeRule
            .onNodeWithTag("top_weather_radar_pill")
            .getUnclippedBoundsInRoot()
        assertTrue(
            "Weather & Radar pill should meet 48dp accessible tap height (was ${weatherPillBounds.height})",
            weatherPillBounds.height >= 48.dp
        )
        assertTrue(
            "Weather & Radar pill should span full phone width without squishing (was ${weatherPillBounds.width})",
            weatherPillBounds.width >= 300.dp
        )
        composeRule.onNodeWithText("Rainbow Pools").assertIsDisplayed()
        composeRule.onNodeWithText("Customers").assertIsDisplayed()

        val titleWidth = composeRule
            .onNodeWithText("Rainbow Pools")
            .getUnclippedBoundsInRoot()
            .width
        assertTrue(
            "Rainbow Pools title should not be crushed on 360dp phones (was $titleWidth)",
            titleWidth >= 100.dp
        )
    }

    @Test
    fun `MainTopAppBar explicitly indicates Offline-First mode and last successful sync time`() {
        val sampleSyncMillis = System.currentTimeMillis() - 60_000L
        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                Box(modifier = Modifier.width(360.dp)) {
                    MainTopAppBar(
                        destination = NavigationDestination.CUSTOMERS,
                        showBackButton = false,
                        onBackClick = {},
                        currentTechFirstName = "Robert",
                        hasAdminAccess = true,
                        syncInfo = SyncInfo(
                            isOnline = false,
                            isSyncing = false,
                            pendingCount = 3,
                            lastSyncTimestamp = sampleSyncMillis
                        ),
                        isGoogleConnected = true,
                        onTechBadgeClick = {},
                        onAccountClick = {},
                        onSyncClick = {},
                        onSettingsClick = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("top_offline_mode_indicator").assertIsDisplayed()
        composeRule.onNodeWithText("Offline-First • 3 queued").assertIsDisplayed()
        composeRule.onNodeWithTag("top_last_sync_indicator").assertIsDisplayed()
        composeRule.onNodeWithText("Last Sync:", substring = true).assertIsDisplayed()
    }

    @Test
    fun `MainTopAppBar for Field Tech on 360dp phone uses compact two-row header`() {
        composeRule.setContent {
            MyApplicationTheme(darkTheme = true) {
                Box(modifier = Modifier.width(360.dp)) {
                    MainTopAppBar(
                        destination = NavigationDestination.ROUTE,
                        showBackButton = false,
                        onBackClick = {},
                        currentTechFirstName = "Alex",
                        hasAdminAccess = false,
                        syncInfo = SyncInfo(isOnline = true, isSyncing = false, pendingCount = 0),
                        isGoogleConnected = true,
                        onTechBadgeClick = {},
                        onAccountClick = {},
                        onSyncClick = {},
                        onSettingsClick = {}
                    )
                }
            }
        }

        val headerBounds = composeRule
            .onNodeWithTag("pool_water_header")
            .getUnclippedBoundsInRoot()
        assertTrue(
            "Field Tech compact header should stay under 125dp tall (was ${headerBounds.height})",
            headerBounds.height <= 125.dp
        )
        composeRule.onNodeWithText("Route").assertIsDisplayed()
        composeRule.onNodeWithTag("top_tech_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("top_theme_mode_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("top_weather_radar_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("top_last_sync_indicator").assertIsDisplayed()
        composeRule.onNodeWithTag("top_greeting_date_pill").assertDoesNotExist()
    }

    @Test
    fun `RouteStopCard on 360dp phone renders clean readable layout with accessible buttons`() {
        val customer = Customer(
            id = "cust_route_clean",
            name = "Robert Offenbacker",
            phone = "813-555-0142",
            email = "robert@example.com",
            address = "5350 Bogdonoff Dr",
            latitude = 28.0353,
            longitude = -82.3892,
            poolGallons = 15000,
            poolType = "Chlorine",
            surfaceType = "Plaster",
            monthlyRate = 185.0,
            serviceDayOfWeek = "Monday",
            stopOrder = 1,
            gateCode = "1234",
            petWarning = "",
            assignedTechnician = "Robert"
        )

        composeRule.setContent {
            MyApplicationTheme(darkTheme = true) {
                Box(modifier = Modifier.width(360.dp).padding(12.dp)) {
                    RouteStopCard(
                        stopNumber = 1,
                        customer = customer,
                        hasAdminAccess = true,
                        onNavigate = {},
                        onStartService = {},
                        onSendReminder = {},
                        onCardClick = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("route_stop_card_cust_route_clean").assertIsDisplayed()
        composeRule.onNodeWithTag("stop_number_check_cust_route_clean").assertIsDisplayed()
        composeRule.onNodeWithTag("toggle_stop_checked_cust_route_clean").assertIsDisplayed()
        composeRule.onNodeWithText("Robert Offenbacker").assertIsDisplayed()
        composeRule.onNodeWithText("5350 Bogdonoff Dr").assertIsDisplayed()
        composeRule.onNodeWithText("15k gal", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Plaster").assertDoesNotExist()
        composeRule.onNodeWithText("Gate: 1234").assertIsDisplayed()
        composeRule.onNodeWithTag("start_service_button_cust_route_clean").assertIsDisplayed()
        composeRule.onNodeWithTag("navigate_button_cust_route_clean").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_button_cust_route_clean").assertIsDisplayed()
        composeRule.onNodeWithTag("call_customer_button_cust_route_clean").assertIsDisplayed()
        composeRule.onNodeWithTag("send_reminder_button_cust_route_clean").assertIsDisplayed()

        val serviceBtnWidth = composeRule
            .onNodeWithTag("start_service_button_cust_route_clean")
            .getUnclippedBoundsInRoot()
            .width
        assertTrue(
            "RouteStopCard Service Pool button should be wide and readable (was $serviceBtnWidth)",
            serviceBtnWidth >= 130.dp
        )
    }

    @Test
    @Config(sdk = [34], qualifiers = "w780dp-h360dp")
    fun `MainTopAppBar in landscape phone orientation renders without nested horizontalScroll crash`() {
        composeRule.setContent {
            MyApplicationTheme(darkTheme = true) {
                Box(modifier = Modifier.width(780.dp)) {
                    MainTopAppBar(
                        destination = NavigationDestination.ROUTE,
                        showBackButton = true,
                        onBackClick = {},
                        currentTechFirstName = "Robert",
                        hasAdminAccess = true,
                        syncInfo = SyncInfo(isOnline = true, isSyncing = false, pendingCount = 0),
                        isGoogleConnected = false,
                        onTechBadgeClick = {},
                        onAccountClick = {},
                        onSyncClick = {},
                        onSettingsClick = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("pool_water_header").assertIsDisplayed()
        composeRule.onNodeWithTag("top_nav_back_button").assertIsDisplayed()
        composeRule.onNodeWithTag("top_tech_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("top_action_settings").assertIsDisplayed()
        composeRule.onNodeWithText("Rainbow Pools").assertIsDisplayed()
    }

    @Test
    fun `AccountsTableRow on 360dp phone renders compact row height with route and rate columns`() {
        val customer = Customer(
            id = "cust_tbl_1",
            name = "Marcus & Elena Vance",
            phone = "813-555-0144",
            email = "vance@example.com",
            address = "111 N Albany Ave, Tampa, FL",
            latitude = 27.94,
            longitude = -82.47,
            poolGallons = 18000,
            poolType = "Saltwater",
            surfaceType = "Pebble",
            monthlyRate = 210.0,
            serviceDayOfWeek = "Wednesday",
            stopOrder = 2,
            gateCode = "#4421",
            petWarning = "Friendly golden retriever",
            assignedTechnician = "Robert Offenbacker"
        )

        composeRule.setContent {
            MyApplicationTheme(darkTheme = true) {
                androidx.compose.foundation.layout.Column(
                    modifier = Modifier.width(360.dp).padding(14.dp)
                ) {
                    com.example.ui.components.AccountsTableHeader(
                        hasAdminAccess = true,
                        sortColumn = com.example.ui.components.AccountsTableSortColumn.NAME,
                        sortAscending = true,
                        onToggleSort = {}
                    )
                    com.example.ui.components.AccountsTableRow(
                        customer = customer,
                        visitCount = 5,
                        index = 0,
                        isLast = true,
                        hasAdminAccess = true,
                        onRowClick = {},
                        onStartService = {},
                        onOpenPortal = {},
                        onEdit = {},
                        onDelete = {},
                        onSendSms = {},
                        onLogWaterChemistry = {},
                        onCreateInvoice = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("accounts_table_header").assertIsDisplayed()
        composeRule.onNodeWithTag("account_table_row_cust_tbl_1").assertIsDisplayed()
        composeRule.onNodeWithTag("account_row_menu_cust_tbl_1").assertIsDisplayed()
        composeRule.onNodeWithText("Marcus & Elena Vance").assertIsDisplayed()
        composeRule.onNodeWithText("Wed").assertIsDisplayed()
        composeRule.onNodeWithText("$210").assertIsDisplayed()

        val rowHeight = composeRule
            .onNodeWithTag("account_table_row_cust_tbl_1")
            .getUnclippedBoundsInRoot()
            .height
        assertTrue(
            "Accounts table row should stay compact (< 96dp, was $rowHeight)",
            rowHeight < 96.dp
        )
    }
}
