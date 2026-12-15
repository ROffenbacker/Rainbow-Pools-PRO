package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HotTub
import androidx.compose.material.icons.filled.Pool
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BodyOfWater
import com.example.data.model.Customer
import com.example.data.model.PropertyType
import com.example.data.model.ServiceReport
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

enum class CommercialComplianceStatus {
    OPTIMAL,
    WARNING,
    ALERT
}

data class TelemetryComplianceCheck(
    val status: CommercialComplianceStatus,
    val badgeText: String,
    val detailText: String
)

data class ReportComplianceVerdict(
    val status: CommercialComplianceStatus,
    val badgeText: String
)

/**
 * Deterministic commercial aquatic compliance evaluator for Flow Rate (GPM),
 * Filter Pressure (PSI), and multi-body daily inspection records.
 */
object CommercialComplianceEvaluator {

    fun evaluateFlowCompliance(
        flowRateGpm: Double,
        minFlowRateGpm: Double
    ): TelemetryComplianceCheck {
        if (flowRateGpm <= 0.0) {
            return TelemetryComplianceCheck(
                status = CommercialComplianceStatus.WARNING,
                badgeText = "LOG GPM",
                detailText = if (minFlowRateGpm > 0.0) {
                    "Min target ${minFlowRateGpm.roundToInt()} GPM"
                } else {
                    "Enter circulation flow rate"
                }
            )
        }
        if (minFlowRateGpm > 0.0 && flowRateGpm < minFlowRateGpm) {
            return TelemetryComplianceCheck(
                status = CommercialComplianceStatus.ALERT,
                badgeText = "LOW FLOW",
                detailText = "Below ${minFlowRateGpm.roundToInt()} GPM minimum"
            )
        }
        return TelemetryComplianceCheck(
            status = CommercialComplianceStatus.OPTIMAL,
            badgeText = if (minFlowRateGpm > 0.0) {
                "OPTIMAL ≥ ${minFlowRateGpm.roundToInt()} GPM"
            } else {
                "OPTIMAL FLOW"
            },
            detailText = "Circulation turnover within spec"
        )
    }

    fun evaluatePressureCompliance(
        pressurePsi: Int,
        maxFilterPressurePsi: Double
    ): TelemetryComplianceCheck {
        val safeMax = if (maxFilterPressurePsi > 0.0) maxFilterPressurePsi else 25.0
        return when {
            pressurePsi >= safeMax -> TelemetryComplianceCheck(
                status = CommercialComplianceStatus.ALERT,
                badgeText = "HIGH PSI ≥ ${safeMax.roundToInt()}",
                detailText = "Backwash / clean filter cartridges"
            )
            pressurePsi >= (safeMax - 3.0).coerceAtLeast(1.0) -> TelemetryComplianceCheck(
                status = CommercialComplianceStatus.WARNING,
                badgeText = "NEAR LIMIT",
                detailText = "Approaching ${safeMax.roundToInt()} PSI max"
            )
            else -> TelemetryComplianceCheck(
                status = CommercialComplianceStatus.OPTIMAL,
                badgeText = "OPTIMAL",
                detailText = "Max limit ${safeMax.roundToInt()} PSI"
            )
        }
    }

    fun evaluateReportCompliance(
        report: ServiceReport,
        body: BodyOfWater?
    ): ReportComplianceVerdict {
        val minGpm = body?.minFlowRateGpm ?: 0.0
        val maxPsi = body?.maxFilterPressurePsi ?: 25.0
        val flowCheck = if (minGpm > 0.0 && report.flowRateGpm > 0.0) {
            evaluateFlowCompliance(report.flowRateGpm, minGpm)
        } else null
        val psiCheck = evaluatePressureCompliance(report.filterPressurePsi, maxPsi)
        val phOutOfSpec = report.pH < 7.2 || report.pH > 7.8
        val clOutOfSpec = report.freeChlorine < 1.0 || report.freeChlorine > 10.0

        return when {
            flowCheck?.status == CommercialComplianceStatus.ALERT ->
                ReportComplianceVerdict(CommercialComplianceStatus.ALERT, "LOW FLOW")
            psiCheck.status == CommercialComplianceStatus.ALERT ->
                ReportComplianceVerdict(CommercialComplianceStatus.ALERT, "HIGH PSI")
            phOutOfSpec || clOutOfSpec ->
                ReportComplianceVerdict(CommercialComplianceStatus.WARNING, "CHEM CHECK")
            psiCheck.status == CommercialComplianceStatus.WARNING ->
                ReportComplianceVerdict(CommercialComplianceStatus.WARNING, "NEAR PSI MAX")
            else ->
                ReportComplianceVerdict(CommercialComplianceStatus.OPTIMAL, "COMPLIANT")
        }
    }

