package com.example.util

import com.example.data.model.ChemicalEntity
import com.example.data.model.Customer
import com.example.data.model.PropertyType
import com.example.data.model.ServiceReport
import com.example.data.model.Technician
import com.example.data.model.WeeklyProgressCalculator
import java.util.Calendar
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Single customer stop reassignment inside an AI-assisted dispatch proposal.
 * Preserves customer service day unless explicitly permitted and uses immutable technician IDs.
 */
data class DispatchStopReassignmentItem(
    val customerId: String,
    val customerName: String,
    val serviceDayOfWeek: String,
    val proposedServiceDayOfWeek: String = serviceDayOfWeek,
    val fromTechnicianId: String,
    val fromTechnicianName: String,
    val toTechnicianId: String,
    val toTechnicianName: String,
    val learnedServiceMinutes: Int,
    val beforeFromShiftMinutes: Int,
    val afterFromShiftMinutes: Int,
    val beforeToShiftMinutes: Int,
    val afterToShiftMinutes: Int,
    val mileageDeltaMiles: Double,
    val requiresLeadQualification: Boolean
)

/**
 * Outcome of deterministic constraint validation run by [DispatchAiAssistantEngine.validateDispatchProposal]
 * before any AI dispatch recommendation can be presented for administrator approval.
 */
data class DeterministicProposalValidationResult(
    val isValid: Boolean,
    val tenantVerified: Boolean,
    val technicianIdsVerified: Boolean,
    val serviceDaysPreserved: Boolean,
    val workingHoursCompliant: Boolean,
    val qualificationsVerified: Boolean,
    val validationSummary: String,
    val violationReasons: List<String> = emptyList()
)

/**
 * Deterministically validated dispatch proposal gated behind explicit administrator approval.
 */
data class ValidatedDispatchProposal(
    val proposalId: String,
    val title: String,
    val dayOfWeek: String,
    val rationale: String,
    val reassignments: List<DispatchStopReassignmentItem>,
    val validation: DeterministicProposalValidationResult,
    val requiresAdminApproval: Boolean = true,
    val createdAtMillis: Long = System.currentTimeMillis()
)

/**
 * Capacity evaluation for how many additional pools a technician can absorb on a target weekday.
 */
data class TechnicianAdditionalCapacityReport(
    val technicianId: String,
    val technicianName: String,
    val truckNumber: String,
    val targetDayOfWeek: String,
    val currentStopCount: Int,
    val currentShiftMinutes: Int,
    val workingHoursLimitMinutes: Int,
    val remainingBufferMinutes: Int,
    val additionalPoolCapacityCount: Int,
    val canHandleRequestedPools: Boolean,
    val projectedShiftMinutesWithAdditions: Int,
    val projectedEodFormatted: String
)

/**
 * Monthly route revenue, chemical cost, labor cost, mileage cost, and net profit breakdown.
 */
data class RouteProfitabilityReport(
    val routeKey: String,
    val dayOfWeek: String,
    val technicianId: String,
    val technicianName: String,
    val stopCount: Int,
    val monthlyRevenueDollars: Double,
    val monthlyChemicalCostDollars: Double,
    val monthlyLaborCostDollars: Double,
    val monthlyMileageCostDollars: Double,
    val totalMonthlyOperatingCostDollars: Double,
    val monthlyNetProfitDollars: Double,
    val profitMarginPercent: Double
)

/**
 * Forecast comparing tomorrow's scheduled pool chemical demand against a truck's on-board inventory.
 */
data class TruckChemicalForecastItem(
    val truckNumber: String,
    val technicianName: String,
    val targetDayOfWeek: String,
    val scheduledPoolCount: Int,
    val totalScheduledGallons: Int,
    val chlorineNeededGallons: Double,
    val chlorineOnTruckGallons: Double,
    val acidNeededGallons: Double,
    val acidOnTruckGallons: Double,
    val tabsNeededCount: Int,
    val tabsOnTruckCount: Double,
    val lowOrDeficitItems: List<String>,
    val needsRestockTomorrow: Boolean
)

/**
 * Complete deterministic evaluation for an AI Dispatch Assistant query, including the controlled
 * read-only dispatch snapshot, deterministic answer, and any validated proposal awaiting admin approval.
 */
data class DispatchAssistantEvaluation(
    val isDispatchQuery: Boolean,
    val deterministicBriefing: String,
    val controlledContextPrompt: String,
    val validatedProposal: ValidatedDispatchProposal?,
    val durationSummary: PredictiveDurationPortfolioSummary
)

/**
 * Controlled AI Dispatch Intelligence & Deterministic Validation Engine.
 * Provides read-only, tenant-scoped access to dispatch telemetry, route profitability,
 * truck chemical stock forecasts, and predictive service durations, while enforcing
 * deterministic validation and administrator approval before any route modification.
 */
object DispatchAiAssistantEngine {

    private val WEEKDAYS = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
    private const val WEEKS_PER_MONTH = 4.33
    private const val LABOR_RATE_PER_HOUR = 28.0
    private const val FLEET_COST_PER_MILE = 0.67
    private const val AVG_ADDITIONAL_POOL_TOTAL_MINUTES = 33 // ~25m learned service + 8m inter-stop drive

    fun resolveTomorrowDayOfWeek(currentDayOfWeek: String): String {
        val clean = currentDayOfWeek.trim()
        val idx = WEEKDAYS.indexOfFirst { it.equals(clean, ignoreCase = true) || clean.startsWith(it.take(3), ignoreCase = true) }
        return if (idx in 0 until WEEKDAYS.size - 1) {
            WEEKDAYS[idx + 1]
        } else {
            "Monday"
        }
    }

