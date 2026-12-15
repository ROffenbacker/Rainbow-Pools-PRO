package com.example.data.model

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class WeeklyTargetMode {
    DAILY_GOAL,
    SCHEDULED_STOPS
}

data class ServicedPoolItem(
    val customerId: String,
    val customerName: String,
    val address: String,
    val timestamp: Long,
    val sourceLabel: String
)

data class RouteStopCompletionStatus(
    val isCheckedOff: Boolean,
    val completedAtMillis: Long? = null,
    val completedByTech: String = "",
    val isSkipped: Boolean = false,
    val skipReason: String = "",
    val skipNote: String = "",
    val skipPhotoUri: String = "",
    val skippedAtMillis: Long? = null
)

data class DailyProgressSummary(
    val dayName: String,
    val shortDay: String,
    val dateStartMillis: Long,
    val isToday: Boolean,
    val isPastOrToday: Boolean,
    val servicedCount: Int,
    val scheduledCount: Int,
    val targetCount: Int,
    val completionRatio: Float,
    val servicedPools: List<ServicedPoolItem>,
    val pendingCustomers: List<Customer>
)

data class TechnicianLeaderboardEntry(
    val technicianId: String,
    val technicianName: String,
    val truckNumber: String,
    val servicedThisWeek: Int,
    val targetThisWeek: Int,
    val isCurrentTech: Boolean
)

data class TechnicianWeeklySummary(
    val weekStartMillis: Long,
    val weekEndMillis: Long,
    val weekLabel: String,
    val isCurrentWeek: Boolean,
    val technicianFilterName: String?,
    val days: List<DailyProgressSummary>,
    val totalServiced: Int,
    val totalTarget: Int,
    val totalScheduled: Int,
    val todayServiced: Int,
    val todayTarget: Int,
    val averagePerActiveDay: Float,
    val bestDaySummary: DailyProgressSummary?,
    val waterTestsThisWeek: Int,
    val teamEntries: List<TechnicianLeaderboardEntry>
)

object WeeklyProgressCalculator {

    private val orderedDays = listOf(
        "Monday",
        "Tuesday",
        "Wednesday",
        "Thursday",
        "Friday",
        "Saturday",
        "Sunday"
    )

    fun calculateWeeklySummary(
        weekOffset: Int,
        technicianFilterName: String?,
        currentTechnicianName: String,
        allCustomers: List<Customer>,
        allReports: List<ServiceReport>,
        allRouteStops: List<RouteStop>,
        allTechnicians: List<Technician>,
        waterReadings: List<WaterChemistryReadingEntity> = emptyList(),
        dailyGoal: Int = 4,
        targetMode: WeeklyTargetMode = WeeklyTargetMode.DAILY_GOAL,
        includeSaturdayTarget: Boolean = false,
        referenceTimeMillis: Long = System.currentTimeMillis()
    ): TechnicianWeeklySummary {
        val mondayStartCal = weekStartCalendar(referenceTimeMillis, weekOffset)
        val weekStartMillis = mondayStartCal.timeInMillis
        val weekEndCal = (mondayStartCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 7) }
        val weekEndMillis = weekEndCal.timeInMillis

        val todayStartCal = startOfDayCalendar(referenceTimeMillis)
        val todayStartMillis = todayStartCal.timeInMillis
        val weekEndInclusiveCal = (weekEndCal.clone() as Calendar).apply { add(Calendar.MILLISECOND, -1) }
        val dateFormat = SimpleDateFormat("MMM d", Locale.US)
        val weekLabel = "${dateFormat.format(Date(weekStartMillis))} – ${dateFormat.format(weekEndInclusiveCal.time)}"

        val customersById = allCustomers.associateBy { it.id }

        val days = orderedDays.mapIndexed { index, dayName ->
            val dayStartCal = (mondayStartCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, index) }
            val dayStartMillis = dayStartCal.timeInMillis
            val dayEndMillis = (dayStartCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }.timeInMillis

            val servicedByCustomer = linkedMapOf<String, ServicedPoolItem>()