    fun formatCompactGallons(gallons: Int): String {
        return when {
            gallons >= 1_000 -> {
                val k = gallons / 1000.0
                if (gallons % 1000 == 0) "${gallons / 1000}k gal"
                else String.format(Locale.US, "%.1fk gal", k)
            }
            gallons > 0 -> "$gallons gal"
            else -> "Commercial"
        }
    }
}

fun waterTypeIcon(waterType: String): ImageVector = when (waterType.uppercase(Locale.US)) {
    "SPA" -> Icons.Default.HotTub
    "SPLASH_PAD", "FOUNTAIN" -> Icons.Default.WaterDrop
    "WADING_POOL" -> Icons.Default.Waves
    else -> Icons.Default.Pool
}

fun waterTypeLabel(waterType: String): String = when (waterType.uppercase(Locale.US)) {
    "SPA" -> "Spa"
    "WADING_POOL" -> "Wading Pool"
    "SPLASH_PAD" -> "Splash Pad"
    "FOUNTAIN" -> "Fountain"
    else -> "Pool"
}

@Composable
private fun complianceColors(status: CommercialComplianceStatus): Pair<Color, Color> = when (status) {
    CommercialComplianceStatus.OPTIMAL -> Color(0xFF065F46) to Color(0xFFD1FAE5)
    CommercialComplianceStatus.WARNING -> Color(0xFF92400E) to Color(0xFFFEF3C7)
    CommercialComplianceStatus.ALERT -> Color(0xFF991B1B) to Color(0xFFFEE2E2)
}

/**
 * Commercial Facility Header + Horizontal Body-of-Water Switcher Pills for field service logging.
 */