    fun extractTargetWeekdayFromPrompt(prompt: String, defaultDay: String): String {
        val lower = prompt.lowercase(Locale.US)
        for (day in WEEKDAYS) {
            if (lower.contains(day.lowercase(Locale.US))) return day
        }
        if (lower.contains("tomorrow")) {
            return resolveTomorrowDayOfWeek(defaultDay)
        }
        return defaultDay
    }

    /**
     * Evaluates which active technicians can absorb [requestedAdditionalPools] on [targetDayOfWeek]
     * without exceeding their daily working-hour limit (480 minutes).
     */
    fun evaluateTechnicianCapacityForAdditionalPools(
        targetDayOfWeek: String,
        requestedAdditionalPools: Int = 3,
        customers: List<Customer>,
        technicians: List<Technician>,
        historicalReports: List<ServiceReport>,
        config: RouteScheduleConfig = RouteScheduleConfig()
    ): List<TechnicianAdditionalCapacityReport> {
        val activeTechs = technicians.filter { it.isActive }
        val dayCustomers = customers.filter {
            it.isActive && matchesWeekday(it.serviceDayOfWeek, targetDayOfWeek)
        }
        val existingPlans = RouteOptimizer.buildTechnicianDayRoutePlans(
            dayOfWeek = targetDayOfWeek,
            dayCustomers = dayCustomers,
            allTechnicians = activeTechs,
            historicalReports = historicalReports,
            config = config
        )
        val planByTechId = existingPlans.associateBy { it.technicianId }
        val limitMins = (config.maxWorkingHoursPerDay * 60.0).roundToInt()
        val shiftStartMins = (config.shiftStartHour24 * 60) + config.shiftStartMinute
        val addedWorkloadMins = requestedAdditionalPools.coerceAtLeast(1) * AVG_ADDITIONAL_POOL_TOTAL_MINUTES

        return activeTechs.map { tech ->
            val plan = planByTechId[tech.id]
                ?: existingPlans.firstOrNull { WeeklyProgressCalculator.matchesTechnician(it.technicianName, tech.name) }
            val currentStops = plan?.assignedStops?.size ?: 0
            val currentShiftMins = plan?.optimizationResult?.totalShiftMinutes ?: 0
            val remainingBuffer = (limitMins - currentShiftMins).coerceAtLeast(0)
            val capacityPools = remainingBuffer / AVG_ADDITIONAL_POOL_TOTAL_MINUTES
            val projectedShift = currentShiftMins + addedWorkloadMins
            val canHandle = projectedShift <= limitMins

            TechnicianAdditionalCapacityReport(
                technicianId = tech.id,
                technicianName = tech.name,
                truckNumber = tech.truckNumber.ifBlank { "Truck #1" },
                targetDayOfWeek = targetDayOfWeek,
                currentStopCount = currentStops,
                currentShiftMinutes = currentShiftMins,
                workingHoursLimitMinutes = limitMins,
                remainingBufferMinutes = remainingBuffer,
                additionalPoolCapacityCount = capacityPools,
                canHandleRequestedPools = canHandle,
                projectedShiftMinutesWithAdditions = projectedShift,
                projectedEodFormatted = RouteOptimizer.formatTimeOfDay(shiftStartMins + projectedShift)
            )
        }.sortedWith(
            compareByDescending<TechnicianAdditionalCapacityReport> { it.canHandleRequestedPools }
                .thenByDescending { it.remainingBufferMinutes }
        )
    }