            // 1. Reports completed on this calendar day
            allReports.forEach { report ->
                if (report.serviceTimestamp in dayStartMillis until dayEndMillis &&
                    matchesTechnician(report.technicianName, technicianFilterName)
                ) {
                    val key = report.customerId.ifBlank { report.id }
                    servicedByCustomer.putIfAbsent(
                        key,
                        ServicedPoolItem(
                            customerId = report.customerId,
                            customerName = report.customerName.ifBlank {
                                customersById[report.customerId]?.name ?: "Pool Service"
                            },
                            address = report.address.ifBlank {
                                customersById[report.customerId]?.address ?: ""
                            },
                            timestamp = report.serviceTimestamp,
                            sourceLabel = "Service Report"
                        )
                    )
                }
            }

            // 2. Completed RouteStops with completedAt in this calendar day (deduplicated by customerId)
            allRouteStops.forEach { stop ->
                val completedAt = stop.completedAt
                if (stop.isCompleted && completedAt != null && completedAt in dayStartMillis until dayEndMillis) {
                    val cust = customersById[stop.customerId]
                    val techName = cust?.assignedTechnician
                    if (technicianFilterName == null || (techName != null && matchesTechnician(techName, technicianFilterName))) {
                        val key = stop.customerId.ifBlank { stop.id }
                        servicedByCustomer.putIfAbsent(
                            key,
                            ServicedPoolItem(
                                customerId = stop.customerId,
                                customerName = cust?.name ?: "Scheduled Pool",
                                address = cust?.address ?: "",
                                timestamp = completedAt,
                                sourceLabel = "Route Stop Completed"
                            )
                        )
                    }
                }
            }

            val scheduledForDay = allCustomers
                .filter { cust ->
                    cust.isActive &&
                        matchesDay(cust.serviceDayOfWeek, dayName) &&
                        matchesTechnician(cust.assignedTechnician, technicianFilterName)
                }
                .sortedBy { it.stopOrder }

            val servicedPools = servicedByCustomer.values.sortedByDescending { it.timestamp }
            val servicedCount = servicedPools.size
            val scheduledCount = scheduledForDay.size

            val targetCount = computeDayTarget(
                dayIndex = index,
                scheduledCount = scheduledCount,
                servicedCount = servicedCount,
                dailyGoal = dailyGoal,
                targetMode = targetMode,
                includeSaturdayTarget = includeSaturdayTarget
            )

            val pendingCustomers = scheduledForDay.filter { cust ->
                !servicedByCustomer.containsKey(cust.id)
            }

            val ratio = when {
                targetCount > 0 -> servicedCount.toFloat() / targetCount.toFloat()
                servicedCount > 0 -> 1f
                else -> 0f
            }