@Composable
fun CommercialBodySwitcherStrip(
    customer: Customer,
    bodiesOfWater: List<BodyOfWater>,
    selectedBodyId: String,
    onSelectBody: (BodyOfWater) -> Unit,
    onAddBodyClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val facilityTitle = customer.commercialFacilityName.ifBlank { customer.name }
    val pumpRoomLabel = customer.pumpRoomCode.trim()
    val primary = MaterialTheme.colorScheme.primary

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        ),
        border = BorderStroke(1.2.dp, primary.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("commercial_body_switcher_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = primary.copy(alpha = 0.14f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Apartment,
                        contentDescription = "Commercial facility",
                        tint = primary,
                        modifier = Modifier.padding(8.dp).size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = facilityTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append("Commercial Multi-Body Facility")
                            if (pumpRoomLabel.isNotBlank()) {
                                append(" • Pump Room: ")
                                append(pumpRoomLabel)
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = primary
                ) {
                    Text(
                        text = "${bodiesOfWater.size} ${if (bodiesOfWater.size == 1) "BODY" else "BODIES"}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            if (bodiesOfWater.isEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Add pools, spas, or splash pads to log separate daily GPM/PSI compliance.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    if (onAddBodyClick != null) {
                        Spacer(modifier = Modifier.width(8.dp))
                        FilledTonalButton(
                            onClick = onAddBodyClick,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("commercial_switcher_add_body_btn")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add Body")
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    bodiesOfWater.forEach { body ->
                        val isSelected = body.id == selectedBodyId
                        val container = if (isSelected) primary else MaterialTheme.colorScheme.surface
                        val content = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                        Surface(
                            onClick = { onSelectBody(body) },
                            shape = RoundedCornerShape(14.dp),
                            color = container,
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("body_switcher_chip_${body.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = waterTypeIcon(body.waterType),
                                    contentDescription = waterTypeLabel(body.waterType),
                                    tint = content,
                                    modifier = Modifier.size(16.dp)
                                )
                                Column {
                                    Text(
                                        text = body.name,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = content,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "${CommercialComplianceEvaluator.formatCompactGallons(body.gallons)} • ${waterTypeLabel(body.waterType)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = content.copy(alpha = 0.82f),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                    if (onAddBodyClick != null) {
                        OutlinedButton(
                            onClick = onAddBodyClick,
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("commercial_switcher_add_body_btn")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Add body of water", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Two-column commercial telemetry card for Flow Rate (GPM) and Filter Pressure (PSI)
 * with live threshold evaluation badges.
 */
@Composable
fun CommercialTelemetryComplianceCard(
    selectedBody: BodyOfWater?,
    flowRateGpm: Double,
    filterPressurePsi: Int,
    onFlowRateChange: (Double) -> Unit,
    onFilterPsiChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val minFlow = selectedBody?.minFlowRateGpm ?: 0.0
    val maxPsi = selectedBody?.maxFilterPressurePsi ?: 25.0
    val flowCheck = remember(flowRateGpm, minFlow) {
        CommercialComplianceEvaluator.evaluateFlowCompliance(flowRateGpm, minFlow)
    }
    val psiCheck = remember(filterPressurePsi, maxPsi) {
        CommercialComplianceEvaluator.evaluatePressureCompliance(filterPressurePsi, maxPsi)
    }
    val (flowFg, flowBg) = complianceColors(flowCheck.status)
    val (psiFg, psiBg) = complianceColors(psiCheck.status)

    var flowText by remember(selectedBody?.id) {
        mutableStateOf(
            if (flowRateGpm > 0.0) {
                if (flowRateGpm % 1.0 == 0.0) flowRateGpm.toInt().toString()
                else String.format(Locale.US, "%.1f", flowRateGpm)
            } else ""
        )
    }
    androidx.compose.runtime.LaunchedEffect(flowRateGpm) {
        val currentParsed = flowText.trim().toDoubleOrNull() ?: 0.0
        if (kotlin.math.abs(currentParsed - flowRateGpm) > 0.001) {
            flowText = if (flowRateGpm > 0.0) {
                if (flowRateGpm % 1.0 == 0.0) flowRateGpm.toInt().toString()
                else String.format(Locale.US, "%.1f", flowRateGpm)
            } else ""
        }
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("commercial_telemetry_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Speed,
                        contentDescription = "Commercial telemetry",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Commercial Flow & Filter Telemetry",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold
                        )
                        if (selectedBody != null) {
                            Text(
                                text = "Logging: ${selectedBody.name} (${selectedBody.sanitizerType})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Flow Rate (GPM) Column
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    border = BorderStroke(1.dp, flowFg.copy(alpha = 0.35f)),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Flow Rate (GPM)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = flowText,
                            onValueChange = { raw ->
                                flowText = raw
                                val parsed = raw.trim().toDoubleOrNull()
                                if (parsed != null && parsed >= 0.0) {
                                    onFlowRateChange(parsed)
                                } else if (raw.isBlank()) {
                                    onFlowRateChange(0.0)
                                }
                            },
                            singleLine = true,
                            placeholder = { Text(if (minFlow > 0.0) "${minFlow.roundToInt()}" else "120") },
                            suffix = { Text("GPM", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("commercial_flow_gpm_input")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilledTonalIconButton(
                                onClick = {
                                    val next = (flowRateGpm - 5.0).coerceAtLeast(0.0)
                                    flowText = next.roundToInt().toString()
                                    onFlowRateChange(next)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("commercial_flow_minus_btn")
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "Decrease flow rate by 5 GPM")
                            }
                            FilledTonalIconButton(
                                onClick = {
                                    val next = flowRateGpm + 5.0
                                    flowText = next.roundToInt().toString()
                                    onFlowRateChange(next)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("commercial_flow_plus_btn")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Increase flow rate by 5 GPM")
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = flowBg,
                            modifier = Modifier
                                .semantics(mergeDescendants = true) {}
                                .testTag("commercial_flow_status_badge")
                        ) {
                            Text(
                                text = flowCheck.badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = flowFg,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        Text(
                            text = flowCheck.detailText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2
                        )
                    }
                }

                // Filter Pressure (PSI) Column
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    border = BorderStroke(1.dp, psiFg.copy(alpha = 0.35f)),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Filter Pressure (PSI)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "$filterPressurePsi PSI",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Black,
                                color = psiFg,
                                modifier = Modifier.testTag("commercial_psi_value_text")
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilledTonalIconButton(
                                onClick = { onFilterPsiChange((filterPressurePsi - 1).coerceAtLeast(0)) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("commercial_psi_minus_btn")
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "Decrease filter PSI")
                            }
                            FilledTonalIconButton(
                                onClick = { onFilterPsiChange((filterPressurePsi + 1).coerceAtMost(80)) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("commercial_psi_plus_btn")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Increase filter PSI")
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = psiBg,
                            modifier = Modifier
                                .semantics(mergeDescendants = true) {}
                                .testTag("commercial_psi_status_badge")
                        ) {
                            Text(
                                text = psiCheck.badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = psiFg,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        Text(
                            text = psiCheck.detailText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2
                        )
                    }
                }
            }
        }
    }
}

/**
 * Chronological Daily Compliance Log showing per-body GPM, PSI, Free Cl, pH, and pass/alert verdicts.
 */
@Composable
fun DailyComplianceLogCard(
    reports: List<ServiceReport>,
    bodiesOfWater: List<BodyOfWater>,
    selectedBodyId: String,
    modifier: Modifier = Modifier
) {
    var filterSelectedBodyOnly by remember(selectedBodyId) {
        mutableStateOf(selectedBodyId.isNotBlank())
    }
    val bodiesById = remember(bodiesOfWater) { bodiesOfWater.associateBy { it.id } }
    val filteredReports = remember(reports, selectedBodyId, filterSelectedBodyOnly) {
        val base = if (filterSelectedBodyOnly && selectedBodyId.isNotBlank()) {
            reports.filter { it.bodyOfWaterId == selectedBodyId }
        } else {
            reports
        }
        base.sortedByDescending { it.serviceTimestamp }.take(12)
    }
    val dateFmt = remember { SimpleDateFormat("MMM d • h:mm a", Locale.US) }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("daily_compliance_log_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.VerifiedUser,
                        contentDescription = "Daily compliance log",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Daily Compliance Log",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "${filteredReports.size} recorded health-code inspections",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (selectedBodyId.isNotBlank()) {
                    FilterChip(
                        selected = filterSelectedBodyOnly,
                        onClick = { filterSelectedBodyOnly = !filterSelectedBodyOnly },
                        label = {
                            Text(
                                text = if (filterSelectedBodyOnly) "Selected Body" else "All Bodies",
                                fontSize = 11.sp
                            )
                        },
                        modifier = Modifier.testTag("compliance_log_filter_chip")
                    )
                }
            }

            if (filteredReports.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No daily compliance logs saved yet for this body of water. Complete and save a reading above to start the health-department audit trail.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    filteredReports.forEachIndexed { idx, rep ->
                        val body = bodiesById[rep.bodyOfWaterId]
                        val verdict = CommercialComplianceEvaluator.evaluateReportCompliance(rep, body)
                        val (fg, bg) = complianceColors(verdict.status)
                        val bodyLabel = rep.bodyOfWaterName.ifBlank { body?.name ?: "Primary Pool" }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("compliance_log_row_${rep.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "$bodyLabel • ${dateFmt.format(Date(rep.serviceTimestamp))}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = bg
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (verdict.status == CommercialComplianceStatus.OPTIMAL) {
                                                    Icons.Default.CheckCircle
                                                } else {
                                                    Icons.Default.Warning
                                                },
                                                contentDescription = verdict.badgeText,
                                                tint = fg,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Text(
                                                text = verdict.badgeText,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = fg
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = buildString {
                                        if (rep.flowRateGpm > 0.0) {
                                            append("Flow: ${rep.flowRateGpm.roundToInt()} GPM • ")
                                        }
                                        append("Filter: ${rep.filterPressurePsi} PSI • FC: ${rep.freeChlorine} ppm • pH: ${rep.pH}")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Inspector: ${rep.technicianName.ifBlank { "Field Tech" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (idx < filteredReports.lastIndex) {
                            Spacer(modifier = Modifier.height(0.dp))
                        }
                    }
                }
            }
        }
    }
}

/**
 * Commercial Bodies of Water management section embedded inside CustomerProfileDialog.
 */
@Composable
fun BodiesOfWaterManagerSection(
    customer: Customer,
    bodiesOfWater: List<BodyOfWater>,
    hasAdminAccess: Boolean,
    onSaveBody: (BodyOfWater) -> Unit,
    onDeleteBody: (BodyOfWater) -> Unit,
    modifier: Modifier = Modifier
) {
    var editingBody by remember { mutableStateOf<BodyOfWater?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val isCommercial = customer.propertyType.equals(PropertyType.COMMERCIAL.name, ignoreCase = true)

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("bodies_of_water_manager_section")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Apartment,
                        contentDescription = "Commercial bodies of water",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = if (isCommercial) "Commercial Bodies of Water" else "Bodies of Water",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold
                        )
                        val subtitle = buildString {
                            if (customer.commercialFacilityName.isNotBlank()) {
                                append(customer.commercialFacilityName)
                            } else {
                                append("${bodiesOfWater.size} aquatic bodies configured")
                            }
                            if (customer.pumpRoomCode.isNotBlank()) {
                                append(" • Pump Room: ${customer.pumpRoomCode}")
                            }
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (hasAdminAccess) {
                    FilledTonalButton(
                        onClick = { showAddDialog = true },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("commercial_add_body_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Body", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }

            if (bodiesOfWater.isEmpty()) {
                Text(
                    text = "No individual bodies configured yet. Add pools, spas, wading pools, or splash pads to track separate GPM/PSI limits and daily compliance logs.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    bodiesOfWater.forEach { body ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("body_of_water_card_${body.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = waterTypeIcon(body.waterType),
                                    contentDescription = waterTypeLabel(body.waterType),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = body.name,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${waterTypeLabel(body.waterType)} • %,d gal • %s".format(
                                            Locale.US,
                                            body.gallons,
                                            body.sanitizerType
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = buildString {
                                            append("Min Flow: ${body.minFlowRateGpm.roundToInt()} GPM • Max PSI: ${body.maxFilterPressurePsi.roundToInt()}")
                                            if (body.requiresDailyLog) append(" • Daily Log")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                if (hasAdminAccess) {
                                    IconButton(
                                        onClick = { editingBody = body },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("edit_body_btn_${body.id}")
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = "Edit ${body.name}", modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(
                                        onClick = { onDeleteBody(body) },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("delete_body_btn_${body.id}")
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Delete ${body.name}",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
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

    if (showAddDialog) {
        AddEditBodyOfWaterDialog(
            customerId = customer.id,
            tenantId = customer.tenantId,
            existingBody = null,
            onDismiss = { showAddDialog = false },
            onSave = { created ->
                onSaveBody(created)
                showAddDialog = false
            }
        )
    }

    editingBody?.let { target ->
        AddEditBodyOfWaterDialog(
            customerId = customer.id,
            tenantId = customer.tenantId,
            existingBody = target,
            onDismiss = { editingBody = null },
            onSave = { updated ->
                onSaveBody(updated)
                editingBody = null
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddEditBodyOfWaterDialog(
    customerId: String,
    tenantId: String,
    existingBody: BodyOfWater?,
    onDismiss: () -> Unit,
    onSave: (BodyOfWater) -> Unit
) {
    var name by remember(existingBody?.id) { mutableStateOf(existingBody?.name ?: "") }
    var waterType by remember(existingBody?.id) { mutableStateOf(existingBody?.waterType ?: "POOL") }
    var gallonsText by remember(existingBody?.id) { mutableStateOf((existingBody?.gallons ?: 45000).toString()) }
    var surfaceType by remember(existingBody?.id) { mutableStateOf(existingBody?.surfaceType ?: "Plaster") }
    var sanitizerType by remember(existingBody?.id) { mutableStateOf(existingBody?.sanitizerType ?: "Chlorine") }
    var minFlowText by remember(existingBody?.id) {
        mutableStateOf(
            existingBody?.minFlowRateGpm?.takeIf { it > 0.0 }?.roundToInt()?.toString() ?: "120"
        )
    }
    var maxPsiText by remember(existingBody?.id) {
        mutableStateOf((existingBody?.maxFilterPressurePsi ?: 25.0).roundToInt().toString())
    }
    var requiresDailyLog by remember(existingBody?.id) { mutableStateOf(existingBody?.requiresDailyLog ?: true) }

    val waterTypes = listOf("POOL", "SPA", "WADING_POOL", "SPLASH_PAD", "FOUNTAIN")
    val sanitizers = listOf("Chlorine", "Saltwater", "Bromine", "UV/Ozone")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (existingBody == null) "Add Body of Water" else "Edit Body of Water",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Body Name *") },
                    placeholder = { Text("e.g., Main Lap Pool, North Hydro Spa") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("body_dialog_name_input")
                )

                Text("Water Type", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    waterTypes.forEach { wt ->
                        FilterChip(
                            selected = waterType == wt,
                            onClick = { waterType = wt },
                            label = { Text(waterTypeLabel(wt), fontSize = 12.sp) },
                            modifier = Modifier.testTag("body_dialog_type_$wt")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = gallonsText,
                        onValueChange = { gallonsText = it },
                        label = { Text("Gallons") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("body_dialog_gallons_input")
                    )
                    OutlinedTextField(
                        value = surfaceType,
                        onValueChange = { surfaceType = it },
                        label = { Text("Surface") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text("Sanitizer System", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    sanitizers.forEach { san ->
                        FilterChip(
                            selected = sanitizerType.equals(san, ignoreCase = true),
                            onClick = { sanitizerType = san },
                            label = { Text(san, fontSize = 12.sp) }
                        )
                    }
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = minFlowText,
                        onValueChange = { minFlowText = it },
                        label = { Text("Min Flow (GPM)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("body_dialog_min_gpm_input")
                    )
                    OutlinedTextField(
                        value = maxPsiText,
                        onValueChange = { maxPsiText = it },
                        label = { Text("Max Filter (PSI)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("body_dialog_max_psi_input")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Requires Daily Compliance Log",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Tracks separate daily GPM/PSI & chemistry logs",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = requiresDailyLog,
                        onCheckedChange = { requiresDailyLog = it },
                        modifier = Modifier.testTag("body_dialog_daily_log_switch")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val now = System.currentTimeMillis()
                    val body = (existingBody ?: BodyOfWater(
                        id = "bow_${now}",
                        tenantId = tenantId,
                        customerId = customerId,
                        name = name.trim()
                    )).copy(
                        name = name.trim(),
                        waterType = waterType,
                        gallons = (gallonsText.trim().toIntOrNull() ?: 15000).coerceAtLeast(100),
                        surfaceType = surfaceType.trim().ifBlank { "Plaster" },
                        sanitizerType = sanitizerType,
                        minFlowRateGpm = (minFlowText.trim().toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0),
                        maxFilterPressurePsi = (maxPsiText.trim().toDoubleOrNull() ?: 25.0).coerceAtLeast(5.0),
                        requiresDailyLog = requiresDailyLog,
                        lastModified = now
                    )
                    onSave(body)
                },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("body_dialog_save_btn")
            ) {
                Text("Save Body")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