    /**
     * Analyzes monthly revenue, chemical usage cost, labor cost, and mileage cost for every active route
     * (`Weekday + Technician`), allowing the assistant to answer both "Which routes are costing me the most money?"
     * and "Show me the most profitable route this month."
     */
    fun analyzeRouteProfitabilityAndCosts(
        customers: List<Customer>,
        technicians: List<Technician>,
        historicalReports: List<ServiceReport>,
        config: RouteScheduleConfig = RouteScheduleConfig()
    ): List<RouteProfitabilityReport> {
        val activeCustomers = customers.filter { it.isActive }
        val reportsByCustomer = historicalReports.groupBy { it.customerId }
        val results = mutableListOf<RouteProfitabilityReport>()

        for (day in WEEKDAYS) {
            val dayCusts = activeCustomers.filter { matchesWeekday(it.serviceDayOfWeek, day) }
            if (dayCusts.isEmpty()) continue
            val plans = RouteOptimizer.buildTechnicianDayRoutePlans(
                dayOfWeek = day,
                dayCustomers = dayCusts,
                allTechnicians = technicians,
                historicalReports = historicalReports,
                config = config
            )
            for (plan in plans) {
                val opt = plan.optimizationResult
                val monthlyRev = plan.assignedStops.sumOf { it.monthlyRate.coerceAtLeast(0.0) }

                // Estimate per-visit chemical cost from historical reports or gallonage baseline
                val weeklyChemCost = plan.assignedStops.sumOf { stop ->
                    val custReports = reportsByCustomer[stop.id].orEmpty()
                    if (custReports.isNotEmpty()) {
                        custReports.take(8).map { rep ->
                            (rep.liquidChlorineOz / 128.0) * 4.25 +
                                (rep.muriaticAcidOz / 128.0) * 6.50 +
                                (rep.trichlorTabsCount * 1.65) +
                                (rep.shockLbs * 5.20) +
                                (rep.bakingSodaLbs * 1.10) +
                                (rep.saltLbs * 0.35) +
                                (rep.algaecideOz * 0.45)
                        }.average().coerceAtLeast(3.50)
                    } else {
                        val galFactor = (stop.poolGallons.coerceAtLeast(8_000) / 10_000.0)
                        val isComm = stop.propertyType.equals(PropertyType.COMMERCIAL.name, ignoreCase = true)
                        galFactor * (if (isComm) 7.50 else 4.20)
                    }
                }
                val monthlyChemCost = roundDollars(weeklyChemCost * WEEKS_PER_MONTH)
                val shiftHours = opt.totalShiftMinutes / 60.0
                val monthlyLaborCost = roundDollars(shiftHours * LABOR_RATE_PER_HOUR * WEEKS_PER_MONTH)
                val monthlyMileageCost = roundDollars(opt.totalDistanceMiles * FLEET_COST_PER_MILE * WEEKS_PER_MONTH)
                val totalMonthlyCost = roundDollars(monthlyChemCost + monthlyLaborCost + monthlyMileageCost)
                val netProfit = roundDollars(monthlyRev - totalMonthlyCost)
                val marginPct = if (monthlyRev > 0.0) {
                    ((netProfit / monthlyRev) * 1000.0).roundToInt() / 10.0
                } else {
                    0.0
                }

                results.add(
                    RouteProfitabilityReport(
                        routeKey = "$day • ${plan.technicianName}",
                        dayOfWeek = day,
                        technicianId = plan.technicianId,
                        technicianName = plan.technicianName,
                        stopCount = plan.assignedStops.size,
                        monthlyRevenueDollars = roundDollars(monthlyRev),
                        monthlyChemicalCostDollars = monthlyChemCost,
                        monthlyLaborCostDollars = monthlyLaborCost,
                        monthlyMileageCostDollars = monthlyMileageCost,
                        totalMonthlyOperatingCostDollars = totalMonthlyCost,
                        monthlyNetProfitDollars = netProfit,
                        profitMarginPercent = marginPct
                    )
                )
            }
        }
        return results
    }

    /**
     * Forecasts tomorrow's truck chemical requirements by comparing each technician's scheduled stops
     * on [targetDayOfWeek] against their truck's chemical stock in [chemicalInventory].
     */
    fun forecastTruckChemicalNeeds(
        targetDayOfWeek: String,
        customers: List<Customer>,
        technicians: List<Technician>,
        chemicalInventory: List<ChemicalEntity>
    ): List<TruckChemicalForecastItem> {
        val activeTechs = technicians.filter { it.isActive }
        val dayCustomers = customers.filter { it.isActive && matchesWeekday(it.serviceDayOfWeek, targetDayOfWeek) }
        val plans = RouteOptimizer.buildTechnicianDayRoutePlans(
            dayOfWeek = targetDayOfWeek,
            dayCustomers = dayCustomers,
            allTechnicians = activeTechs
        )
        val planByTechId = plans.associateBy { it.technicianId }

        return activeTechs.map { tech ->
            val plan = planByTechId[tech.id]
                ?: plans.firstOrNull { WeeklyProgressCalculator.matchesTechnician(it.technicianName, tech.name) }
            val stops = plan?.assignedStops.orEmpty()
            val totalGal = stops.sumOf { it.poolGallons }
            val truckLabel = tech.truckNumber.ifBlank { "Truck #1" }

            // Match inventory items assigned to this truck (or fallback to shared fleet stock if truck has none)
            val truckChems = chemicalInventory.filter {
                it.location.equals(truckLabel, ignoreCase = true) ||
                    it.location.contains(truckLabel.takeLast(2).trim(), ignoreCase = true)
            }.ifEmpty { chemicalInventory }

            val chlorineOnTruck = truckChems
                .filter { it.name.contains("Chlorine", ignoreCase = true) && !it.name.contains("Tab", ignoreCase = true) }
                .sumOf { it.quantity }
            val acidOnTruck = truckChems
                .filter { it.name.contains("Acid", ignoreCase = true) }
                .sumOf { it.quantity }
            val tabsOnTruck = truckChems
                .filter { it.name.contains("Tab", ignoreCase = true) || it.name.contains("Trichlor", ignoreCase = true) }
                .sumOf { it.quantity }

            // Practical per-stop chemical demand for Florida pools (~0.45 gal chlorine + ~0.12 gal acid + 2 tabs per 15k gal)
            val galUnits = (totalGal / 15_000.0).coerceAtLeast(if (stops.isNotEmpty()) 1.0 else 0.0)
            val chlorineNeeded = ((galUnits * 0.55) * 10.0).roundToInt() / 10.0
            val acidNeeded = ((galUnits * 0.16) * 10.0).roundToInt() / 10.0
            val tabsNeeded = (stops.count { !it.poolType.contains("Salt", ignoreCase = true) } * 2)

            val deficits = mutableListOf<String>()
            if (chlorineOnTruck < chlorineNeeded || truckChems.any { it.name.contains("Chlorine", ignoreCase = true) && it.quantity <= it.reorderThreshold }) {
                val addGal = max(2.0, ((chlorineNeeded - chlorineOnTruck + 4.0) * 10.0).roundToInt() / 10.0)
                deficits.add("Liquid Chlorine (+$addGal gal needed; ${"%.1f".format(Locale.US, chlorineOnTruck)} gal on truck vs ${"%.1f".format(Locale.US, chlorineNeeded)} gal demand)")
            }
            if (acidOnTruck < acidNeeded || truckChems.any { it.name.contains("Acid", ignoreCase = true) && it.quantity <= it.reorderThreshold }) {
                val addGal = max(1.0, ((acidNeeded - acidOnTruck + 2.0) * 10.0).roundToInt() / 10.0)
                deficits.add("Muriatic Acid (+$addGal gal needed; ${"%.1f".format(Locale.US, acidOnTruck)} gal on truck)")
            }
            if (tabsOnTruck < tabsNeeded || truckChems.any { it.name.contains("Tab", ignoreCase = true) && it.quantity <= it.reorderThreshold }) {
                deficits.add("Trichlor 3\" Tabs (${tabsNeeded} tabs needed for $targetDayOfWeek)")
            }
            truckChems.filter {
                !it.name.contains("Chlorine", ignoreCase = true) &&
                    !it.name.contains("Acid", ignoreCase = true) &&
                    !it.name.contains("Tab", ignoreCase = true) &&
                    it.quantity <= it.reorderThreshold
            }.forEach { lowItem ->
                deficits.add("${lowItem.name} (${lowItem.quantity} ${lowItem.unit} <= ${lowItem.reorderThreshold} threshold)")
            }

            TruckChemicalForecastItem(
                truckNumber = truckLabel,
                technicianName = tech.name,
                targetDayOfWeek = targetDayOfWeek,
                scheduledPoolCount = stops.size,
                totalScheduledGallons = totalGal,
                chlorineNeededGallons = chlorineNeeded,
                chlorineOnTruckGallons = chlorineOnTruck,
                acidNeededGallons = acidNeeded,
                acidOnTruckGallons = acidOnTruck,
                tabsNeededCount = tabsNeeded,
                tabsOnTruckCount = tabsOnTruck,
                lowOrDeficitItems = deficits,
                needsRestockTomorrow = deficits.isNotEmpty()
            )
        }
    }

