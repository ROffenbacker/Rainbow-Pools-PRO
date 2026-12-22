package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.util.ChemicalCostKeys
import com.example.util.ChemicalPurchaseCostEntry
import com.example.util.ExecutiveBiDashboardReport
import com.example.util.ExecutiveFinancialConfig
import com.example.util.ExecutiveMetric
import com.example.util.FinancialBasisType
import com.example.util.FinancialDataProvenance
import com.example.util.RouteTransportAllocationMethod
import com.example.util.ServiceFrequency
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExecutiveBiDashboardTab(
    report: ExecutiveBiDashboardReport,
    config: ExecutiveFinancialConfig,
    onUpdateConfig: (ExecutiveFinancialConfig) -> Unit,
    onApplyRecommendedPrice: (customerId: String, newMonthlyRate: Double) -> Unit,
    onOpenInvoices: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var showConfigEditor by remember { mutableStateOf(false) }
    val realized = report.realizedAccounting
    val projected = report.projectedRunRate

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("executive_bi_dashboard_tab"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Executive Header, Provenance Legend & Config Trigger
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Executive Financial Intelligence",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "${report.activeCustomerCount} active • ${report.inactiveCustomerCount} inactive • Target ${config.targetContributionMarginPercent.toInt()}% margin",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = { showConfigEditor = !showConfigEditor },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("bi_edit_targets_btn")
                    ) {
                        Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (showConfigEditor) "Hide" else "Targets", fontWeight = FontWeight.Bold)
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ProvenanceChip(FinancialDataProvenance.ACTUAL)
                    ProvenanceChip(FinancialDataProvenance.MIXED)
                    ProvenanceChip(FinancialDataProvenance.ESTIMATED)
                    ProvenanceChip(FinancialDataProvenance.UNAVAILABLE)
                }
            }
        }

        if (showConfigEditor) {
            BiTargetsConfigCard(
                config = config,
                onSave = { updated ->
                    onUpdateConfig(updated)
                    showConfigEditor = false
                }
            )
        }

        // =========================================================================
        // SECTION 1: REALIZED ACCOUNTING RESULTS (Trailing 30-Day Actual Ledger)
        // =========================================================================
        SectionBasisHeader(
            title = "Realized Accounting Results (${realized.periodLabel})",
            subtitle = "Derived strictly from recorded invoices & actual logged visits (${realized.realizedVisitCount} visits in 30d).",
            basisType = FinancialBasisType.REALIZED_ACCOUNTING
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            BiMetricCard(metric = realized.cashCollected, modifier = Modifier.weight(1f))
            BiMetricCard(metric = realized.billedRevenue, modifier = Modifier.weight(1f))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            BiMetricCard(metric = realized.realizedLaborCost, modifier = Modifier.weight(1f))
            BiMetricCard(metric = realized.realizedChemicalCost, modifier = Modifier.weight(1f))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            BiMetricCard(metric = realized.realizedCashGrossSurplus, modifier = Modifier.weight(1f))
            BiMetricCard(metric = report.customerRetentionRate, modifier = Modifier.weight(1f))
        }

        // Accounts Receivable & Invoice Aging Card (Realized Ledger)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Outstanding Invoices & Aging",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                    ProvenanceChip(realized.outstandingReceivables.provenance)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Total Unpaid", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = realized.outstandingReceivables.formattedValue,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Past Due (${realized.invoiceAging.totalOverdueCount})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                        Text(
                            text = realized.overdueReceivables.formattedValue,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = if ((realized.overdueReceivables.value ?: 0.0) > 0.0) MaterialTheme.colorScheme.error else Color(0xFF15803D)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AgingPill("Current", realized.invoiceAging.currentAmount, realized.invoiceAging.currentCount, Modifier.weight(1f))
                    AgingPill("1–30d", realized.invoiceAging.days1To30Amount, realized.invoiceAging.days1To30Count, Modifier.weight(1f))
                    AgingPill("31–60d", realized.invoiceAging.days31To60Amount, realized.invoiceAging.days31To60Count, Modifier.weight(1f))
                    AgingPill("60+d", realized.invoiceAging.days60PlusAmount, realized.invoiceAging.days60PlusCount, Modifier.weight(1f))
                }
                if (onOpenInvoices != null) {
                    OutlinedButton(
                        onClick = onOpenInvoices,
                        shape = RoundedCornerShape(ElevateTokens.TileRadius),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("bi_open_invoices_btn")
                    ) {
                        Text("Open Invoices Ledger →", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

        // =========================================================================
        // SECTION 2: PROJECTED MONTHLY RUN-RATE PROFITABILITY (Unit Economics)
        // =========================================================================
        SectionBasisHeader(
            title = "Projected Monthly Run-Rate Profitability",
            subtitle = "Forward unit economics across active contracts (${projected.frequencyDistributionSummary}).",
            basisType = FinancialBasisType.PROJECTED_RUN_RATE
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            BiMetricCard(metric = projected.projectedMrr, modifier = Modifier.weight(1f))
            BiMetricCard(metric = projected.projectedDirectExpenses, modifier = Modifier.weight(1f))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            BiMetricCard(metric = projected.projectedContributionMarginPercent, modifier = Modifier.weight(1f))
            BiMetricCard(metric = projected.projectedNetOperatingProfit, modifier = Modifier.weight(1f))
        }

        // Projected Monthly Direct Cost Breakdown + Burden & Provenance Transparency
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Projected Monthly Cost Breakdown",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                    ProvenanceChip(projected.projectedDirectExpenses.provenance)
                }
                CostLineRow("Base On-Site Labor (${report.accountsWithLearnedDuration} learned)", projected.projectedBaseLaborMonthly)
                if (projected.projectedLaborBurdenMonthly > 0.0) {
                    CostLineRow(
                        "Labor Burden (+${String.format(Locale.US, "%.1f", config.laborBurdenConfig.totalBurdenPercent)}% taxes/WC/benefits)",
                        projected.projectedLaborBurdenMonthly
                    )
                }
                if (projected.projectedDriveTimeLaborMonthly > 0.0) {
                    CostLineRow("Paid Route Drive-Time Labor", projected.projectedDriveTimeLaborMonthly)
                }
                val chemMeta = buildString {
                    append("${report.accountsWithActualChemHistory} actual")
                    if (report.accountsWithVerifiedZeroChemVisits > 0) append(", ${report.accountsWithVerifiedZeroChemVisits} w/ $0 visits")
                    if (report.accountsUsingHistoricalChemCosts > 0) append(", hist. cost")
                }
                CostLineRow("Chemicals ($chemMeta)", projected.projectedChemicalMonthly)
                CostLineRow(
                    "Fleet (${config.transportAllocationMethod.shortLabel} • ${report.accountsWithVerifiedMileage} GPS)",
                    projected.projectedTransportMonthly
                )
                if (report.accountsWithMissingChemRecords > 0) {
                    Text(
                        text = "Note: ${report.accountsWithMissingChemRecords} account(s) have incomplete visits with missing chemical logs (excluded from averages, never treated as $0).",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = Color(0xFFD97706)
                    )
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Projected Monthly Contribution",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = projected.projectedMonthlyContribution.formattedValue,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = if ((projected.projectedMonthlyContribution.value ?: 0.0) >= 0) Color(0xFF15803D) else MaterialTheme.colorScheme.error
                    )
                }
                if (projected.projectedFixedOverhead.provenance == FinancialDataProvenance.UNAVAILABLE) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = "Unavailable overhead notice",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Fixed overhead is not configured — Projected Net Operating Profit is marked Unavailable rather than estimated. Tap Targets above to configure.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    CostLineRow("Configured Fixed Overhead", projected.projectedFixedOverhead.value ?: 0.0)
                }
            }
        }

        // Pricing Recommendations & Underperforming Accounts
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Pricing Recommendations (${report.underpricedAccounts.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = String.format(
                                Locale.US,
                                "Projected upside: $%,.2f/mo ($%,.0f/yr)",
                                report.potentialMonthlyPricingUpside,
                                report.potentialAnnualPricingUpside
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF15803D),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.TrendingUp,
                        contentDescription = "Pricing upside",
                        tint = Color(0xFF15803D)
                    )
                }

                val actionAccounts = report.underpricedAccounts.take(8)
                if (actionAccounts.isEmpty()) {
                    Text(
                        text = "All active accounts meet or exceed your ${config.targetContributionMarginPercent.toInt()}% projected contribution margin target.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    actionAccounts.forEach { row ->
                        val prof = row.report
                        val rowProvenance = prof.provenance?.overallProvenance ?: FinancialDataProvenance.ESTIMATED
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${row.customer.name} (${prof.inputs.serviceFrequency.shortLabel})",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    ProvenanceChip(rowProvenance)
                                }
                                Text(
                                    text = String.format(
                                        Locale.US,
                                        "Current: $%.0f/mo (%.1f%% margin) • Direct Costs: $%.0f/mo • Target: $%.2f/mo (+$%.0f)",
                                        prof.inputs.monthlyServicePrice,
                                        prof.contributionMarginPercent,
                                        prof.totalMonthlyDirectCost,
                                        prof.recommendedPriceForTargetMargin,
                                        prof.recommendedMonthlyIncrease
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(
                                        onClick = {
                                            val rounded = kotlin.math.ceil(prof.recommendedPriceForTargetMargin)
                                            onApplyRecommendedPrice(row.customer.id, rounded)
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("bi_apply_price_${row.customer.id}")
                                    ) {
                                        Icon(Icons.Default.AttachMoney, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Text(
                                            text = "Apply $${kotlin.math.ceil(prof.recommendedPriceForTargetMargin).toInt()}/mo",
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionBasisHeader(
    title: String,
    subtitle: String,
    basisType: FinancialBasisType
) {
    val badgeColor = if (basisType == FinancialBasisType.REALIZED_ACCOUNTING) {
        Color(0xFF0F766E)
    } else {
        Color(0xFF4338CA)
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f)
            )
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = badgeColor.copy(alpha = 0.14f)
            ) {
                Text(
                    text = basisType.badgeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = badgeColor,
                    fontSize = 10.sp,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BiTargetsConfigCard(
    config: ExecutiveFinancialConfig,
    onSave: (ExecutiveFinancialConfig) -> Unit
) {
    var targetMargin by remember(config) { mutableStateOf(config.targetContributionMarginPercent.toInt().toString()) }
    var hourlyLabor by remember(config) { mutableStateOf(config.hourlyLaborCost.toString()) }
    var payrollTax by remember(config) { mutableStateOf(config.payrollTaxPercent.toString()) }
    var workersComp by remember(config) { mutableStateOf(config.workersCompPercent.toString()) }
    var benefitsPto by remember(config) { mutableStateOf(config.benefitsAndPtoPercent.toString()) }
    var includeDriveLabor by remember(config) { mutableStateOf(config.includeDriveTimeInLabor) }
    var costPerMile by remember(config) { mutableStateOf(config.fleetCostPerMile.toString()) }
    var fixedOverhead by remember(config) { mutableStateOf(config.monthlyFixedOverheadUsd?.toString() ?: "") }
    var defaultFreq by remember(config) { mutableStateOf(config.defaultServiceFrequency) }
    var allocMethod by remember(config) { mutableStateOf(config.transportAllocationMethod) }
    var histCosts by remember(config) { mutableStateOf(config.historicalChemicalCosts) }
    var selectedChemKey by remember { mutableStateOf(ChemicalCostKeys.LIQUID_CHLORINE) }
    var newChemCostText by remember { mutableStateOf("") }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Profitability Targets, Burdened Labor & Cost Ledger",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = targetMargin,
                    onValueChange = { targetMargin = it },
                    label = { Text("Target Margin %") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("bi_target_margin_input")
                )
                OutlinedTextField(
                    value = hourlyLabor,
                    onValueChange = { hourlyLabor = it },
                    label = { Text("Base Wage $/hr") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("bi_labor_rate_input")
                )
            }

            // Fully Burdened Labor Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Labor Burden (% of Base Wage)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                TextButton(
                    onClick = {
                        payrollTax = "9.5"
                        workersComp = "6.5"
                        benefitsPto = "8.0"
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("24% Typical", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = payrollTax,
                    onValueChange = { payrollTax = it },
                    label = { Text("Tax %") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("bi_payroll_tax_input")
                )
                OutlinedTextField(
                    value = workersComp,
                    onValueChange = { workersComp = it },
                    label = { Text("WC %") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("bi_workers_comp_input")
                )
                OutlinedTextField(
                    value = benefitsPto,
                    onValueChange = { benefitsPto = it },
                    label = { Text("Ben/PTO %") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("bi_benefits_pto_input")
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Include allocated route drive time in labor",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = includeDriveLabor,
                    onCheckedChange = { includeDriveLabor = it },
                    modifier = Modifier.testTag("bi_include_drive_labor_switch")
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = costPerMile,
                    onValueChange = { costPerMile = it },
                    label = { Text("Fleet $/mile") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = fixedOverhead,
                    onValueChange = { fixedOverhead = it },
                    label = { Text("Fixed Overhead $/mo") },
                    placeholder = { Text("Optional") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("bi_fixed_overhead_input")
                )
            }

            // Default Service Frequency
            Text("Default Service Frequency", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ServiceFrequency.entries.forEach { freq ->
                    FilterChip(
                        selected = defaultFreq == freq,
                        onClick = { defaultFreq = freq },
                        label = { Text(freq.shortLabel, fontSize = 11.sp) }
                    )
                }
            }

            // Shared Route Allocation Method
            Text("Shared Route Mileage Allocation", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RouteTransportAllocationMethod.entries.forEach { method ->
                    FilterChip(
                        selected = allocMethod == method,
                        onClick = { allocMethod = method },
                        label = { Text(method.shortLabel, fontSize = 11.sp) }
                    )
                }
            }

            // Historical Chemical Purchase Cost Ledger
            HorizontalDivider()
            Text("Historical Chemical Purchase Costs (${histCosts.size})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    ChemicalCostKeys.LIQUID_CHLORINE,
                    ChemicalCostKeys.MURIATIC_ACID,
                    ChemicalCostKeys.TRICHLOR_TABS,
                    ChemicalCostKeys.SHOCK,
                    ChemicalCostKeys.SALT
                ).forEach { key ->
                    FilterChip(
                        selected = selectedChemKey == key,
                        onClick = { selectedChemKey = key },
                        label = { Text(ChemicalCostKeys.displayName(key), fontSize = 10.sp) }
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newChemCostText,
                    onValueChange = { newChemCostText = it },
                    label = { Text("$/${ChemicalCostKeys.defaultUnit(selectedChemKey)}") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = {
                        val parsed = newChemCostText.toDoubleOrNull()
                        if (parsed != null && parsed > 0.0) {
                            histCosts = histCosts + ChemicalPurchaseCostEntry(
                                chemicalKey = selectedChemKey,
                                unitCost = parsed,
                                unitLabel = ChemicalCostKeys.defaultUnit(selectedChemKey),
                                effectiveFromMillis = System.currentTimeMillis(),
                                supplierNote = "Admin purchase entry"
                            )
                            newChemCostText = ""
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add purchase cost", modifier = Modifier.size(16.dp))
                    Text("Log Cost")
                }
            }
            if (histCosts.isNotEmpty()) {
                val df = remember { SimpleDateFormat("MMM d, yyyy", Locale.US) }
                histCosts.sortedByDescending { it.effectiveFromMillis }.take(4).forEach { entry ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${ChemicalCostKeys.displayName(entry.chemicalKey)}: $${String.format(Locale.US, "%.2f", entry.unitCost)}/${entry.unitLabel} (eff. ${df.format(Date(entry.effectiveFromMillis))})",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { histCosts = histCosts.filterNot { it.id == entry.id } }
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove purchase cost", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            Button(
                onClick = {
                    onSave(
                        config.copy(
                            targetContributionMarginPercent = targetMargin.toDoubleOrNull()?.coerceIn(10.0, 80.0)
                                ?: config.targetContributionMarginPercent,
                            hourlyLaborCost = hourlyLabor.toDoubleOrNull()?.coerceIn(10.0, 200.0)
                                ?: config.hourlyLaborCost,
                            payrollTaxPercent = payrollTax.toDoubleOrNull()?.coerceIn(0.0, 50.0)
                                ?: config.payrollTaxPercent,
                            workersCompPercent = workersComp.toDoubleOrNull()?.coerceIn(0.0, 50.0)
                                ?: config.workersCompPercent,
                            benefitsAndPtoPercent = benefitsPto.toDoubleOrNull()?.coerceIn(0.0, 60.0)
                                ?: config.benefitsAndPtoPercent,
                            includeDriveTimeInLabor = includeDriveLabor,
                            fleetCostPerMile = costPerMile.toDoubleOrNull()?.coerceIn(0.10, 5.0)
                                ?: config.fleetCostPerMile,
                            monthlyFixedOverheadUsd = fixedOverhead.trim().toDoubleOrNull()?.takeIf { it >= 0.0 },
                            defaultServiceFrequency = defaultFreq,
                            transportAllocationMethod = allocMethod,
                            historicalChemicalCosts = histCosts
                        )
                    )
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("bi_save_config_btn")
            ) {
                Text("Save Financial Targets", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun BiMetricCard(
    metric: ExecutiveMetric,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = metric.title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = metric.formattedValue,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = if (metric.provenance == FinancialDataProvenance.UNAVAILABLE) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
            ProvenanceChip(metric.provenance)
            Text(
                text = metric.explanation,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 10.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ProvenanceChip(provenance: FinancialDataProvenance) {
    val color = when (provenance) {
        FinancialDataProvenance.ACTUAL -> Color(0xFF15803D)
        FinancialDataProvenance.MIXED -> Color(0xFF0369A1)
        FinancialDataProvenance.ESTIMATED -> Color(0xFFD97706)
        FinancialDataProvenance.UNAVAILABLE -> Color(0xFF64748B)
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.14f)
    ) {
        Text(
            text = provenance.badgeLabel,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = color,
            fontSize = 10.sp,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun CostLineRow(label: String, amount: Double) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(String.format(Locale.US, "$%,.2f", amount), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun AgingPill(label: String, amount: Double, count: Int, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
            Text(
                text = "$${amount.toInt()}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.ExtraBold
            )
            Text("$count inv", style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
