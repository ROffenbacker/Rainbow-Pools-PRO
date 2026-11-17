package com.example.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class WeeklyProgressCalculatorTest {

    private fun monday10AmMillis(): Long {
        return Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 9, 10, 0, 0) // Monday Nov 9, 2026
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun dayMillis(daysFromMonday: Int, hour: Int = 11): Long {
        return Calendar.getInstance().apply {
            timeInMillis = monday10AmMillis()
            add(Calendar.DAY_OF_YEAR, daysFromMonday)
            set(Calendar.HOUR_OF_DAY, hour)
        }.timeInMillis
    }

    @Test
    fun `deduplicates report and completed route stop for same customer on same day`() {
        val monTime = dayMillis(0, 10)
        val customers = listOf(
            Customer(
                id = "c1", name = "Pool One", phone = "555-0001", email = "1@test.com",
                address = "1 Main St", latitude = 27.9, longitude = -82.4,
                serviceDayOfWeek = "Monday", stopOrder = 1, assignedTechnician = "Robert Offenbacker"
            ),
            Customer(
                id = "c2", name = "Pool Two", phone = "555-0002", email = "2@test.com",
                address = "2 Main St", latitude = 27.9, longitude = -82.4,
                serviceDayOfWeek = "Monday", stopOrder = 2, assignedTechnician = "Robert Offenbacker"
            )
        )
        val reports = listOf(
            ServiceReport(
                id = "r1", customerId = "c1", customerName = "Pool One",
                address = "1 Main St", serviceTimestamp = monTime,
                technicianName = "Robert (Rainbow Pools)"
            )
        )
        val stops = listOf(
            RouteStop(
                id = "s1", customerId = "c1", dayOfWeek = "Monday",
                stopOrder = 1, isCompleted = true, completedAt = monTime + 60_000L
            ),
            RouteStop(
                id = "s2", customerId = "c2", dayOfWeek = "Monday",
                stopOrder = 2, isCompleted = true, completedAt = monTime + 120_000L
            )
        )

        val summary = WeeklyProgressCalculator.calculateWeeklySummary(
            weekOffset = 0,
            technicianFilterName = "Robert Offenbacker",
            currentTechnicianName = "Robert Offenbacker",
            allCustomers = customers,
            allReports = reports,
            allRouteStops = stops,
            allTechnicians = listOf(Technician(id = "t1", name = "Robert Offenbacker")),
            dailyGoal = 4,
            targetMode = WeeklyTargetMode.DAILY_GOAL,
            includeSaturdayTarget = false,
            referenceTimeMillis = monTime
        )

        val monday = summary.days.first { it.dayName == "Monday" }
        assertEquals(2, monday.servicedCount)
        assertEquals(4, monday.targetCount)
        assertEquals(0.5f, monday.completionRatio, 0.001f)
        assertEquals(2, summary.totalServiced)
        assertEquals(20, summary.totalTarget) // 5 weekdays * 4
    }

    @Test
    fun `scheduled route mode computes per-day targets from active customer assignments`() {
        val wedTime = dayMillis(2, 14)
        val customers = listOf(
            Customer("c1", "A", "1", "a@t.com", "Addr 1", 27.9, -82.4, serviceDayOfWeek = "Monday", assignedTechnician = "Alex Martinez"),
            Customer("c2", "B", "2", "b@t.com", "Addr 2", 27.9, -82.4, serviceDayOfWeek = "Monday", assignedTechnician = "Alex Martinez"),
            Customer("c3", "C", "3", "c@t.com", "Addr 3", 27.9, -82.4, serviceDayOfWeek = "Wednesday", assignedTechnician = "Alex Martinez"),
            Customer("c4", "D", "4", "d@t.com", "Addr 4", 27.9, -82.4, serviceDayOfWeek = "Monday", assignedTechnician = "Robert Offenbacker")
        )
        val reports = listOf(
            ServiceReport(id = "r1", customerId = "c1", customerName = "A", address = "Addr 1", serviceTimestamp = dayMillis(0), technicianName = "Alex Martinez"),
            ServiceReport(id = "r2", customerId = "c2", customerName = "B", address = "Addr 2", serviceTimestamp = dayMillis(0), technicianName = "Alex Martinez"),
            ServiceReport(id = "r3", customerId = "c3", customerName = "C", address = "Addr 3", serviceTimestamp = wedTime, technicianName = "Alex Martinez"),
            ServiceReport(id = "r4", customerId = "c4", customerName = "D", address = "Addr 4", serviceTimestamp = dayMillis(0), technicianName = "Robert Offenbacker")
        )

        val alexSummary = WeeklyProgressCalculator.calculateWeeklySummary(
            weekOffset = 0,
            technicianFilterName = "Alex Martinez",
            currentTechnicianName = "Alex Martinez",
            allCustomers = customers,
            allReports = reports,
            allRouteStops = emptyList(),
            allTechnicians = listOf(
                Technician(id = "t1", name = "Robert Offenbacker"),
                Technician(id = "t2", name = "Alex Martinez")
            ),
            dailyGoal = 5,
            targetMode = WeeklyTargetMode.SCHEDULED_STOPS,
            referenceTimeMillis = wedTime
        )

        val monday = alexSummary.days.first { it.dayName == "Monday" }
        val wednesday = alexSummary.days.first { it.dayName == "Wednesday" }
        assertEquals(2, monday.servicedCount)
        assertEquals(2, monday.targetCount)
        assertEquals(1, wednesday.servicedCount)
        assertEquals(1, wednesday.targetCount)
        assertEquals(3, alexSummary.totalServiced)
        assertEquals(3, alexSummary.totalTarget)
        assertNotNull(alexSummary.bestDaySummary)
        assertEquals("Monday", alexSummary.bestDaySummary?.dayName)
    }

    @Test
    fun `previous week offset filters only prior week reports`() {
        val thisWeekRef = dayMillis(0, 12)
        val lastWeekMon = Calendar.getInstance().apply {
            timeInMillis = thisWeekRef
            add(Calendar.DAY_OF_YEAR, -7)
        }.timeInMillis

        val reports = listOf(
            ServiceReport(id = "r_curr", customerId = "c1", customerName = "Current Pool", address = "", serviceTimestamp = thisWeekRef, technicianName = "Robert Offenbacker"),
            ServiceReport(id = "r_prev1", customerId = "c1", customerName = "Prev Pool 1", address = "", serviceTimestamp = lastWeekMon, technicianName = "Robert Offenbacker"),
            ServiceReport(id = "r_prev2", customerId = "c2", customerName = "Prev Pool 2", address = "", serviceTimestamp = lastWeekMon + 86_400_000L, technicianName = "Robert Offenbacker")
        )

        val prevSummary = WeeklyProgressCalculator.calculateWeeklySummary(
            weekOffset = -1,
            technicianFilterName = null,
            currentTechnicianName = "Robert Offenbacker",
            allCustomers = emptyList(),
            allReports = reports,
            allRouteStops = emptyList(),
            allTechnicians = emptyList(),
            dailyGoal = 4,
            includeSaturdayTarget = true,
            referenceTimeMillis = thisWeekRef
        )

        assertEquals(2, prevSummary.totalServiced)
        assertEquals(24, prevSummary.totalTarget) // 6 days (Mon-Sat) * 4
        assertTrue(!prevSummary.isCurrentWeek)
    }
}