    /**
     * Generates a same-day route rebalancing proposal for [dayOfWeek] that strictly preserves every
     * customer's existing [Customer.serviceDayOfWeek] and runs deterministic validation via [validateDispatchProposal].
     */
    fun generateSameDayRebalanceProposal(
        dayOfWeek: String,
        activeTenantId: String,
        customers: List<Customer>,
        technicians: List<Technician>,
        historicalReports: List<ServiceReport>,
        completedCustomerIds: Set<String> = emptySet(),
        config: RouteScheduleConfig = RouteScheduleConfig()
    ): ValidatedDispatchProposal? {
        val activeTechs = technicians.filter { it.isActive && it.tenantId == activeTenantId }
            .ifEmpty { technicians.filter { it.isActive } }
        if (activeTechs.size < 2) return null

        val dayCustomers = customers.filter {
            it.isActive && matchesWeekday(it.serviceDayOfWeek, dayOfWeek)
        }
        if (dayCustomers.size < 2) return null

        val initialPlans = RouteOptimizer.buildTechnicianDayRoutePlans(
            dayOfWeek = dayOfWeek,
            dayCustomers = dayCustomers,
            allTechnicians = activeTechs,
            completedCustomerIds = completedCustomerIds,
            historicalReports = historicalReports,
            config = config
        ).toMutableList()

        // Include active technicians who currently have 0 stops on this day so overloaded routes can rebalance to them
        val representedTechIds = initialPlans.map { it.technicianId }.toSet()
        activeTechs.filterNot { it.id in representedTechIds }.forEach { availableTech ->
            val hasHome = availableTech.startLat != null && availableTech.startLon != null &&
                RouteOptimizer.isValidCoordinate(availableTech.startLat, availableTech.startLon)
            val sLat = if (hasHome) availableTech.startLat!! else 27.9897
            val sLon = if (hasHome) availableTech.startLon!! else -82.2789
            initialPlans.add(
                TechnicianDayRoutePlan(
                    dayOfWeek = dayOfWeek,
                    technicianId = availableTech.id,
                    technicianName = availableTech.name,
                    truckNumber = availableTech.truckNumber,
                    startLat = sLat,
                    startLon = sLon,
                    startLabel = if (hasHome) "${availableTech.name.split(" ").first()} Home" else "HQ Depot",
                    startAddress = availableTech.homeAddress.ifBlank { "HQ Depot" },
                    isCustomHomeStart = hasHome,
                    assignedStops = emptyList(),
                    completedStopCount = 0,
                    optimizationResult = RouteOptimizer.optimizeRoute(sLat, sLon, emptyList(), config)
                )
            )
        }

        val suggestions = RouteOptimizer.generateWorkloadBalancingSuggestions(
            dayOfWeek = dayOfWeek,
            plans = initialPlans,
            allTechnicians = activeTechs,
            historicalReports = historicalReports,
            completedCustomerIds = completedCustomerIds,
            config = config
        )

        val reassignments = if (suggestions.isNotEmpty()) {
            suggestions.map { s ->
                DispatchStopReassignmentItem(
                    customerId = s.customer.id,
                    customerName = s.customer.name,
                    serviceDayOfWeek = s.customer.serviceDayOfWeek,
                    proposedServiceDayOfWeek = s.customer.serviceDayOfWeek,
                    fromTechnicianId = s.fromTechnicianId,
                    fromTechnicianName = s.fromTechnicianName,
                    toTechnicianId = s.toTechnicianId,
                    toTechnicianName = s.toTechnicianName,
                    learnedServiceMinutes = s.serviceDurationMinutes,
                    beforeFromShiftMinutes = s.fromTechBeforeShiftMinutes,
                    afterFromShiftMinutes = s.fromTechAfterShiftMinutes,
                    beforeToShiftMinutes = s.toTechBeforeShiftMinutes,
                    afterToShiftMinutes = s.toTechAfterShiftMinutes,
                    mileageDeltaMiles = s.mileageDelta,
                    requiresLeadQualification = s.requiresLeadQualification
                )
            }
        } else {
            // Even when gap is < 55m, if user explicitly asked to rebalance a weekday where one tech holds > 1 stop
            // and another tech has fewer stops, propose the best single same-day stop transfer
            val busiest = initialPlans.maxByOrNull { it.optimizationResult.totalShiftMinutes }
            val lightest = initialPlans.minByOrNull { it.optimizationResult.totalShiftMinutes }
            if (busiest == null || lightest == null || busiest.technicianId == lightest.technicianId || busiest.assignedStops.size <= 1) {
                emptyList()
            } else {
                val candidate = busiest.assignedStops.lastOrNull { it.id !in completedCustomerIds }
                if (candidate == null) {
                    emptyList()
                } else {
                    val pred = RouteOptimizer.predictStopServiceDuration(candidate, historicalReports, config, activeTechs)
                    val requiresLead = candidate.propertyType.equals(PropertyType.COMMERCIAL.name, ignoreCase = true) ||
                        candidate.commercialFacilityName.isNotBlank() ||
                        candidate.poolGallons >= 35_000
                    val beforeFrom = busiest.optimizationResult.totalShiftMinutes
                    val beforeTo = lightest.optimizationResult.totalShiftMinutes
                    listOf(
                        DispatchStopReassignmentItem(
                            customerId = candidate.id,
                            customerName = candidate.name,
                            serviceDayOfWeek = candidate.serviceDayOfWeek,
                            proposedServiceDayOfWeek = candidate.serviceDayOfWeek,
                            fromTechnicianId = busiest.technicianId,
                            fromTechnicianName = busiest.technicianName,
                            toTechnicianId = lightest.technicianId,
                            toTechnicianName = lightest.technicianName,
                            learnedServiceMinutes = pred.effectiveMinutes,
                            beforeFromShiftMinutes = beforeFrom,
                            afterFromShiftMinutes = (beforeFrom - pred.effectiveMinutes - 8).coerceAtLeast(0),
                            beforeToShiftMinutes = beforeTo,
                            afterToShiftMinutes = beforeTo + pred.effectiveMinutes + 8,
                            mileageDeltaMiles = 0.0,
                            requiresLeadQualification = requiresLead
                        )
                    )
                }
            }
        }

        if (reassignments.isEmpty()) return null

        val proposalId = "ai_dispatch_${dayOfWeek.lowercase(Locale.US)}_${reassignments.joinToString("_") { it.customerId }}"
        val rawProposal = ValidatedDispatchProposal(
            proposalId = proposalId,
            title = "Same-Day $dayOfWeek Route Rebalance (${reassignments.size} stop${if (reassignments.size == 1) "" else "s"})",
            dayOfWeek = dayOfWeek,
            rationale = "Rebalances $dayOfWeek technician shift workloads using historical learned service durations while preserving 100% of customer service days.",
            reassignments = reassignments,
            validation = DeterministicProposalValidationResult(
                isValid = true,
                tenantVerified = true,
                technicianIdsVerified = true,
                serviceDaysPreserved = true,
                workingHoursCompliant = true,
                qualificationsVerified = true,
                validationSummary = "Pending validation"
            )
        )
        val validation = validateDispatchProposal(
            proposal = rawProposal,
            activeTenantId = activeTenantId,
            allCustomers = customers,
            allTechnicians = technicians,
            preserveCustomerServiceDays = true,
            maxWorkingHoursMinutes = (config.maxWorkingHoursPerDay * 60.0).roundToInt()
        )
        return rawProposal.copy(validation = validation)
    }

