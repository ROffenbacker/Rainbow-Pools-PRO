package com.example.ui.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.example.data.model.Customer
import com.example.data.model.ServiceReport
import com.example.data.model.Technician
import com.example.data.model.WeeklyProgressCalculator
import com.example.data.model.WeeklyTargetMode
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp")
class TechnicianDashboardScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `dashboard renders weekly bar chart, KPIs, and updates target when edited`() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 11, 12, 0, 0) // Wednesday Nov 11, 2026
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val mondayTime = now - (2 * 86_400_000L)
        val tech = Technician(id = "t1", name = "Robert Offenbacker", truckNumber = "Truck #1", isLead = true)
        val customers = listOf(
            Customer("c1", "Marcus Vance", "555-1", "m@e.com", "100 Blue Ln", 27.9, -82.4, serviceDayOfWeek = "Monday", stopOrder = 1),
            Customer("c2", "Sarah Jenkins", "555-2", "s@e.com", "200 Oak Rd", 27.9, -82.4, serviceDayOfWeek = "Tuesday", stopOrder = 1)
        )
        val reports = listOf(
            ServiceReport(id = "r1", customerId = "c1", customerName = "Marcus Vance", address = "100 Blue Ln", serviceTimestamp = mondayTime, technicianName = "Robert Offenbacker")
        )
        val summary = WeeklyProgressCalculator.calculateWeeklySummary(
            weekOffset = 0,
            technicianFilterName = tech.name,
            currentTechnicianName = tech.name,
            allCustomers = customers,
            allReports = reports,
            allRouteStops = emptyList(),
            allTechnicians = listOf(tech),
            dailyGoal = 4,
            targetMode = WeeklyTargetMode.DAILY_GOAL,
            referenceTimeMillis = now
        )

        var selectedDay = "Monday"
        var savedGoal = 4

        composeRule.setContent {
            MyApplicationTheme {
                TechnicianDashboardContent(
                    summary = summary,
                    currentTechnician = tech,
                    allTechnicians = listOf(tech),
                    selectedDay = selectedDay,
                    weekOffset = 0,
                    techFilter = null,
                    dailyGoal = 4,
                    targetMode = WeeklyTargetMode.DAILY_GOAL,
                    includeSaturdayTarget = false,
                    onSelectDay = { selectedDay = it },
                    onShiftWeek = {},
                    onResetWeekToCurrent = {},
                    onSelectTechFilter = {},
                    onUpdateTargetSettings = { newGoal, _, _ -> savedGoal = newGoal },
                    onStartService = {},
                    onLogWaterChemistry = {},
                    onOpenCustomerProfile = {},
                    onNavigateBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("tech_dashboard_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_hero_card").assertIsDisplayed()
        composeRule.onNodeWithText("1 of 20 pools").assertIsDisplayed()
        composeRule.onNodeWithTag("kpi_today_progress").assertIsDisplayed()
        composeRule.onNodeWithTag("kpi_daily_avg").assertIsDisplayed()
        composeRule.onNodeWithTag("kpi_peak_day").assertIsDisplayed()

        composeRule.onNodeWithTag("dashboard_lazy_column")
            .performScrollToNode(hasTestTag("weekly_progress_bar_chart_card"))
        composeRule.onNodeWithTag("weekly_progress_bar_chart_card").assertIsDisplayed()
        composeRule.onNodeWithTag("weekly_progress_bar_chart_canvas").assertIsDisplayed()

        // Tapping Tuesday column selects Tuesday
        composeRule.onNodeWithTag("chart_day_Tuesday").performClick()
        assertEquals("Tuesday", selectedDay)

        // Open Edit Target dialog, increment from 4 to 5, and save
        composeRule.onNodeWithTag("dashboard_lazy_column")
            .performScrollToNode(hasTestTag("dashboard_edit_target_button"))
        composeRule.onNodeWithTag("dashboard_edit_target_button").performClick()
        composeRule.onNodeWithTag("edit_target_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("target_increment_btn").performClick()
        composeRule.onNodeWithTag("target_save_btn").performClick()
        assertEquals(5, savedGoal)
    }
}