            DailyProgressSummary(
                dayName = dayName,
                shortDay = dayName.take(3),
                dateStartMillis = dayStartMillis,
                isToday = dayStartMillis == todayStartMillis,
                isPastOrToday = dayStartMillis <= todayStartMillis,
                servicedCount = servicedCount,
                scheduledCount = scheduledCount,
                targetCount = targetCount,
                completionRatio = ratio,
                servicedPools = servicedPools,
                pendingCustomers = pendingCustomers
            )
        }

        val totalServiced = days.sumOf { it.servicedCount }
        val totalTarget = days.sumOf { it.targetCount }
        val totalScheduled = days.sumOf { it.scheduledCount }
        val todayBucket = days.firstOrNull { it.isToday }
        val todayServiced = todayBucket?.servicedCount ?: 0
        val todayTarget = todayBucket?.targetCount ?: dailyGoal

        val activeDayCount = days.count { (it.isPastOrToday && it.targetCount > 0) || it.servicedCount > 0 }.coerceAtLeast(1)
        val averagePerActiveDay = totalServiced.toFloat() / activeDayCount.toFloat()
        val bestDaySummary = days.filter { it.servicedCount > 0 }.maxByOrNull { it.servicedCount }

        val waterTestsThisWeek = waterReadings.count { reading ->
            reading.createdAtMillis in weekStartMillis until weekEndMillis &&
                matchesTechnician(reading.technicianName, technicianFilterName)
        }

        val teamEntries = allTechnicians
            .filter { it.isActive }
            .map { tech ->
                val techServicedIds = mutableSetOf<String>()
                allReports.forEach { rep ->
                    if (rep.serviceTimestamp in weekStartMillis until weekEndMillis &&
                        matchesTechnician(rep.technicianName, tech.name)
                    ) {
                        val dayCal = startOfDayCalendar(rep.serviceTimestamp)
                        techServicedIds.add("${rep.customerId.ifBlank { rep.id }}_${dayCal.timeInMillis}")
                    }
                }
                allRouteStops.forEach { stop ->
                    val completedAt = stop.completedAt
                    if (stop.isCompleted && completedAt != null && completedAt in weekStartMillis until weekEndMillis) {
                        val cust = customersById[stop.customerId]
                        if (cust != null && matchesTechnician(cust.assignedTechnician, tech.name)) {
                            val dayCal = startOfDayCalendar(completedAt)
                            techServicedIds.add("${stop.customerId}_${dayCal.timeInMillis}")
                        }
                    }
                }
                val techWeeklyTarget = if (targetMode == WeeklyTargetMode.SCHEDULED_STOPS) {
                    allCustomers.count { it.isActive && matchesTechnician(it.assignedTechnician, tech.name) }
                } else {
                    val workDays = if (includeSaturdayTarget) 6 else 5
                    dailyGoal * workDays
                }
                TechnicianLeaderboardEntry(
                    technicianId = tech.id,
                    technicianName = tech.name,
                    truckNumber = tech.truckNumber,
                    servicedThisWeek = techServicedIds.size,
                    targetThisWeek = techWeeklyTarget,
                    isCurrentTech = tech.name.equals(currentTechnicianName, ignoreCase = true)
                )
            }
            .sortedByDescending { it.servicedThisWeek }

        return TechnicianWeeklySummary(
            weekStartMillis = weekStartMillis,
            weekEndMillis = weekEndMillis,
            weekLabel = weekLabel,
            isCurrentWeek = weekOffset == 0,
            technicianFilterName = technicianFilterName,
            days = days,
            totalServiced = totalServiced,
            totalTarget = totalTarget,
            totalScheduled = totalScheduled,
            todayServiced = todayServiced,
            todayTarget = todayTarget,
            averagePerActiveDay = averagePerActiveDay,
            bestDaySummary = bestDaySummary,
            waterTestsThisWeek = waterTestsThisWeek,
            teamEntries = teamEntries
        )
    }

    private fun computeDayTarget(
        dayIndex: Int,
        scheduledCount: Int,
        servicedCount: Int,
        dailyGoal: Int,
        targetMode: WeeklyTargetMode,
        includeSaturdayTarget: Boolean
    ): Int {
        val clampedGoal = dailyGoal.coerceIn(1, 30)
        return when (targetMode) {
            WeeklyTargetMode.SCHEDULED_STOPS -> scheduledCount
            WeeklyTargetMode.DAILY_GOAL -> when (dayIndex) {
                in 0..4 -> clampedGoal // Monday - Friday
                5 -> if (includeSaturdayTarget || scheduledCount > 0 || servicedCount > 0) {
                    maxOf(clampedGoal, scheduledCount)
                } else 0 // Saturday
                else -> if (scheduledCount > 0 || servicedCount > 0) {
                    maxOf(clampedGoal, scheduledCount)
                } else 0 // Sunday
            }
        }
    }

    fun matchesDay(candidateDay: String, targetDay: String): Boolean {
        val c = candidateDay.trim()
        val t = targetDay.trim()
        if (c.isEmpty() || t.isEmpty()) return false
        return c.equals(t, ignoreCase = true) ||
            (c.length >= 3 && t.length >= 3 && c.take(3).equals(t.take(3), ignoreCase = true))
    }

    fun matchesTechnician(recordTechName: String?, filterTechName: String?): Boolean {
        if (filterTechName.isNullOrBlank()) return true
        val record = recordTechName?.trim().orEmpty()
        if (record.isEmpty()) return false
        val filter = filterTechName.trim()
        if (record.equals(filter, ignoreCase = true)) return true
        val recordFirst = record.split(" ").firstOrNull().orEmpty()
        val filterFirst = filter.split(" ").firstOrNull().orEmpty()
        return recordFirst.isNotEmpty() && recordFirst.equals(filterFirst, ignoreCase = true)
    }

    fun weekStartCalendar(referenceTimeMillis: Long, weekOffset: Int): Calendar {
        return Calendar.getInstance().apply {
            timeInMillis = referenceTimeMillis
            firstDayOfWeek = Calendar.MONDAY
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            val currentDow = get(Calendar.DAY_OF_WEEK)
            val daysFromMonday = (currentDow - Calendar.MONDAY + 7) % 7
            add(Calendar.DAY_OF_YEAR, -daysFromMonday + (weekOffset * 7))
        }
    }

    fun evaluateStopCompletion(
        customer: Customer,
        dayOfWeek: String,
        allRouteStops: List<RouteStop>,
        allReports: List<ServiceReport>,
        referenceTimeMillis: Long = System.currentTimeMillis()
    ): RouteStopCompletionStatus {
        val weekStartMillis = weekStartCalendar(referenceTimeMillis, 0).timeInMillis
        val effectiveDay = dayOfWeek.ifBlank { customer.serviceDayOfWeek }

        val customerStops = allRouteStops.filter { it.customerId == customer.id }
        val matchingStop = customerStops
            .filter { matchesDay(it.dayOfWeek, effectiveDay) }
            .maxByOrNull { it.lastModified }
            ?: customerStops.maxByOrNull { it.lastModified }

        val weekReport = allReports
            .filter { it.customerId == customer.id && it.serviceTimestamp >= weekStartMillis }
            .maxByOrNull { it.serviceTimestamp }

        if (matchingStop != null &&
            matchingStop.isCompleted &&
            (matchingStop.completedAt == null || matchingStop.completedAt >= weekStartMillis)
        ) {
            return RouteStopCompletionStatus(
                isCheckedOff = true,
                completedAtMillis = matchingStop.completedAt ?: weekReport?.serviceTimestamp,
                completedByTech = weekReport?.technicianName?.ifBlank { customer.assignedTechnician }
                    ?: customer.assignedTechnician
            )
        }

        if (weekReport != null) {
            val explicitlyUncheckedAfterReport =
                matchingStop != null && !matchingStop.isCompleted && matchingStop.lastModified > weekReport.serviceTimestamp
            if (!explicitlyUncheckedAfterReport) {
                return RouteStopCompletionStatus(
                    isCheckedOff = true,
                    completedAtMillis = weekReport.serviceTimestamp,
                    completedByTech = weekReport.technicianName.ifBlank { customer.assignedTechnician }
                )
            }
        }

        val parsedSkip = matchingStop?.let { com.example.util.FieldTechWorkflowHelper.parseSkipStopNote(it.notes) }
        if (matchingStop != null &&
            !matchingStop.isCompleted &&
            parsedSkip != null &&
            (parsedSkip.skippedAtMillis <= 0L || parsedSkip.skippedAtMillis >= weekStartMillis)
        ) {
            return RouteStopCompletionStatus(
                isCheckedOff = false,
                completedAtMillis = null,
                completedByTech = parsedSkip.skippedByTech.ifBlank { customer.assignedTechnician },
                isSkipped = true,
                skipReason = parsedSkip.reason,
                skipNote = parsedSkip.note,
                skipPhotoUri = parsedSkip.photoUri,
                skippedAtMillis = parsedSkip.skippedAtMillis.takeIf { it > 0L } ?: matchingStop.lastModified
            )
        }

        return RouteStopCompletionStatus(
            isCheckedOff = false,
            completedAtMillis = null,
            completedByTech = customer.assignedTechnician
        )
    }

    private fun startOfDayCalendar(timeMillis: Long): Calendar {
        return Calendar.getInstance().apply {
            timeInMillis = timeMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }
}
