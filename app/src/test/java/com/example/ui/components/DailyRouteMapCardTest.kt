package com.example.ui.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.model.Customer
import com.example.service.RouteTrackingState
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp")
class DailyRouteMapCardTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `map defaults to satellite view and toggles to street view`() {
        val stops = listOf(
            Customer(
                id = "c1",
                name = "Marcus Vance",
                phone = "555-0101",
                email = "m@example.com",
                address = "100 Blue Lagoon Ct, Brandon, FL",
                latitude = 27.9378,
                longitude = -82.2859,
                serviceDayOfWeek = "Monday",
                stopOrder = 1
            ),
            Customer(
                id = "c2",
                name = "Sarah Jenkins",
                phone = "555-0102",
                email = "s@example.com",
                address = "205 Oak Ridge Dr, Valrico, FL",
                latitude = 27.9401,
                longitude = -82.2412,
                serviceDayOfWeek = "Monday",
                stopOrder = 2
            )
        )

        composeRule.setContent {
            MyApplicationTheme {
                DailyRouteMapCard(
                    selectedDay = "Monday",
                    stops = stops,
                    trackingState = RouteTrackingState(),
                    onSelectCustomerProfile = {},
                    onStartService = {},
                    allCustomers = stops
                )
            }
        }

        composeRule.onNodeWithTag("daily_route_map_card").assertIsDisplayed()
        composeRule.onNodeWithText("Sat").assertIsDisplayed()
        composeRule.onNodeWithText("SATELLITE ROUTE PLOT").assertIsDisplayed()
        composeRule.onNodeWithText("2 stop markers • Satellite").assertIsDisplayed()
        composeRule.onNodeWithTag("fallback_map_pin_c1").assertIsDisplayed()
        composeRule.onNodeWithTag("fallback_map_pin_c2").assertIsDisplayed()

        composeRule.onNodeWithTag("map_zoom_in_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("map_zoom_out_button").assertIsDisplayed().performClick()

        // Toggle from Satellite -> Hybrid -> Street view
        composeRule.onNodeWithTag("map_type_toggle_button").performClick()
        composeRule.onNodeWithText("Hybrid").assertIsDisplayed()
        composeRule.onNodeWithText("2 stop markers • Hybrid").assertIsDisplayed()

        composeRule.onNodeWithTag("map_type_toggle_button").performClick()
        composeRule.onNodeWithText("Map").assertIsDisplayed()
        composeRule.onNodeWithText("STREET ROUTE PLOT").assertIsDisplayed()
        composeRule.onNodeWithText("2 stop markers • Street").assertIsDisplayed()
    }

    @Test
    fun `empty selected day automatically displays all active stops and allows selecting pins`() {
        val activeCustomers = listOf(
            Customer(
                id = "c1",
                name = "Marcus Vance",
                phone = "555-0101",
                email = "m@example.com",
                address = "100 Blue Lagoon Ct",
                latitude = 27.9378,
                longitude = -82.2859,
                serviceDayOfWeek = "Monday",
                stopOrder = 1,
                isActive = true
            ),
            Customer(
                id = "c2",
                name = "Sarah Jenkins",
                phone = "555-0102",
                email = "s@example.com",
                address = "205 Oak Ridge Dr",
                latitude = 27.9510,
                longitude = -82.2512,
                serviceDayOfWeek = "Tuesday",
                stopOrder = 1,
                isActive = true
            )
        )

        var startedCustomer: Customer? = null

        composeRule.setContent {
            MyApplicationTheme {
                DailyRouteMapCard(
                    selectedDay = "Saturday",
                    stops = emptyList(),
                    trackingState = RouteTrackingState(),
                    onSelectCustomerProfile = {},
                    onStartService = { startedCustomer = it },
                    allCustomers = activeCustomers
                )
            }
        }

        composeRule.onNodeWithText("All Active Routes Map").assertIsDisplayed()
        composeRule.onNodeWithText("No Saturday stops • Showing all 2 active pools").assertIsDisplayed()
        composeRule.onNodeWithText("All (2)").assertIsDisplayed()
        composeRule.onNodeWithTag("fallback_map_pin_c1").assertIsDisplayed()
        composeRule.onNodeWithTag("fallback_map_pin_c2").assertIsDisplayed()

        // Tap second customer pin and start service from drawer
        composeRule.onNodeWithTag("fallback_map_pin_c2").performClick()
        composeRule.onNodeWithText("Sarah Jenkins").assertIsDisplayed()
        composeRule.onNodeWithText("Service").performClick()
        assertEquals("c2", startedCustomer?.id)
    }

