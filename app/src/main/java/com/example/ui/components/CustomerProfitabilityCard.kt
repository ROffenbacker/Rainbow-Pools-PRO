package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ChemicalEntity
import com.example.data.model.Customer
import com.example.data.model.ServiceReport
import com.example.data.model.Technician
import com.example.util.CustomerProfitabilityEngine
import com.example.util.CustomerProfitabilityInputs
import com.example.util.ExecutiveFinancialConfig
import com.example.util.ProfitabilityHealthTier
import com.example.util.ServiceFrequency
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Interactive Intelligent Customer Profitability Analyzer embedded directly inside Customer Profiles.
 * Automatically seeds from live service frequency, burdened labor config, verified chemical history
 * (including zero-chemical visits), historical purchase costs, and shared route mileage allocation.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomerProfitabilityCard(
    customer: Customer,
    dayCustomers: List<Customer>,
    serviceReports: List<ServiceReport>,
    chemicalInventory: List<ChemicalEntity>,
    technicians: List<Technician>,
    hasAdminAccess: Boolean,
    financialConfig: ExecutiveFinancialConfig = ExecutiveFinancialConfig(),
    onApplyMonthlyRate: ((Double) -> Unit)? = null,
    onSaveServiceFrequency: ((ServiceFrequency) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val (liveInputs, provenance) = remember(
        customer.id,
        customer.monthlyRate,
        customer.poolGallons,
        customer.poolType,
        customer.propertyType,
        customer.serviceDayOfWeek,
        customer.notes,
        customer.assignedTechnician,
        customer.latitude,
        customer.longitude,
        dayCustomers.size,
        serviceReports.size,
        chemicalInventory.size,
        technicians.size,
        financialConfig
    ) {
        CustomerProfitabilityEngine.deriveLiveAccountInputs(
            customer = customer,
            dayCustomers = dayCustomers,
            historicalReports = serviceReports,
            chemicalInventory = chemicalInventory,
            allTechnicians = technicians,
            hourlyLaborCost = financialConfig.hourlyLaborCost,
            laborBurdenConfig = financialConfig.laborBurdenConfig,
            fleetCostPerMile = financialConfig.fleetCostPerMile,
            customerFrequencyOverrides = financialConfig.customerServiceFrequencies,
            defaultServiceFrequency = financialConfig.defaultServiceFrequency,
            historicalChemicalCosts = financialConfig.historicalChemicalCosts,
            transportAllocationMethod = financialConfig.transportAllocationMethod
        )
    }

    var simPrice by remember(customer.id) { mutableDoubleStateOf(liveInputs.monthlyServicePrice) }
    var simChemCost by remember(customer.id) { mutableDoubleStateOf(liveInputs.monthlyChemicalCost) }
    var simMinutes by remember(customer.id) { mutableIntStateOf(liveInputs.minutesPerWeeklyVisit) }
    var simHourlyLabor by remember(customer.id) { mutableDoubleStateOf(liveInputs.hourlyLaborCost) }
    var simLaborBurdenPct by remember(customer.id) { mutableDoubleStateOf(liveInputs.laborBurdenPercent) }
    var simTransportCost by remember(customer.id) { mutableDoubleStateOf(liveInputs.monthlyTransportationCost) }
    var simFrequency by remember(customer.id) { mutableStateOf(liveInputs.serviceFrequency) }
    var targetMarginPercent by remember(customer.id) {
        mutableDoubleStateOf(financialConfig.targetContributionMarginPercent)
    }
    var simulatorExpanded by remember(customer.id) { mutableStateOf(true) }

    LaunchedEffect(
        liveInputs.monthlyServicePrice,
        liveInputs.monthlyChemicalCost,
        liveInputs.minutesPerWeeklyVisit,
        liveInputs.hourlyLaborCost,
        liveInputs.laborBurdenPercent,
        liveInputs.monthlyTransportationCost,
        liveInputs.serviceFrequency,
        financialConfig.targetContributionMarginPercent
    ) {
        simPrice = liveInputs.monthlyServicePrice
        simChemCost = liveInputs.monthlyChemicalCost
        simMinutes = liveInputs.minutesPerWeeklyVisit
        simHourlyLabor = liveInputs.hourlyLaborCost
        simLaborBurdenPct = liveInputs.laborBurdenPercent
        simTransportCost = liveInputs.monthlyTransportationCost
        simFrequency = liveInputs.serviceFrequency
        targetMarginPercent = financialConfig.targetContributionMarginPercent
    }

    val isSimulated = remember(
        simPrice, simChemCost, simMinutes, simHourlyLabor, simLaborBurdenPct, simTransportCost, simFrequency, liveInputs
    ) {
        abs(simPrice - liveInputs.monthlyServicePrice) >= 0.50 ||
            abs(simChemCost - liveInputs.monthlyChemicalCost) >= 0.50 ||
            simMinutes != liveInputs.minutesPerWeeklyVisit ||
            abs(simHourlyLabor - liveInputs.hourlyLaborCost) >= 0.50 ||
            abs(simLaborBurdenPct - liveInputs.laborBurdenPercent) >= 0.5 ||
            abs(simTransportCost - liveInputs.monthlyTransportationCost) >= 0.50 ||
            simFrequency != liveInputs.serviceFrequency
    }

    val activeInputs = remember(
        simPrice, simChemCost, simMinutes, simHourlyLabor, simLaborBurdenPct, simTransportCost, simFrequency, liveInputs
    ) {
        CustomerProfitabilityInputs(
            monthlyServicePrice = simPrice,
            monthlyChemicalCost = simChemCost,
            minutesPerWeeklyVisit = simMinutes,
            hourlyLaborCost = simHourlyLabor,
            monthlyTransportationCost = simTransportCost,
            serviceFrequency = simFrequency,
            laborBurdenPercent = simLaborBurdenPct,
            allocatedDriveMinutesPerVisit = liveInputs.allocatedDriveMinutesPerVisit,
            includeDriveTimeInLabor = liveInputs.includeDriveTimeInLabor
        )
    }

    val report = remember(activeInputs, targetMarginPercent, provenance) {
        CustomerProfitabilityEngine.calculateProfitability(
            inputs = activeInputs,
            targetMarginPercent = targetMarginPercent,
            provenance = provenance
        )
    }

    val statusColor = when (report.healthTier) {
        ProfitabilityHealthTier.HIGH_MARGIN -> Color(0xFF15803D)
        ProfitabilityHealthTier.HEALTHY -> Color(0xFF0D9488)
        ProfitabilityHealthTier.WATCH -> Color(0xFFD97706)
        ProfitabilityHealthTier.UNDERPRICED -> MaterialTheme.colorScheme.error
    }

    val priceMax = remember(liveInputs.monthlyServicePrice) {
        maxOf(500f, ((liveInputs.monthlyServicePrice * 1.6) / 10.0).roundToInt() * 10f)
    }
    val chemMax = remember(liveInputs.monthlyChemicalCost) {
        maxOf(160f, ((liveInputs.monthlyChemicalCost * 2.0) / 5.0).roundToInt() * 5f)
    }
    val minutesMax = remember(liveInputs.minutesPerWeeklyVisit) {
        maxOf(90, liveInputs.minutesPerWeeklyVisit + 35)
    }
    val transportMax = remember(liveInputs.monthlyTransportationCost) {
        maxOf(80f, ((liveInputs.monthlyTransportationCost * 2.0) / 5.0).roundToInt() * 5f)
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.25.dp, statusColor.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("customer_profitability_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header + Projected Basis & Health Tier Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = statusColor.copy(alpha = 0.14f),
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.TrendingUp,
                            contentDescription = "Customer profitability",
                            tint = statusColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Projected Account Profitability",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isSimulated) {
                            "What-if simulation • tap Reset for live CRM data"
                        } else {
                            "Projected run-rate (${simFrequency.label}) • ${provenance.overallProvenance.badgeLabel}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = statusColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.55f)),
                    modifier = Modifier.testTag("profitability_tier_badge")
                ) {
                    Text(
                        text = report.healthTier.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            // 2x2 Primary KPI Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ProfitabilityKpiTile(
                    label = "Projected monthly contrib.",
                    value = formatSignedCurrency(report.monthlyContribution),
                    accentColor = if (report.monthlyContribution >= 0.0) statusColor else MaterialTheme.colorScheme.error,
                    tag = "profitability_monthly_contribution",
                    modifier = Modifier.weight(1f)
                )
                ProfitabilityKpiTile(
                    label = "Contribution margin",
                    value = "${"%.1f".format(Locale.US, report.contributionMarginPercent)}%",
                    accentColor = statusColor,
                    tag = "profitability_margin_percent",
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ProfitabilityKpiTile(
                    label = "Projected annual contrib.",
                    value = formatSignedCurrency(report.annualContribution),
                    accentColor = MaterialTheme.colorScheme.onSurface,
                    tag = "profitability_annual_contribution",
                    modifier = Modifier.weight(1f)
                )
                ProfitabilityKpiTile(
                    label = "Price for ${targetMarginPercent.roundToInt()}% margin",
                    value = "$${"%.2f".format(Locale.US, report.recommendedPriceForTargetMargin)}",
                    accentColor = MaterialTheme.colorScheme.primary,
                    tag = "profitability_recommended_price",
                    modifier = Modifier.weight(1f)
                )
            }

            // Monthly Cost Breakdown Bar
            CostCompositionStrip(
                monthlyPrice = report.inputs.monthlyServicePrice,
                monthlyLaborCost = report.monthlyLaborCost,
                monthlyChemicalCost = report.inputs.monthlyChemicalCost,
                monthlyTransportCost = report.inputs.monthlyTransportationCost,
                monthlyContribution = report.monthlyContribution
            )

            // Preserved Granular Data Provenance Chips
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ProvenanceChip(provenance.overallProvenance)
                ProvenanceTagChip(text = "Freq: ${provenance.serviceFrequencySourceLabel}")
                ProvenanceTagChip(text = "Time: ${provenance.durationSourceLabel}")
                ProvenanceTagChip(text = "Labor: ${provenance.laborRateSourceLabel}")
                ProvenanceTagChip(text = "Chem: ${provenance.chemicalSourceLabel}")
                ProvenanceTagChip(text = "Drive: ${provenance.transportSourceLabel}")
            }

            // Recommendation Banner + One-Tap Admin Rate Apply
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (report.shouldRecommendPriceIncrease) {
                    statusColor.copy(alpha = 0.10f)
                } else {
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                },
                border = BorderStroke(
                    1.dp,
                    if (report.shouldRecommendPriceIncrease) {
                        statusColor.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profitability_recommendation_banner")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = report.recommendationSummary,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    if (hasAdminAccess && onApplyMonthlyRate != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (report.shouldRecommendPriceIncrease &&
                                abs(report.recommendedPriceForTargetMargin - customer.monthlyRate) >= 1.0
                            ) {
                                Button(
                                    onClick = {
                                        onApplyMonthlyRate(report.recommendedPriceForTargetMargin)
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("apply_recommended_price_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AttachMoney,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Apply $${"%.2f".format(Locale.US, report.recommendedPriceForTargetMargin)}/mo",
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            } else if (isSimulated && abs(simPrice - customer.monthlyRate) >= 1.0) {
                                OutlinedButton(
                                    onClick = { onApplyMonthlyRate(simPrice) },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("apply_simulated_price_btn")
                                ) {
                                    Text(
                                        text = "Save $${"%.2f".format(Locale.US, simPrice)}/mo Rate",
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            // Interactive Simulator Header & Reset
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = { simulatorExpanded = !simulatorExpanded },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("profitability_simulator_toggle")
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Interactive Account Simulator",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = if (simulatorExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (simulatorExpanded) "Collapse simulator" else "Expand simulator",
                        modifier = Modifier.size(18.dp)
                    )
                }

                if (isSimulated) {
                    TextButton(
                        onClick = {
                            simPrice = liveInputs.monthlyServicePrice
                            simChemCost = liveInputs.monthlyChemicalCost
                            simMinutes = liveInputs.minutesPerWeeklyVisit
                            simHourlyLabor = liveInputs.hourlyLaborCost
                            simLaborBurdenPct = liveInputs.laborBurdenPercent
                            simTransportCost = liveInputs.monthlyTransportationCost
                            simFrequency = liveInputs.serviceFrequency
                            targetMarginPercent = financialConfig.targetContributionMarginPercent
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("profitability_reset_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Reset to live account values",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reset", fontWeight = FontWeight.Bold)
                    }
                }
            }

            AnimatedVisibility(visible = simulatorExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Configurable Service Frequency Selector
                    Text(
                        text = "Service Frequency (${simFrequency.visitsPerYear.toInt()} visits/yr)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ServiceFrequency.entries.forEach { freq ->
                            FilterChip(
                                selected = simFrequency == freq,
                                onClick = {
                                    val ratio = freq.visitsPerYear / simFrequency.visitsPerYear
                                    simFrequency = freq
                                    simChemCost = (simChemCost * ratio).coerceAtLeast(0.0)
                                    simTransportCost = (simTransportCost * ratio).coerceAtLeast(0.0)
                                    if (hasAdminAccess) {
                                        onSaveServiceFrequency?.invoke(freq)
                                    }
                                },
                                label = { Text(freq.shortLabel, fontWeight = FontWeight.Bold, fontSize = 11.sp) },
                                modifier = Modifier.testTag("profitability_freq_${freq.code}")
                            )
                        }
                    }

                    // Target Margin Preset Selector
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Target:",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        listOf(35.0, 40.0, 45.0, 50.0).forEach { pct ->
                            FilterChip(
                                selected = abs(targetMarginPercent - pct) < 0.1,
                                onClick = { targetMarginPercent = pct },
                                label = {
                                    Text(
                                        text = "${pct.roundToInt()}%",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                },
                                modifier = Modifier.testTag("profitability_target_margin_${pct.roundToInt()}")
                            )
                        }
                    }

                    ProfitabilitySliderControl(
                        label = "Monthly service price",
                        valueText = "$${"%.0f".format(Locale.US, simPrice)}",
                        value = simPrice.toFloat(),
                        valueRange = 75f..priceMax,
                        onValueChange = { simPrice = (it / 5f).roundToInt() * 5.0 },
                        tag = "slider_monthly_service_price"
                    )

                    ProfitabilitySliderControl(
                        label = "Monthly chemical cost",
                        valueText = "$${"%.0f".format(Locale.US, simChemCost)}",
                        value = simChemCost.toFloat(),
                        valueRange = 0f..chemMax,
                        onValueChange = { simChemCost = it.roundToInt().toDouble() },
                        tag = "slider_monthly_chemical_cost"
                    )

                    ProfitabilitySliderControl(
                        label = "Minutes per visit (${simFrequency.shortLabel})",
                        valueText = "$simMinutes min",
                        value = simMinutes.toFloat(),
                        valueRange = 10f..minutesMax.toFloat(),
                        onValueChange = { simMinutes = it.roundToInt() },
                        tag = "slider_minutes_per_visit"
                    )

                    ProfitabilitySliderControl(
                        label = "Base hourly wage",
                        valueText = "$${"%.0f".format(Locale.US, simHourlyLabor)}/hr",
                        value = simHourlyLabor.toFloat(),
                        valueRange = 15f..60f,
                        onValueChange = { simHourlyLabor = it.roundToInt().toDouble() },
                        tag = "slider_hourly_labor_cost"
                    )

                    ProfitabilitySliderControl(
                        label = "Labor burden (taxes/WC/benefits)",
                        valueText = "+${simLaborBurdenPct.roundToInt()}% ($${"%.2f".format(Locale.US, report.fullyBurdenedHourlyRate)}/hr)",
                        value = simLaborBurdenPct.toFloat(),
                        valueRange = 0f..50f,
                        onValueChange = { simLaborBurdenPct = it.roundToInt().toDouble() },
                        tag = "slider_labor_burden_percent"
                    )

                    ProfitabilitySliderControl(
                        label = "Monthly transportation cost",
                        valueText = "$${"%.0f".format(Locale.US, simTransportCost)}",
                        value = simTransportCost.toFloat(),
                        valueRange = 0f..transportMax,
                        onValueChange = { simTransportCost = it.roundToInt().toDouble() },
                        tag = "slider_monthly_transport_cost"
                    )
                }
            }

            Text(
                text = "Projected monthly run-rate for ${simFrequency.label} (${simFrequency.visitsPerYear.toInt()} visits/yr)${if (simLaborBurdenPct > 0.0) " • Burdened labor @ $${"%.2f".format(Locale.US, report.fullyBurdenedHourlyRate)}/hr" else ""}. Excludes general company overhead and taxes.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 15.sp
            )
        }
    }
}

@Composable
private fun ProfitabilityKpiTile(
    label: String,
    value: String,
    accentColor: Color,
    tag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = modifier.testTag(tag)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                fontWeight = FontWeight.Black,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CostCompositionStrip(
    monthlyPrice: Double,
    monthlyLaborCost: Double,
    monthlyChemicalCost: Double,
    monthlyTransportCost: Double,
    monthlyContribution: Double
) {
    val total = maxOf(monthlyPrice, monthlyLaborCost + monthlyChemicalCost + monthlyTransportCost, 1.0)
    val laborWeight = (monthlyLaborCost / total).toFloat().coerceAtLeast(0.02f)
    val chemWeight = (monthlyChemicalCost / total).toFloat().coerceAtLeast(0.02f)
    val transportWeight = (monthlyTransportCost / total).toFloat().coerceAtLeast(0.02f)
    val marginWeight = (monthlyContribution.coerceAtLeast(0.0) / total).toFloat()

    val laborColor = Color(0xFF2563EB)
    val chemColor = Color(0xFF0891B2)
    val transportColor = Color(0xFFD97706)
    val marginColor = Color(0xFF16A34A)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(laborWeight)
                    .height(8.dp)
                    .background(laborColor)
            )
            Box(
                modifier = Modifier
                    .weight(chemWeight)
                    .height(8.dp)
                    .background(chemColor)
            )
            Box(
                modifier = Modifier
                    .weight(transportWeight)
                    .height(8.dp)
                    .background(transportColor)
            )
            if (marginWeight > 0.01f) {
                Box(
                    modifier = Modifier
                        .weight(marginWeight)
                        .height(8.dp)
                        .background(marginColor)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            LegendItem(label = "Labor $${"%.2f".format(Locale.US, monthlyLaborCost)}", dotColor = laborColor)
            LegendItem(label = "Chem $${"%.0f".format(Locale.US, monthlyChemicalCost)}", dotColor = chemColor)
            LegendItem(label = "Drive $${"%.0f".format(Locale.US, monthlyTransportCost)}", dotColor = transportColor)
        }
    }
}

@Composable
private fun LegendItem(label: String, dotColor: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun ProvenanceTagChip(text: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun ProfitabilitySliderControl(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    tag: String
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.ExtraBold
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(tag)
        )
    }
}

private fun formatSignedCurrency(amount: Double): String {
    return if (amount < 0.0) {
        "-$${"%.2f".format(Locale.US, abs(amount))}"
    } else {
        "$${"%.2f".format(Locale.US, amount)}"
    }
}
