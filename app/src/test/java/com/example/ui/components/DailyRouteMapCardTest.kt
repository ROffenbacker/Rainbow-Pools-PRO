package com.example.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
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
        composeRule.onNodeWithText("Service Pool").performClick()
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

    @Test
    fun `continuous zoom out works across multiple levels and fit button resets zoom`() {
        val stops = listOf(
            Customer(
                id = "z1",
                name = "Apollo Pool",
                phone = "555-0401",
                email = "a@example.com",
                address = "100 Tampa Bay Blvd",
                latitude = 27.9506,
                longitude = -82.4572,
                serviceDayOfWeek = "Monday",
                stopOrder = 1
            ),
            Customer(
                id = "z2",
                name = "Bayshore Villa",
                phone = "555-0402",
                email = "b@example.com",
                address = "200 Bayshore Blvd",
                latitude = 27.9210,
                longitude = -82.4820,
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
                    allCustomers = stops,
                    fillMaxHeight = true
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("map_zoom_level_badge").assertIsDisplayed()

        // Zoom out 7 full levels beyond old -4 clamp
        repeat(7) {
            composeRule.onNodeWithTag("map_zoom_out_button").performClick()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("map_zoom_level_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("map_zoom_out_button").assertIsDisplayed()

        // Fit Route button restores full route bounds cleanly
        composeRule.onNodeWithTag("map_fit_all_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("fallback_map_pin_z1").assertIsDisplayed()
        composeRule.onNodeWithTag("fallback_map_pin_z2").assertIsDisplayed()
    }

    @Test
    fun `oversized fractional and zoomed satellite tiles render at full unclamped size with zero gaps`() {
        // Reproduce Z10.7 on a 340px x 310px viewport where renderedTilePx = 415.9 > viewport size
        val renderedTilePx = 256.0 * Math.pow(2.0, 0.7) // 415.87
        val topLeftX = 1000.0
        val topLeftY = 2000.0
        val tile00 = computeTilePixelBounds(2, 4, renderedTilePx, topLeftX, topLeftY)
        val tile10 = computeTilePixelBounds(3, 4, renderedTilePx, topLeftX, topLeftY)
        val tile01 = computeTilePixelBounds(2, 5, renderedTilePx, topLeftX, topLeftY)

        // Adjacent tiles overlap by 1px with zero gap horizontally and vertically
        assertEquals(tile10.leftPx + 1, tile00.leftPx + tile00.widthPx)
        assertEquals(tile01.topPx + 1, tile00.topPx + tile00.heightPx)
        org.junit.Assert.assertTrue(tile00.widthPx >= 415)
        org.junit.Assert.assertTrue(tile00.heightPx >= 415)

        // Verify exactTileBounds does NOT clamp or center-shift tiles larger than parent Box (340dp x 310dp)
        val boxW = 340
        val boxH = 310
        val oversizedTileA = TilePixelBounds(leftPx = -80, topPx = -290, widthPx = 420, heightPx = 420)
        val oversizedTileB = TilePixelBounds(leftPx = 339, topPx = -290, widthPx = 420, heightPx = 420)
        val oversizedTileC = TilePixelBounds(leftPx = -80, topPx = 129, widthPx = 420, heightPx = 420)

        var rectA: androidx.compose.ui.geometry.Rect? = null
        var rectB: androidx.compose.ui.geometry.Rect? = null
        var rectC: androidx.compose.ui.geometry.Rect? = null

        composeRule.setContent {
            val density = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.foundation.layout.Box(
                modifier = androidx.compose.ui.Modifier
                    .size(
                        width = with(density) { boxW.toDp() },
                        height = with(density) { boxH.toDp() }
                    )
            ) {
                androidx.compose.foundation.layout.Box(
                    modifier = androidx.compose.ui.Modifier
                        .exactTileBounds(oversizedTileA)
                        .onGloballyPositioned { rectA = it.boundsInParent() }
                )
                androidx.compose.foundation.layout.Box(
                    modifier = androidx.compose.ui.Modifier
                        .exactTileBounds(oversizedTileB)
                        .onGloballyPositioned { rectB = it.boundsInParent() }
                )
                androidx.compose.foundation.layout.Box(
                    modifier = androidx.compose.ui.Modifier
                        .exactTileBounds(oversizedTileC)
                        .onGloballyPositioned { rectC = it.boundsInParent() }
                )
            }
        }
        composeRule.waitForIdle()

        // Every tile keeps its exact full 420x420 dimensions & exact origin (no clamping to 340x310, no center-shift)
        assertEquals(-80f, rectA!!.left, 0.5f)
        assertEquals(-290f, rectA!!.top, 0.5f)
        assertEquals(420f, rectA!!.width, 0.5f)
        assertEquals(420f, rectA!!.height, 0.5f)
        // Right edge of A meets/overlaps left edge of B with zero gap
        org.junit.Assert.assertTrue("Horizontal seam must have zero gap", rectA!!.right >= rectB!!.left)
        // Bottom edge of A meets/overlaps top edge of C with zero gap
        org.junit.Assert.assertTrue("Vertical seam must have zero gap", rectA!!.bottom >= rectC!!.top)
    }

    @Test
    fun `all active customers with valid coordinates display markers across days with service day and stop number popups`() {
        val monStop = Customer(
            id = "mon1",
            name = "Marcus Vance",
            phone = "555-1001",
            email = "m@example.com",
            address = "100 Blue Lagoon Ct, Brandon, FL",
            latitude = 27.9378,
            longitude = -82.2859,
            serviceDayOfWeek = "Monday",
            stopOrder = 1,
            poolType = "Chlorine",
            isActive = true
        )
        val tueStop = Customer(
            id = "tue3",
            name = "Elena Brooks",
            phone = "555-1002",
            email = "e@example.com",
            address = "420 Palm Breeze Ln, Valrico, FL",
            latitude = 27.9495,
            longitude = -82.2480,
            serviceDayOfWeek = "Tuesday",
            stopOrder = 3,
            poolType = "Saltwater",
            isActive = true
        )
        val wedStop = Customer(
            id = "wed2",
            name = "David Carter",
            phone = "555-1003",
            email = "d@example.com",
            address = "815 Oak Harbor Way, Seffner, FL",
            latitude = 27.9712,
            longitude = -82.2695,
            serviceDayOfWeek = "Wednesday",
            stopOrder = 2,
            poolType = "Chlorine",
            isActive = true
        )
        val inactiveCustomer = Customer(
            id = "inactive1",
            name = "Paused Account",
            phone = "555-1004",
            email = "p@example.com",
            address = "999 Closed Rd",
            latitude = 27.9550,
            longitude = -82.2600,
            serviceDayOfWeek = "Monday",
            stopOrder = 4,
            isActive = false
        )
        val noCoordsCustomer = Customer(
            id = "nocoord1",
            name = "Ungeocoded Pool",
            phone = "555-1005",
            email = "u@example.com",
            address = "Pending Address",
            latitude = 0.0,
            longitude = 0.0,
            serviceDayOfWeek = "Thursday",
            stopOrder = 1,
            isActive = true
        )

        composeRule.setContent {
            MyApplicationTheme {
                DailyRouteMapCard(
                    selectedDay = "Monday",
                    stops = listOf(monStop),
                    trackingState = RouteTrackingState(),
                    onSelectCustomerProfile = {},
                    onStartService = {},
                    allCustomers = listOf(monStop, tueStop, wedStop, inactiveCustomer, noCoordsCustomer)
                )
            }
        }

        composeRule.waitForIdle()

        // All active customers with valid coordinates appear dynamically regardless of selected day
        composeRule.onNodeWithTag("fallback_map_pin_mon1").assertIsDisplayed()
        composeRule.onNodeWithTag("fallback_map_pin_tue3").assertIsDisplayed()
        composeRule.onNodeWithTag("fallback_map_pin_wed2").assertIsDisplayed()

        // Inactive customers and customers lacking valid coordinates are excluded from markers
        composeRule.onNodeWithTag("fallback_map_pin_inactive1").assertDoesNotExist()
        composeRule.onNodeWithTag("fallback_map_pin_nocoord1").assertDoesNotExist()

        // Tapping another day's active customer marker displays popup with Service Day and Stop Number
        composeRule.onNodeWithTag("fallback_map_pin_tue3").performClick()
        composeRule.onNodeWithTag("map_marker_popup_tue3").assertIsDisplayed()
        composeRule.onNodeWithText("Tuesday • Stop #3").assertIsDisplayed()
        composeRule.onNodeWithText("#3 Elena Brooks").assertIsDisplayed()
        composeRule.onNodeWithText("Service Day: Tuesday • Stop #3 • Saltwater").assertIsDisplayed()

        // Tapping selected day's marker updates popup to Monday Stop #1
        composeRule.onNodeWithTag("fallback_map_pin_mon1").performClick()
        composeRule.onNodeWithTag("map_marker_popup_mon1").assertIsDisplayed()
        composeRule.onNodeWithText("Monday • Stop #1").assertIsDisplayed()
    }

    @Test
    fun `duplicate stopOrder values on same day are numbered sequentially without multiple Stop 1 pins`() {
        val tueA = Customer(
            id = "tue_a",
            name = "Amanda & Chris Taylor",
            phone = "555-2001",
            email = "a@example.com",
            address = "6610 E Whiteway Dr, Temple Terrace, FL",
            latitude = 28.0320,
            longitude = -82.3810,
            serviceDayOfWeek = "Tuesday",
            stopOrder = 1,
            poolType = "Chlorine",
            isActive = true
        )
        val tueB = Customer(
            id = "tue_b",
            name = "Saltwater Customer",
            phone = "555-2002",
            email = "b@example.com",
            address = "1200 Riverview Ln, Riverview, FL",
            latitude = 27.8660,
            longitude = -82.3260,
            serviceDayOfWeek = "Tuesday",
            stopOrder = 1,
            poolType = "Saltwater",
            isActive = true
        )
        val tueC = Customer(
            id = "tue_c",
            name = "Third Tuesday Stop",
            phone = "555-2003",
            email = "c@example.com",
            address = "400 Brandon Blvd, Brandon, FL",
            latitude = 27.9378,
            longitude = -82.2859,
            serviceDayOfWeek = "Tuesday",
            stopOrder = 2,
            poolType = "Chlorine",
            isActive = true
        )

        val numberMap = computeStopNumberMap(
            customers = listOf(tueA, tueB, tueC),
            fallbackDay = "Tuesday",
            selectedDayStops = listOf(tueA, tueB, tueC)
        )
        assertEquals(1, numberMap["tue_a"])
        assertEquals(2, numberMap["tue_b"])
        assertEquals(3, numberMap["tue_c"])

        composeRule.setContent {
            MyApplicationTheme {
                DailyRouteMapCard(
                    selectedDay = "Tuesday",
                    stops = listOf(tueA, tueB, tueC),
                    trackingState = RouteTrackingState(),
                    onSelectCustomerProfile = {},
                    onStartService = {},
                    allCustomers = listOf(tueA, tueB, tueC)
                )
            }
        }

        composeRule.waitForIdle()
        // Tapping the second stop (which had duplicate stopOrder = 1 in DB) must show Stop #2, not Stop #1
        composeRule.onNodeWithTag("fallback_map_pin_tue_b").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("map_marker_popup_tue_b").assertIsDisplayed()
        composeRule.onNodeWithText("Tuesday • Stop #2").assertIsDisplayed()
        // Dismiss previous marker popup so next pin is not covered
        composeRule.onNodeWithTag("map_marker_popup_dismiss").performClick()
        composeRule.waitForIdle()
        // Tapping the third stop must show Stop #3
        composeRule.onNodeWithTag("fallback_map_pin_tue_c").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("map_marker_popup_tue_c").assertIsDisplayed()
        composeRule.onNodeWithText("Tuesday • Stop #3").assertIsDisplayed()
    }
}