    @Test
    fun `unoptimized route shows optimization savings and invokes optimize callback`() {
        // Intentional zig-zag order from depot (27.9897, -82.2789) so RouteOptimizer finds clear savings
        val zigzagStops = listOf(
            Customer(
                id = "c_far_south",
                name = "South Stop",
                phone = "555-0201",
                email = "south@example.com",
                address = "900 Bloomingdale Ave",
                latitude = 27.8950,
                longitude = -82.2900,
                serviceDayOfWeek = "Monday",
                stopOrder = 1
            ),
            Customer(
                id = "c_near_depot",
                name = "Near Depot Stop",
                phone = "555-0202",
                email = "near@example.com",
                address = "102 Bogdonoff Ln",
                latitude = 27.9850,
                longitude = -82.2750,
                serviceDayOfWeek = "Monday",
                stopOrder = 2
            ),
            Customer(
                id = "c_mid",
                name = "Midtown Stop",
                phone = "555-0203",
                email = "mid@example.com",
                address = "450 Lithia Pinecrest",
                latitude = 27.9250,
                longitude = -82.2550,
                serviceDayOfWeek = "Monday",
                stopOrder = 3
            )
        )

        var optimizeClicked = false

        composeRule.setContent {
            MyApplicationTheme {
                DailyRouteMapCard(
                    selectedDay = "Monday",
                    stops = zigzagStops,
                    trackingState = RouteTrackingState(),
                    onSelectCustomerProfile = {},
                    onStartService = {},
                    allCustomers = zigzagStops,
                    onOptimizeRoute = { optimizeClicked = true },
                    schedulingTitle = "Monday Route Schedule Map"
                )
            }
        }

        composeRule.onNodeWithText("Monday Route Schedule Map").assertIsDisplayed()
        composeRule.onNodeWithTag("map_route_summary_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("map_preview_optimized_button").assertIsDisplayed()
        composeRule.onNodeWithText("Opt Path On").assertIsDisplayed()
        composeRule.onNodeWithTag("map_preview_optimized_button").performClick()
        composeRule.onNodeWithText("Opt Path").assertIsDisplayed()

        composeRule.onNodeWithTag("map_optimize_route_button").assertIsDisplayed().performClick()
        assertEquals(true, optimizeClicked)
    }

    @Test
    fun `scheduling controls move selected stop and trigger reschedule callback`() {
        val stops = listOf(
            Customer(
                id = "c1",
                name = "First Customer",
                phone = "555-0301",
                email = "first@example.com",
                address = "100 First St",
                latitude = 27.9800,
                longitude = -82.2700,
                serviceDayOfWeek = "Tuesday",
                stopOrder = 1
            ),
            Customer(
                id = "c2",
                name = "Second Customer",
                phone = "555-0302",
                email = "second@example.com",
                address = "200 Second St",
                latitude = 27.9600,
                longitude = -82.2600,
                serviceDayOfWeek = "Tuesday",
                stopOrder = 2
            )
        )

        var movedUpId: String? = null
        var movedDownId: String? = null
        var reassignedId: String? = null

        composeRule.setContent {
            MyApplicationTheme {
                DailyRouteMapCard(
                    selectedDay = "Tuesday",
                    stops = stops,
                    trackingState = RouteTrackingState(),
                    onSelectCustomerProfile = {},
                    onStartService = {},
                    allCustomers = stops,
                    onMoveStopUp = { movedUpId = it.id },
                    onMoveStopDown = { movedDownId = it.id },
                    onReassignDay = { reassignedId = it.id }
                )
            }
        }

        // Select second stop on the map so both Move Up and Reschedule are enabled
        composeRule.onNodeWithTag("fallback_map_pin_c2").performClick()
        composeRule.onNodeWithTag("map_move_stop_up").performClick()
        assertEquals("c2", movedUpId)

        composeRule.onNodeWithTag("map_reassign_day").performClick()
        assertEquals("c2", reassignedId)

        // Select first stop and move it down
        composeRule.onNodeWithTag("fallback_map_pin_c1").performClick()
        composeRule.onNodeWithTag("map_move_stop_down").performClick()
        assertEquals("c1", movedDownId)
    }
}
