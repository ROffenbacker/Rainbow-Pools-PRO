package com.example.ui.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.model.ServiceReport
import com.example.data.model.WaterChemistryReadingEntity
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp")
class ChemistryHistoryChartCardTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `aggregator filters past 4 weeks, merges reports and water lab readings, and sorts chronologically`() {
        val now = 1_763_000_000_000L
        val oneDay = 86_400_000L

        val reports = listOf(
            ServiceReport(
                id = "r_old",
                customerId = "cust_1",
                customerName = "Marcus",
                address = "100 Main",
                serviceTimestamp = now - (35 * oneDay),
                pH = 7.8,
                freeChlorine = 1.5,
                totalAlkalinity = 80
            ),
            ServiceReport(
                id = "r_other",
                customerId = "cust_2",
                customerName = "Other",
                address = "200 Oak",
                serviceTimestamp = now - (5 * oneDay),
                pH = 7.2,
                freeChlorine = 2.0,
                totalAlkalinity = 90
            ),
            ServiceReport(
                id = "r_w3",
                customerId = "cust_1",
                customerName = "Marcus",
                address = "100 Main",
                serviceTimestamp = now - (21 * oneDay),
                pH = 7.5,
                freeChlorine = 2.8,
                totalAlkalinity = 95
            )
        )

        val labReadings = listOf(
            WaterChemistryReadingEntity(
                id = "w_1",
                userId = "u1",
                customerId = "cust_1",
                customerName = "Marcus",
                ph = 7.4,
                freeChlorine = 3.2,
                totalAlkalinity = 105,
                createdAtMillis = now - (7 * oneDay)
            )
        )

        val result = ChemicalHistoryAggregator.collectFourWeekReadings(
            customerId = "cust_1",
            serviceReports = reports,
            waterReadings = labReadings,
            nowMillis = now
        )

        assertEquals(2, result.size)
        assertEquals("Service Visit", result[0].sourceLabel)
        assertEquals(7.5, result[0].ph, 0.001)
        assertEquals("Water Lab", result[1].sourceLabel)
        assertEquals(7.4, result[1].ph, 0.001)
    }

    @Test
    fun `chart card renders 4-week trend canvas, metric chips, and inspection callout`() {
        val now = 1_763_000_000_000L
        val oneWeek = 7 * 86_400_000L

        val reports = listOf(
            ServiceReport(
                id = "r1",
                customerId = "c1",
                customerName = "Vance Pool",
                address = "1420 Blue Lagoon Dr",
                serviceTimestamp = now - (3 * oneWeek),
                pH = 7.6,
                freeChlorine = 2.4,
                totalAlkalinity = 90
            ),
            ServiceReport(
                id = "r2",
                customerId = "c1",
                customerName = "Vance Pool",
                address = "1420 Blue Lagoon Dr",
                serviceTimestamp = now - oneWeek,
                pH = 7.4,
                freeChlorine = 3.2,
                totalAlkalinity = 100
            )
        )

        composeRule.setContent {
            MyApplicationTheme {
                ChemistryHistoryChartCard(
                    customerId = "c1",
                    customerName = "Vance Pool",
                    serviceReports = reports,
                    waterReadings = emptyList(),
                    nowMillis = now
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chem_history_4w_card").assertIsDisplayed()
        composeRule.onNodeWithTag("chem_history_4w_canvas").assertIsDisplayed()
        composeRule.onNodeWithTag("chem_history_selected_callout").assertIsDisplayed()

        // Default metric is Cl + pH -> both Chlorine and pH ideal ranges appear immediately
        composeRule.onNodeWithTag("chem_chart_metric_cl_ph").assertIsDisplayed()
        composeRule.onNodeWithText("Chlorine (2.0–4.0 ppm)").assertIsDisplayed()
        composeRule.onNodeWithText("pH (7.2–7.6)").assertIsDisplayed()

        // Switch metric to pH -> ideal pH range label appears
        composeRule.onNodeWithTag("chem_chart_metric_ph").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Ideal: 7.2–7.6").assertIsDisplayed()

        // Switch to Chlorine
        composeRule.onNodeWithTag("chem_chart_metric_chlorine").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Ideal: 2.0–4.0 ppm").assertIsDisplayed()
    }
}