    /**
     * Deterministic validation gate that inspects an AI dispatch proposal against hard operational
     * constraints before it can be approved by an administrator.
     */
    fun validateDispatchProposal(
        proposal: ValidatedDispatchProposal,
        activeTenantId: String,
        allCustomers: List<Customer>,
        allTechnicians: List<Technician>,
        preserveCustomerServiceDays: Boolean = true,
        maxWorkingHoursMinutes: Int = 480
    ): DeterministicProposalValidationResult {
        val violations = mutableListOf<String>()
        val customersById = allCustomers.associateBy { it.id }
        val activeTechsById = allTechnicians.filter { it.isActive }.associateBy { it.id }

        var tenantOk = true
        var techIdsOk = true
        var serviceDaysOk = true
        var workingHoursOk = true
        var qualificationsOk = true

        if (proposal.reassignments.isEmpty()) {
            violations.add("Proposal contains no stop reassignments.")
        }

        for (item in proposal.reassignments) {
            val customer = customersById[item.customerId]
            if (customer == null) {
                tenantOk = false
                violations.add("Customer ${item.customerName} (${item.customerId}) not found.")
                continue
            }
            if (customer.tenantId != activeTenantId) {
                tenantOk = false
                violations.add("Cross-tenant modification blocked for ${customer.name}.")
            }
            val targetTech = activeTechsById[item.toTechnicianId]
            if (targetTech == null) {
                techIdsOk = false
                violations.add("Target technician ID '${item.toTechnicianId}' is not an active technician.")
            } else if (targetTech.tenantId != activeTenantId) {
                tenantOk = false
                violations.add("Target technician ${targetTech.name} belongs to another tenant.")
            }
            if (preserveCustomerServiceDays &&
                !matchesWeekday(customer.serviceDayOfWeek, item.proposedServiceDayOfWeek)
            ) {
                serviceDaysOk = false
                violations.add("Service day change blocked for ${customer.name} (${customer.serviceDayOfWeek} -> ${item.proposedServiceDayOfWeek}).")
            }
            if (item.afterToShiftMinutes > maxWorkingHoursMinutes) {
                workingHoursOk = false
                violations.add("${item.toTechnicianName} would exceed ${maxWorkingHoursMinutes / 60}h working limit (${item.afterToShiftMinutes}m).")
            }
            if (item.requiresLeadQualification && targetTech?.isLead != true) {
                qualificationsOk = false
                violations.add("${customer.name} requires a Lead/Commercial-qualified technician.")
            }
        }

        val isValid = violations.isEmpty() &&
            tenantOk && techIdsOk && serviceDaysOk && workingHoursOk && qualificationsOk
        val summary = if (isValid) {
            "Verified by Deterministic Dispatch Engine • Tenant isolated • Immutable Tech IDs • Service Days Preserved • Within ${maxWorkingHoursMinutes / 60}h Shift Limit"
        } else {
            "Validation Failed: ${violations.joinToString("; ")}"
        }

        return DeterministicProposalValidationResult(
            isValid = isValid,
            tenantVerified = tenantOk,
            technicianIdsVerified = techIdsOk,
            serviceDaysPreserved = serviceDaysOk,
            workingHoursCompliant = workingHoursOk,
            qualificationsVerified = qualificationsOk,
            validationSummary = summary,
            violationReasons = violations
        )
    }

    /**
     * Evaluates any natural-language prompt sent to the AI Assistant, producing a controlled read-only
     * dispatch telemetry snapshot, a deterministic operational briefing, and (when rebalancing is requested)
     * a deterministically validated [ValidatedDispatchProposal] requiring administrator approval.
     */
    fun evaluateDispatchPrompt(
        prompt: String,
        activeDayOfWeek: String,
        activeTenantId: String,
        customers: List<Customer>,
        technicians: List<Technician>,
        historicalReports: List<ServiceReport>,
        chemicalInventory: List<ChemicalEntity>,
        config: RouteScheduleConfig = RouteScheduleConfig()
    ): DispatchAssistantEvaluation {
        val lower = prompt.lowercase(Locale.US)
        val tomorrowDay = resolveTomorrowDayOfWeek(activeDayOfWeek)
        val targetDay = extractTargetWeekdayFromPrompt(prompt, activeDayOfWeek)

        val durationSummary = RouteOptimizer.summarizePortfolioServiceDurations(
            customers = customers,
            historicalReports = historicalReports,
            config = config,
            allTechnicians = technicians
        )
        val capacityReports = evaluateTechnicianCapacityForAdditionalPools(
            targetDayOfWeek = if (lower.contains("tomorrow")) tomorrowDay else targetDay,
            requestedAdditionalPools = 3,
            customers = customers,
            technicians = technicians,
            historicalReports = historicalReports,
            config = config
        )
        val profitabilityReports = analyzeRouteProfitabilityAndCosts(
            customers = customers,
            technicians = technicians,
            historicalReports = historicalReports,
            config = config
        )
        val truckForecasts = forecastTruckChemicalNeeds(
            targetDayOfWeek = tomorrowDay,
            customers = customers,
            technicians = technicians,
            chemicalInventory = chemicalInventory
        )
        val portfolioProfitability = CustomerProfitabilityEngine.analyzePortfolioProfitability(
            customers = customers,
            historicalReports = historicalReports,
            chemicalInventory = chemicalInventory,
            allTechnicians = technicians
        )

        val asksAdditionalPools = lower.contains("additional pool") || lower.contains("three additional") ||
            lower.contains("handle") && lower.contains("pool") || lower.contains("capacity")
        val asksCostingMost = (lower.contains("costing") || lower.contains("expensive") || lower.contains("highest cost")) &&
            lower.contains("route")
        val asksMostProfitable = (lower.contains("profitable") || lower.contains("profit") || lower.contains("margin")) &&
            lower.contains("route")
        val asksAccountProfitability = lower.contains("underpriced") || lower.contains("price increase") ||
            lower.contains("raise rate") || lower.contains("contribution margin") ||
            ((lower.contains("customer") || lower.contains("account")) && (lower.contains("profit") || lower.contains("margin")))
        val asksRebalance = lower.contains("rebalance") || (lower.contains("balance") && lower.contains("route"))
        val asksTruckChemicals = (lower.contains("truck") || lower.contains("chemical")) &&
            (lower.contains("tomorrow") || lower.contains("need") || lower.contains("restock"))
        val asksLongerDuration = lower.contains("longer than expected") || lower.contains("taking longer") ||
            lower.contains("predictive") || lower.contains("learned estimate")

        val isDispatchQuery = asksAdditionalPools || asksCostingMost || asksMostProfitable ||
            asksAccountProfitability || asksRebalance || asksTruckChemicals || asksLongerDuration ||
            lower.contains("dispatch") || lower.contains("route")

        var validatedProposal: ValidatedDispatchProposal? = null
        if (asksRebalance) {
            val rebalanceDay = if (lower.contains("friday")) "Friday" else targetDay
            validatedProposal = generateSameDayRebalanceProposal(
                dayOfWeek = rebalanceDay,
                activeTenantId = activeTenantId,
                customers = customers,
                technicians = technicians,
                historicalReports = historicalReports,
                config = config
            )
        }

        val briefing = buildString {
            if (asksAdditionalPools) {
                val capDay = if (lower.contains("tomorrow")) tomorrowDay else targetDay
                appendLine("📊 DETERMINISTIC DISPATCH CAPACITY ($capDay • +3 Additional Pools):")
                capacityReports.forEach { rep ->
                    val badge = if (rep.canHandleRequestedPools) "✅ CAN HANDLE +3 POOLS" else "⚠️ NEAR SHIFT LIMIT"
                    appendLine(
                        "• ${rep.technicianName} (${rep.truckNumber}, ID: ${rep.technicianId}): $badge — " +
                            "Currently ${rep.currentStopCount} stops (${RouteOptimizer.formatDurationHoursMinutes(rep.currentShiftMinutes)} / ${RouteOptimizer.formatDurationHoursMinutes(rep.workingHoursLimitMinutes)} limit, " +
                            "${rep.remainingBufferMinutes}m buffer = up to +${rep.additionalPoolCapacityCount} pools). " +
                            "With +3 pools: ${RouteOptimizer.formatDurationHoursMinutes(rep.projectedShiftMinutesWithAdditions)} (Est. EOD ${rep.projectedEodFormatted})."
                    )
                }
                appendLine()
            }

            if (asksCostingMost) {
                appendLine("💸 HIGHEST-COST ROUTES THIS MONTH (Labor + Mileage + Chemicals):")
                val byHighestCost = profitabilityReports.sortedByDescending { it.totalMonthlyOperatingCostDollars }
                byHighestCost.take(5).forEachIndexed { idx, r ->
                    appendLine(
                        "${idx + 1}. ${r.routeKey} (${r.stopCount} pools): $${"%.2f".format(Locale.US, r.totalMonthlyOperatingCostDollars)}/mo total cost " +
                            "(Labor $${"%.0f".format(Locale.US, r.monthlyLaborCostDollars)} • Chems $${"%.0f".format(Locale.US, r.monthlyChemicalCostDollars)} • " +
                            "Mileage $${"%.0f".format(Locale.US, r.monthlyMileageCostDollars)}) | Revenue $${"%.0f".format(Locale.US, r.monthlyRevenueDollars)}/mo • Net $${"%.0f".format(Locale.US, r.monthlyNetProfitDollars)} (${r.profitMarginPercent}% margin)"
                    )
                }
                appendLine()
            }

            if (asksMostProfitable) {
                appendLine("🏆 MOST PROFITABLE ROUTES THIS MONTH:")
                val byProfit = profitabilityReports.sortedByDescending { it.monthlyNetProfitDollars }
                byProfit.take(5).forEachIndexed { idx, r ->
                    appendLine(
                        "${idx + 1}. ${r.routeKey} (${r.stopCount} pools): +$${"%.2f".format(Locale.US, r.monthlyNetProfitDollars)}/mo net profit (${r.profitMarginPercent}% margin) — " +
                            "Revenue $${"%.0f".format(Locale.US, r.monthlyRevenueDollars)}/mo vs Operating Cost $${"%.0f".format(Locale.US, r.totalMonthlyOperatingCostDollars)}/mo"
                    )
                }
                appendLine()
            }

            if (asksRebalance) {
                val rebalanceDay = if (lower.contains("friday")) "Friday" else targetDay
                appendLine("⚖️ SAME-DAY ROUTE REBALANCING ($rebalanceDay • Service Days Preserved):")
                if (validatedProposal != null) {
                    appendLine("• Proposal: ${validatedProposal.title}")
                    appendLine("• Validation: ${validatedProposal.validation.validationSummary}")
                    validatedProposal.reassignments.forEach { item ->
                        appendLine(
                            "  - Move ${item.customerName} (${item.learnedServiceMinutes}m learned service) on ${item.serviceDayOfWeek}: " +
                                "${item.fromTechnicianName} (${item.beforeFromShiftMinutes}m → ${item.afterFromShiftMinutes}m) → " +
                                "${item.toTechnicianName} (${item.beforeToShiftMinutes}m → ${item.afterToShiftMinutes}m)"
                        )
                    }
                    appendLine("• Status: Ready for Administrator Approval below (routes are never modified without explicit admin confirmation).")
                } else {
                    appendLine("• All $rebalanceDay technician routes are already balanced within optimal shift thresholds.")
                }
                appendLine()
            }

            if (asksTruckChemicals) {
                appendLine("🚚 TOMORROW'S TRUCK CHEMICAL RESTOCK FORECAST ($tomorrowDay):")
                truckForecasts.forEach { tf ->
                    val status = if (tf.needsRestockTomorrow) "⚠️ NEEDS RESTOCK" else "✅ FULLY STOCKED"
                    appendLine("• ${tf.truckNumber} (${tf.technicianName} • ${tf.scheduledPoolCount} stops, ${"%,d".format(Locale.US, tf.totalScheduledGallons)} gal): $status")
                    if (tf.lowOrDeficitItems.isNotEmpty()) {
                        tf.lowOrDeficitItems.forEach { item -> appendLine("  - $item") }
                    }
                }
                appendLine()
            }

            if (asksLongerDuration) {
                appendLine("⏱️ PREDICTIVE SERVICE DURATION (Standard vs. Learned Estimate):")
                durationSummary.archetypeRows.forEach { row ->
                    val deltaSign = if (row.varianceMinutes >= 0) "+${row.varianceMinutes}m" else "${row.varianceMinutes}m"
                    appendLine(
                        "• ${row.archetypeLabel}: Standard ${row.standardEstimateMinutes} min → Learned ${row.learnedEstimateMinutes} min ($deltaSign)"
                    )
                }
                if (durationSummary.longerThanExpectedCustomers.isNotEmpty()) {
                    appendLine("\nCustomers Consistently Taking Longer Than Expected:")
                    durationSummary.longerThanExpectedCustomers.take(8).forEach { (cust, pred) ->
                        appendLine(
                            "• ${cust.name} (${pred.poolTierLabel}, ${cust.serviceDayOfWeek}): Standard ${pred.standardEstimateMinutes} min → " +
                                "Learned ${pred.learnedEstimateMinutes} min (+${pred.learnedEstimateMinutes - pred.standardEstimateMinutes}m • ${pred.factorBreakdownLabel})"
                        )
                    }
                } else {
                    appendLine("\nAll active accounts are currently tracking within their tier's expected duration window.")
                }
                appendLine()
            }

            if (asksAccountProfitability) {
                appendLine("💰 CUSTOMER PROFITABILITY & RECOMMENDED PRICE INCREASES (40% Target Contribution Margin):")
                appendLine(
                    "• Portfolio Avg Margin: ${portfolioProfitability.averageContributionMarginPercent}% " +
                        "(${portfolioProfitability.totalAccountsAnalyzed} active accounts • +$${"%.2f".format(Locale.US, portfolioProfitability.totalPotentialMonthlyUpside)}/mo repricing upside)"
                )
                if (portfolioProfitability.underpricedAccounts.isNotEmpty()) {
                    portfolioProfitability.underpricedAccounts.take(6).forEachIndexed { idx, row ->
                        val r = row.report
                        appendLine(
                            "${idx + 1}. ${row.customer.name} ($${"%.0f".format(Locale.US, r.inputs.monthlyServicePrice)}/mo): " +
                                "${r.contributionMarginPercent}% margin ($${"%.2f".format(Locale.US, r.monthlyContribution)}/mo contrib) → " +
                                "Recommend $${"%.2f".format(Locale.US, r.recommendedPriceForTargetMargin)}/mo (+$${"%.2f".format(Locale.US, r.recommendedMonthlyIncrease)}/mo) • Driver: ${r.primaryCostDriverLabel}"
                        )
                    }
                } else {
                    appendLine("• All active customer accounts currently meet or exceed the 40% target contribution margin.")
                }
                appendLine()
            }
        }.trim()

        val controlledSnapshot = buildString {
            appendLine("CONTROLLED READ-ONLY DISPATCH SNAPSHOT (Tenant: $activeTenantId | Active Day: $activeDayOfWeek | Tomorrow: $tomorrowDay):")
            appendLine("1. Technician Capacity ($tomorrowDay): " + capacityReports.joinToString("; ") {
                "${it.technicianName} (${it.truckNumber}): ${it.currentStopCount} stops, ${it.currentShiftMinutes}m/${it.workingHoursLimitMinutes}m, buffer ${it.remainingBufferMinutes}m (+${it.additionalPoolCapacityCount} pools)"
            })
            appendLine("2. Route Profitability & Cost Rankings: " + profitabilityReports.take(6).joinToString("; ") {
                "${it.routeKey}: Rev $${it.monthlyRevenueDollars.toInt()}, Cost $${it.totalMonthlyOperatingCostDollars.toInt()}, Net $${it.monthlyNetProfitDollars.toInt()} (${it.profitMarginPercent}%)"
            })
            appendLine("3. Truck Chemical Restock Forecast ($tomorrowDay): " + truckForecasts.joinToString("; ") {
                "${it.truckNumber} (${it.technicianName}): ${if (it.needsRestockTomorrow) it.lowOrDeficitItems.joinToString(", ") else "Stock OK"}"
            })
            appendLine("4. Predictive Service Duration Tiers: " + durationSummary.archetypeRows.joinToString("; ") {
                "${it.archetypeLabel}: Std ${it.standardEstimateMinutes}m vs Learned ${it.learnedEstimateMinutes}m"
            })
            if (portfolioProfitability.underpricedAccounts.isNotEmpty()) {
                appendLine("5. Underpriced Customer Accounts (40% Margin Target): " + portfolioProfitability.underpricedAccounts.take(5).joinToString("; ") { row ->
                    "${row.customer.name} ($${row.report.inputs.monthlyServicePrice.toInt()}/mo, ${row.report.contributionMarginPercent}% margin -> Rec $${"%.2f".format(Locale.US, row.report.recommendedPriceForTargetMargin)}/mo)"
                })
            }
            if (validatedProposal != null) {
                appendLine("6. Deterministically Validated Rebalance Proposal (${validatedProposal.dayOfWeek}): ${validatedProposal.title} — ${validatedProposal.validation.validationSummary} (Awaiting Admin Approval)")
            }
        }.trim()

        return DispatchAssistantEvaluation(
            isDispatchQuery = isDispatchQuery,
            deterministicBriefing = briefing,
            controlledContextPrompt = controlledSnapshot,
            validatedProposal = validatedProposal,
            durationSummary = durationSummary
        )
    }

    private fun matchesWeekday(dayA: String, dayB: String): Boolean {
        val a = dayA.trim()
        val b = dayB.trim()
        if (a.isEmpty() || b.isEmpty()) return false
        return a.equals(b, ignoreCase = true) ||
            (a.length >= 3 && b.length >= 3 && a.take(3).equals(b.take(3), ignoreCase = true))
    }

    private fun roundDollars(value: Double): Double {
        if (!value.isFinite()) return 0.0
        return (value * 100.0).roundToInt() / 100.0
    }
}
