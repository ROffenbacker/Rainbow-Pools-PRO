package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.CompanyChemicalParameters
import com.example.data.model.ServiceReport
import com.example.data.model.WaterChemistryReadingEntity
import com.example.ui.theme.LocalIsDarkTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil

data class ChemReadingPoint(
    val timestampMillis: Long,
    val ph: Double,
    val freeChlorine: Double,
    val totalAlkalinity: Int,
    val sourceLabel: String
)

enum class ChemChartMetric(
    val label: String,
    val unit: String,
    val minY: Float,
    val maxY: Float,
    val idealMin: Float,
    val idealMax: Float,
    val target: Float,
    val color: Color
) {
    CL_PH(
        label = "Cl + pH",
        unit = "",
        minY = 0f,
        maxY = 100f,
        idealMin = 25f,
        idealMax = 65f,
        target = 45f,
        color = Color(0xFF0EA5E9)
    ),
    ALL(
        label = "All 3",
        unit = "",
        minY = 0f,
        maxY = 100f,
        idealMin = 30f,
        idealMax = 68f,
        target = 50f,
        color = Color(0xFF0284C7)
    ),
    PH(
        label = "pH",
        unit = "",
        minY = 6.6f,
        maxY = 8.4f,
        idealMin = 7.2f,
        idealMax = 7.6f,
        target = 7.4f,
        color = Color(0xFFA855F7)
    ),
    CHLORINE(
        label = "Chlorine",
        unit = "ppm",
        minY = 0.0f,
        maxY = 8.0f,
        idealMin = 2.0f,
        idealMax = 4.0f,
        target = 3.0f,
        color = Color(0xFF0EA5E9)
    ),
    ALKALINITY(
        label = "Alkalinity",
        unit = "ppm",
        minY = 40f,
        maxY = 180f,
        idealMin = 80f,
        idealMax = 120f,
        target = 100f,
        color = Color(0xFF10B981)
    )
}

object ChemicalHistoryAggregator {
    const val FOUR_WEEKS_MILLIS: Long = 28L * 24L * 60L * 60L * 1000L

    fun collectFourWeekReadings(
        customerId: String,
        serviceReports: List<ServiceReport>,
        waterReadings: List<WaterChemistryReadingEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<ChemReadingPoint> {
        val windowStart = nowMillis - FOUR_WEEKS_MILLIS

        val reportPoints = serviceReports
            .asSequence()
            .filter { it.customerId == customerId && it.serviceTimestamp in windowStart..nowMillis }
            .map { r ->
                ChemReadingPoint(
                    timestampMillis = r.serviceTimestamp,
                    ph = r.pH,
                    freeChlorine = r.freeChlorine,
                    totalAlkalinity = r.totalAlkalinity,
                    sourceLabel = "Service Visit"
                )
            }

        val labPoints = waterReadings
            .asSequence()
            .filter { it.customerId == customerId && it.createdAtMillis in windowStart..nowMillis }
            .map { w ->
                ChemReadingPoint(
                    timestampMillis = w.createdAtMillis,
                    ph = w.ph,
                    freeChlorine = w.freeChlorine,
                    totalAlkalinity = w.totalAlkalinity,
                    sourceLabel = "Water Lab"
                )
            }

        val combined = (reportPoints + labPoints)
            .sortedBy { it.timestampMillis }
            .toList()

        // Deduplicate near-simultaneous identical entries
        val deduped = mutableListOf<ChemReadingPoint>()
        for (point in combined) {
            val prev = deduped.lastOrNull()
            if (prev != null &&
                abs(point.timestampMillis - prev.timestampMillis) < 60_000L &&
                abs(point.ph - prev.ph) < 0.01 &&
                abs(point.freeChlorine - prev.freeChlorine) < 0.01 &&
                point.totalAlkalinity == prev.totalAlkalinity
            ) {
                continue
            }
            deduped.add(point)
        }
        return deduped
    }
}

private val TREND_FC_COLOR = Color(0xFF0EA5E9)
private val TREND_FC_LABEL = Color(0xFF38BDF8)
private val TREND_PH_COLOR = Color(0xFFA855F7)
private val TREND_PH_LABEL = Color(0xFFC084FC)
private val TREND_TA_COLOR = Color(0xFF10B981)
private val TREND_TA_LABEL = Color(0xFF34D399)
private val STATUS_IDEAL_GREEN = Color(0xFF10B981)
private val STATUS_WATCH_AMBER = Color(0xFFF59E0B)
private val STATUS_ALERT_RED = Color(0xFFEF4444)

private data class ResolvedMetricSpec(
    val minY: Float,
    val maxY: Float,
    val idealMin: Float,
    val idealMax: Float,
    val target: Float
)

private fun resolveMetricSpec(
    metric: ChemChartMetric,
    companyParams: CompanyChemicalParameters
): ResolvedMetricSpec {
    return when (metric) {
        ChemChartMetric.CHLORINE -> {
            val target = companyParams.targetChlorine.toFloat().coerceIn(0.5f, 15.0f)
            val idealMin = if (abs(target - 3.0f) < 0.05f) 2.0f else maxOf(1.5f, target - 1.0f)
            val idealMax = if (abs(target - 3.0f) < 0.05f) 4.0f else target + 1.5f
            val maxY = maxOf(7.0f, idealMax + 2.5f)
            ResolvedMetricSpec(
                minY = 0.0f,
                maxY = maxY,
                idealMin = idealMin,
                idealMax = idealMax,
                target = target
            )
        }
        ChemChartMetric.PH -> {
            val target = companyParams.targetPh.toFloat().coerceIn(6.8f, 8.2f)
            val idealMin = if (abs(target - 7.4f) < 0.05f) 7.2f else maxOf(7.0f, target - 0.2f)
            val idealMax = if (abs(target - 7.4f) < 0.05f) 7.6f else minOf(8.0f, target + 0.25f)
            ResolvedMetricSpec(
                minY = 6.6f,
                maxY = 8.4f,
                idealMin = idealMin,
                idealMax = idealMax,
                target = target
            )
        }
        ChemChartMetric.ALKALINITY -> {
            val target = companyParams.targetAlkalinity.toFloat().coerceIn(60f, 160f)
            val idealMin = if (abs(target - 100f) < 0.05f) 80f else maxOf(70f, target - 20f)
            val idealMax = if (abs(target - 100f) < 0.05f) 120f else target + 25f
            val maxY = maxOf(180f, idealMax + 35f)
            ResolvedMetricSpec(
                minY = 40f,
                maxY = maxY,
                idealMin = idealMin,
                idealMax = idealMax,
                target = target
            )
        }
        ChemChartMetric.CL_PH,
        ChemChartMetric.ALL -> ResolvedMetricSpec(
            minY = metric.minY,
            maxY = metric.maxY,
            idealMin = metric.idealMin,
            idealMax = metric.idealMax,
            target = metric.target
        )
    }
}

private fun metricStatusColor(
    value: Float,
    metric: ChemChartMetric,
    companyParams: CompanyChemicalParameters = CompanyChemicalParameters()
): Color {
    val spec = resolveMetricSpec(metric, companyParams)
    if (value in spec.idealMin..spec.idealMax) return STATUS_IDEAL_GREEN
    val warnMargin = when (metric) {
        ChemChartMetric.PH -> 0.25f
        ChemChartMetric.CHLORINE -> 1.0f
        ChemChartMetric.ALKALINITY -> 20f
        ChemChartMetric.CL_PH,
        ChemChartMetric.ALL -> 10f
    }
    return if (value in (spec.idealMin - warnMargin)..(spec.idealMax + warnMargin)) {
        STATUS_WATCH_AMBER
    } else {
        STATUS_ALERT_RED
    }
}

private fun metricStatusLabel(
    value: Float,
    metric: ChemChartMetric,
    companyParams: CompanyChemicalParameters = CompanyChemicalParameters()
): String {
    val spec = resolveMetricSpec(metric, companyParams)
    return when {
        value in spec.idealMin..spec.idealMax -> "Ideal"
        value < spec.idealMin -> "Low"
        else -> "High"
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChemistryHistoryChartCard(
    customerId: String,
    customerName: String,
    serviceReports: List<ServiceReport>,
    waterReadings: List<WaterChemistryReadingEntity>,
    companyParams: CompanyChemicalParameters = CompanyChemicalParameters(),
    onOpenWaterLab: () -> Unit = {},
    modifier: Modifier = Modifier,
    nowMillis: Long = remember { System.currentTimeMillis() },
    flatOutlined: Boolean = false
) {
    var selectedMetric by remember { mutableStateOf(ChemChartMetric.CL_PH) }
    val allPoints = remember(customerId, serviceReports, waterReadings, nowMillis) {
        ChemicalHistoryAggregator.collectFourWeekReadings(
            customerId = customerId,
            serviceReports = serviceReports,
            waterReadings = waterReadings,
            nowMillis = nowMillis
        )
    }
    // Display up to the 10 most recent readings along the smooth dual-axis curve
    val displayPoints = remember(allPoints) { allPoints.takeLast(10) }

    var selectedIndex by remember(customerId, displayPoints.size) {
        mutableStateOf(if (displayPoints.isNotEmpty()) displayPoints.lastIndex else -1)
    }

    LaunchedEffect(displayPoints.size) {
        selectedIndex = if (displayPoints.isNotEmpty()) displayPoints.lastIndex else -1
    }

    val shortDateFmt = remember { SimpleDateFormat("M/d", Locale.getDefault()) }
    val fullDateFmt = remember { SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()) }

    val cardContent: @Composable () -> Unit = {
        Column(modifier = Modifier.padding(14.dp)) {
            // Compact Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = TREND_FC_COLOR.copy(alpha = 0.16f),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.ShowChart,
                                contentDescription = null,
                                tint = TREND_FC_COLOR,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.chem_chart_4w_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "${allPoints.size} reading(s) in last 28 days • $customerName",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Metric Filter Chips (Cl + pH default, Chlorine, pH, Alkalinity)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(
                    ChemChartMetric.CL_PH,
                    ChemChartMetric.CHLORINE,
                    ChemChartMetric.PH,
                    ChemChartMetric.ALKALINITY
                ).forEach { metric ->
                    FilterChip(
                        selected = selectedMetric == metric,
                        onClick = { selectedMetric = metric },
                        label = {
                            Text(
                                text = metric.label,
                                fontSize = 12.sp,
                                fontWeight = if (selectedMetric == metric) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = metric.color.copy(alpha = 0.18f),
                            selectedLabelColor = metric.color
                        ),
                        modifier = Modifier.testTag("chem_chart_metric_${metric.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (displayPoints.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("chem_history_4w_empty")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = stringResource(R.string.chem_chart_4w_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                val activeSpec = resolveMetricSpec(selectedMetric, companyParams)
                val phSpec = resolveMetricSpec(ChemChartMetric.PH, companyParams)
                val clSpec = resolveMetricSpec(ChemChartMetric.CHLORINE, companyParams)

                // Summary Balanced KPI + Legend Strip
                val balancedCount = displayPoints.count { pt ->
                    pt.freeChlorine.toFloat() in clSpec.idealMin..clSpec.idealMax &&
                        pt.ph.toFloat() in phSpec.idealMin..phSpec.idealMax
                }
                val balRatio = balancedCount.toFloat() / displayPoints.size.coerceAtLeast(1)
                val balColor = when {
                    balRatio >= 0.75f -> STATUS_IDEAL_GREEN
                    balRatio >= 0.45f -> STATUS_WATCH_AMBER
                    else -> STATUS_ALERT_RED
                }

                if (selectedMetric == ChemChartMetric.CL_PH) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        LegendDot(
                            color = TREND_FC_COLOR,
                            label = "Chlorine (${formatMetricVal(clSpec.idealMin, ChemChartMetric.CHLORINE)}–${formatMetricVal(clSpec.idealMax, ChemChartMetric.CHLORINE)} ppm)"
                        )
                        LegendDot(
                            color = TREND_PH_COLOR,
                            label = "pH (${formatMetricVal(phSpec.idealMin, ChemChartMetric.PH)}–${formatMetricVal(phSpec.idealMax, ChemChartMetric.PH)})"
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = balColor.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, balColor.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = "$balancedCount/${displayPoints.size} Balanced",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = balColor,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            LegendDot(color = STATUS_IDEAL_GREEN, label = "Ideal Zone")
                            LegendDot(color = STATUS_WATCH_AMBER, label = "Watch")
                            LegendDot(color = STATUS_ALERT_RED, label = "Adjust")
                        }
                        Text(
                            text = "Ideal: ${formatMetricVal(activeSpec.idealMin, selectedMetric)}–${formatMetricVal(activeSpec.idealMax, selectedMetric)}${if (selectedMetric.unit.isNotBlank()) " " + selectedMetric.unit else ""}".trim(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = STATUS_IDEAL_GREEN
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                DualAxisChemistryTrendCanvas(
                    points = displayPoints,
                    metric = selectedMetric,
                    companyParams = companyParams,
                    selectedIndex = selectedIndex,
                    dateFormatter = shortDateFmt,
                    onSelectPoint = { idx -> selectedIndex = idx },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(188.dp)
                        .testTag("chem_history_4w_canvas")
                )

                // Selected Visit Inspection Scorecard (exact readings + Ideal/Low/High status)
                val inspected = displayPoints.getOrNull(selectedIndex) ?: displayPoints.last()
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.32f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("chem_history_selected_callout")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = "${fullDateFmt.format(Date(inspected.timestampMillis))} • ${inspected.sourceLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ReadingPill(
                                label = "Free Cl",
                                valueText = "%.1f".format(Locale.US, inspected.freeChlorine),
                                statusText = metricStatusLabel(inspected.freeChlorine.toFloat(), ChemChartMetric.CHLORINE, companyParams),
                                statusColor = metricStatusColor(inspected.freeChlorine.toFloat(), ChemChartMetric.CHLORINE, companyParams),
                                modifier = Modifier.weight(1f)
                            )
                            ReadingPill(
                                label = "pH",
                                valueText = "%.1f".format(Locale.US, inspected.ph),
                                statusText = metricStatusLabel(inspected.ph.toFloat(), ChemChartMetric.PH, companyParams),
                                statusColor = metricStatusColor(inspected.ph.toFloat(), ChemChartMetric.PH, companyParams),
                                modifier = Modifier.weight(1f)
                            )
                            ReadingPill(
                                label = "Alk",
                                valueText = "${inspected.totalAlkalinity}",
                                statusText = metricStatusLabel(inspected.totalAlkalinity.toFloat(), ChemChartMetric.ALKALINITY, companyParams),
                                statusColor = metricStatusColor(inspected.totalAlkalinity.toFloat(), ChemChartMetric.ALKALINITY, companyParams),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }

    if (flatOutlined) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
            modifier = modifier
                .fillMaxWidth()
                .testTag("chem_history_4w_card")
        ) {
            cardContent()
        }
    } else {
        ElevatedCard(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = 3.dp),
            modifier = modifier
                .fillMaxWidth()
                .testTag("chem_history_4w_card")
        ) {
            cardContent()
        }
    }
}

@Composable
private fun ReadingPill(
    label: String,
    valueText: String,
    statusText: String,
    statusColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = label,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = valueText,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = statusColor.copy(alpha = 0.16f)
            ) {
                Text(
                    text = statusText,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = statusColor,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }
        }
    }
}

/**
 * Unified Dual-Axis Smooth Trend Line + Area Chart with aligned emerald Ideal Target Zone,
 * out-of-range Watch/Adjust halo rings, smart non-overlapping value labels, and tap-to-inspect.
 * Shared by both the 4-Week Chemical Trend card and the Water Balance & LSI Health profile card.
 */
@Composable
fun DualAxisChemistryTrendCanvas(
    points: List<ChemReadingPoint>,
    metric: ChemChartMetric,
    companyParams: CompanyChemicalParameters = CompanyChemicalParameters(),
    selectedIndex: Int = -1,
    dateFormatter: SimpleDateFormat = remember { SimpleDateFormat("M/d", Locale.getDefault()) },
    onSelectPoint: (Int) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val textMeasurer = rememberTextMeasurer()

    val stageBg = if (isDark) Color(0xFF0A1426) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
    val stageBorder = if (isDark) Color(0xFF1E3252) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
    val nodeStrokeColor = stageBg
    val gridColor = if (isDark) Color(0xFF94A3B8).copy(alpha = 0.14f) else Color(0xFF64748B).copy(alpha = 0.18f)
    val fcTextCol = if (isDark) TREND_FC_LABEL else Color(0xFF0284C7)
    val phTextCol = if (isDark) TREND_PH_LABEL else Color(0xFF7E22CE)
    val taTextCol = if (isDark) TREND_TA_LABEL else Color(0xFF059669)
    val dateIdleColor = if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B)
    val selectedOutline = if (isDark) Color(0xFF38BDF8) else MaterialTheme.colorScheme.primary

    val axisLabelStyle = remember {
        TextStyle(
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold
        )
    }
    val valueLabelStyle = remember {
        TextStyle(
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
    val headerLabelStyle = remember {
        TextStyle(
            fontSize = 8.5.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.4.sp
        )
    }

    val dashIdeal = remember { PathEffect.dashPathEffect(floatArrayOf(9f, 7f)) }
    val dashGuide = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 5f)) }

    val clSpec = remember(companyParams) { resolveMetricSpec(ChemChartMetric.CHLORINE, companyParams) }
    val phSpec = remember(companyParams) { resolveMetricSpec(ChemChartMetric.PH, companyParams) }
    val taSpec = remember(companyParams) { resolveMetricSpec(ChemChartMetric.ALKALINITY, companyParams) }

    // Compute aligned dual-axis ranges so FC ideal band and pH ideal band occupy the EXACT same Y rectangle
    val maxFcData = remember(points) { points.maxOfOrNull { it.freeChlorine.toFloat() } ?: 4.0f }
    val maxPhData = remember(points) { points.maxOfOrNull { it.ph.toFloat() } ?: 7.6f }
    val maxTaData = remember(points) { points.maxOfOrNull { it.totalAlkalinity.toFloat() } ?: 120f }

    val fcMin = 0f
    var fcMax = maxOf(7.0f, ceil(maxOf(maxFcData, clSpec.idealMax + 2.0f)))
    val phIdealSpan = (phSpec.idealMax - phSpec.idealMin).coerceAtLeast(0.2f)
    val clIdealSpan = (clSpec.idealMax - clSpec.idealMin).coerceAtLeast(0.5f)
    // Expand fcMax slightly if any pH reading would otherwise exceed the aligned phMax
    while (true) {
        val pLow = (clSpec.idealMin - fcMin) / (fcMax - fcMin)
        val bandSpan = clIdealSpan / (fcMax - fcMin)
        val phSpan = phIdealSpan / bandSpan
        val testPhMax = (phSpec.idealMin - pLow * phSpan) + phSpan
        if (maxPhData <= testPhMax - 0.08f || fcMax >= 14f) break
        fcMax += 1f
    }
    val pLow = (clSpec.idealMin - fcMin) / (fcMax - fcMin)
    val bandSpan = clIdealSpan / (fcMax - fcMin)
    val phTotalSpan = phIdealSpan / bandSpan
    val phMin = phSpec.idealMin - pLow * phTotalSpan
    val phMax = phMin + phTotalSpan

    val taMin = 40f
    val taMax = maxOf(taSpec.maxY, (ceil((maxTaData + 10f) / 20f) * 20f))

    val dateLabels = remember(points) {
        points.map { dateFormatter.format(Date(it.timestampMillis)) }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = stageBg,
        border = BorderStroke(1.dp, stageBorder),
        modifier = modifier
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(188.dp)
                .pointerInput(points, metric) {
                    detectTapGestures { tapOffset ->
                        if (points.isEmpty()) return@detectTapGestures
                        val leftPad = (if (metric == ChemChartMetric.ALKALINITY) 34.dp else 28.dp).toPx()
                        val rightPad = (if (metric == ChemChartMetric.CL_PH) 30.dp else 14.dp).toPx()
                        val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                        val idx = if (points.size == 1) {
                            0
                        } else {
                            val frac = ((tapOffset.x - leftPad) / plotW).coerceIn(0f, 1f)
                            kotlin.math.round(frac * points.lastIndex).toInt().coerceIn(0, points.lastIndex)
                        }
                        onSelectPoint(idx)
                    }
                }
        ) {
            if (points.isEmpty()) return@Canvas

            val leftPad = (if (metric == ChemChartMetric.ALKALINITY) 36.dp else 30.dp).toPx()
            val rightPad = (if (metric == ChemChartMetric.CL_PH) 32.dp else 16.dp).toPx()
            val topPad = 24.dp.toPx()
            val bottomPad = 24.dp.toPx()
            val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
            val plotH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
            val baselineY = topPad + plotH

            fun xFor(i: Int): Float = if (points.size == 1) {
                leftPad + plotW / 2f
            } else {
                leftPad + (i.toFloat() / points.lastIndex.toFloat()) * plotW
            }

            fun yFromNorm(norm: Float): Float =
                topPad + plotH * (1f - norm.coerceIn(0.02f, 0.98f))

            fun yFc(v: Float): Float = yFromNorm((v - fcMin) / (fcMax - fcMin))
            fun yPh(v: Float): Float = yFromNorm((v - phMin) / (phMax - phMin))
            fun yTa(v: Float): Float = yFromNorm((v - taMin) / (taMax - taMin))

            // 1. Axis Header Titles (top row)
            val leftTitle = when (metric) {
                ChemChartMetric.PH -> "pH LEVEL"
                ChemChartMetric.ALKALINITY -> "ALKALINITY (PPM)"
                else -> "FREE CHLORINE (PPM)"
            }
            val leftTitleColor = when (metric) {
                ChemChartMetric.PH -> phTextCol
                ChemChartMetric.ALKALINITY -> taTextCol
                else -> fcTextCol
            }
            val leftTitleRes = textMeasurer.measure(leftTitle, style = headerLabelStyle.copy(color = leftTitleColor))
            drawText(leftTitleRes, topLeft = Offset(leftPad, 6.dp.toPx()))

            if (metric == ChemChartMetric.CL_PH) {
                val rightTitleRes = textMeasurer.measure("pH LEVEL", style = headerLabelStyle.copy(color = phTextCol))
                drawText(
                    rightTitleRes,
                    topLeft = Offset((leftPad + plotW - rightTitleRes.size.width).coerceAtLeast(leftPad), 6.dp.toPx())
                )
            }

            // 2. Aligned Emerald Ideal Target Zone Band
            val idealTopY = when (metric) {
                ChemChartMetric.ALKALINITY -> yTa(taSpec.idealMax)
                ChemChartMetric.PH -> yPh(phSpec.idealMax)
                else -> yFc(clSpec.idealMax)
            }
            val idealBotY = when (metric) {
                ChemChartMetric.ALKALINITY -> yTa(taSpec.idealMin)
                ChemChartMetric.PH -> yPh(phSpec.idealMin)
                else -> yFc(clSpec.idealMin)
            }
            drawRoundRect(
                color = STATUS_IDEAL_GREEN.copy(alpha = if (isDark) 0.13f else 0.14f),
                topLeft = Offset(leftPad, idealTopY),
                size = Size(plotW, (idealBotY - idealTopY).coerceAtLeast(4f)),
                cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
            )
            drawLine(
                color = STATUS_IDEAL_GREEN.copy(alpha = 0.50f),
                start = Offset(leftPad, idealTopY),
                end = Offset(leftPad + plotW, idealTopY),
                strokeWidth = 1.dp.toPx(),
                pathEffect = dashIdeal
            )
            drawLine(
                color = STATUS_IDEAL_GREEN.copy(alpha = 0.50f),
                start = Offset(leftPad, idealBotY),
                end = Offset(leftPad + plotW, idealBotY),
                strokeWidth = 1.dp.toPx(),
                pathEffect = dashIdeal
            )

            // 3. Horizontal Gridlines + Left/Right Axis Ticks
            val leftTicks: List<Pair<Float, String>> = when (metric) {
                ChemChartMetric.PH -> listOf(phMin, phSpec.idealMin, phSpec.idealMax, phMax)
                    .map { yPh(it) to "%.1f".format(Locale.US, it) }
                ChemChartMetric.ALKALINITY -> listOf(taMin, taSpec.idealMin, taSpec.idealMax, taMax)
                    .map { yTa(it) to it.roundToIntCompat().toString() }
                else -> {
                    val step = if (fcMax > 8f) 2f else 2f
                    val list = mutableListOf<Pair<Float, String>>()
                    var v = 0f
                    while (v <= fcMax + 0.01f) {
                        list.add(yFc(v) to v.roundToIntCompat().toString())
                        v += step
                    }
                    list
                }
            }
            leftTicks.forEach { (y, lbl) ->
                drawLine(
                    color = gridColor,
                    start = Offset(leftPad, y),
                    end = Offset(leftPad + plotW, y),
                    strokeWidth = 0.85.dp.toPx()
                )
                val res = textMeasurer.measure(lbl, style = axisLabelStyle.copy(color = leftTitleColor))
                drawText(
                    res,
                    topLeft = Offset(
                        x = (leftPad - res.size.width - 5.dp.toPx()).coerceAtLeast(2f),
                        y = (y - res.size.height / 2f).coerceIn(
                            topPad - 4f,
                            (baselineY - res.size.height + 4f).coerceAtLeast(topPad - 4f)
                        )
                    )
                )
            }

            if (metric == ChemChartMetric.CL_PH) {
                val phTicks = listOf(phMin, phSpec.idealMin, phSpec.idealMax, phMax)
                phTicks.forEach { v ->
                    val y = yPh(v)
                    val res = textMeasurer.measure("%.1f".format(Locale.US, v), style = axisLabelStyle.copy(color = phTextCol))
                    drawText(
                        res,
                        topLeft = Offset(
                            x = (leftPad + plotW + 5.dp.toPx()).coerceAtMost((size.width - res.size.width - 2f).coerceAtLeast(0f)),
                            y = (y - res.size.height / 2f).coerceIn(
                                topPad - 4f,
                                (baselineY - res.size.height + 4f).coerceAtLeast(topPad - 4f)
                            )
                        )
                    )
                }
            }

            // 4. Selected Visit Vertical Crosshair Guide
            if (selectedIndex in points.indices) {
                val sx = xFor(selectedIndex)
                drawLine(
                    color = selectedOutline.copy(alpha = 0.55f),
                    start = Offset(sx, topPad),
                    end = Offset(sx, baselineY),
                    strokeWidth = 1.1.dp.toPx(),
                    pathEffect = dashGuide
                )
            }

            // Helper to build smooth Catmull-Rom cubic path & matching area path
            fun buildSmoothLinePath(coords: List<Offset>): Path {
                val path = Path()
                if (coords.isEmpty()) return path
                path.moveTo(coords[0].x, coords[0].y)
                if (coords.size == 1) return path
                for (i in 0 until coords.lastIndex) {
                    val p0 = coords[(i - 1).coerceAtLeast(0)]
                    val p1 = coords[i]
                    val p2 = coords[i + 1]
                    val p3 = coords[(i + 2).coerceAtMost(coords.lastIndex)]
                    val safeBaselineY = baselineY.coerceAtLeast(topPad)
                    val c1x = p1.x + (p2.x - p0.x) / 6f
                    val c1y = (p1.y + (p2.y - p0.y) / 6f).coerceIn(topPad, safeBaselineY)
                    val c2x = p2.x - (p3.x - p1.x) / 6f
                    val c2y = (p2.y - (p3.y - p1.y) / 6f).coerceIn(topPad, safeBaselineY)
                    path.cubicTo(c1x, c1y, c2x, c2y, p2.x, p2.y)
                }
                return path
            }

            fun drawSeriesCurve(coords: List<Offset>, strokeColor: Color, drawArea: Boolean) {
                if (coords.size < 2) return
                val linePath = buildSmoothLinePath(coords)
                if (drawArea) {
                    val areaPath = Path().apply {
                        addPath(linePath)
                        lineTo(coords.last().x, baselineY)
                        lineTo(coords.first().x, baselineY)
                        close()
                    }
                    drawPath(
                        path = areaPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(strokeColor.copy(alpha = 0.24f), strokeColor.copy(alpha = 0.01f)),
                            startY = topPad,
                            endY = baselineY
                        )
                    )
                }
                drawPath(
                    path = linePath,
                    color = strokeColor,
                    style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            val fcCoords = points.mapIndexed { i, pt -> Offset(xFor(i), yFc(pt.freeChlorine.toFloat())) }
            val phCoords = points.mapIndexed { i, pt -> Offset(xFor(i), yPh(pt.ph.toFloat())) }
            val taCoords = points.mapIndexed { i, pt -> Offset(xFor(i), yTa(pt.totalAlkalinity.toFloat())) }

            // 5. Smooth Trend Curves + Soft Area Fill
            when (metric) {
                ChemChartMetric.CL_PH -> {
                    drawSeriesCurve(fcCoords, TREND_FC_COLOR, drawArea = true)
                    drawSeriesCurve(phCoords, TREND_PH_COLOR, drawArea = false)
                }
                ChemChartMetric.CHLORINE -> drawSeriesCurve(fcCoords, TREND_FC_COLOR, drawArea = true)
                ChemChartMetric.PH -> drawSeriesCurve(phCoords, TREND_PH_COLOR, drawArea = true)
                ChemChartMetric.ALKALINITY -> drawSeriesCurve(taCoords, TREND_TA_COLOR, drawArea = true)
                ChemChartMetric.ALL -> {
                    drawSeriesCurve(fcCoords, TREND_FC_COLOR, drawArea = true)
                    drawSeriesCurve(phCoords, TREND_PH_COLOR, drawArea = false)
                    drawSeriesCurve(taCoords, TREND_TA_COLOR, drawArea = false)
                }
            }

            // 6. Nodes, Out-of-Range Halo Rings, Smart Value Labels & X-Axis Dates
            val nodeRadius = 4.dp.toPx()
            val haloRadius = 7.2.dp.toPx()
            val compactValStyle = valueLabelStyle.copy(fontSize = if (points.size >= 8) 9.sp else 10.sp)

            points.forEachIndexed { idx, pt ->
                val cx = xFor(idx)
                val isSelected = idx == selectedIndex
                val fcVal = pt.freeChlorine.toFloat()
                val phVal = pt.ph.toFloat()
                val taVal = pt.totalAlkalinity.toFloat()

                val fcStatus = metricStatusColor(fcVal, ChemChartMetric.CHLORINE, companyParams)
                val phStatus = metricStatusColor(phVal, ChemChartMetric.PH, companyParams)
                val taStatus = metricStatusColor(taVal, ChemChartMetric.ALKALINITY, companyParams)

                val fy = fcCoords[idx].y
                val py = phCoords[idx].y
                val ty = taCoords[idx].y

                fun drawNode(y: Float, coreColor: Color, statusColor: Color, outOfRange: Boolean) {
                    if (outOfRange) {
                        drawCircle(color = statusColor.copy(alpha = 0.22f), radius = haloRadius, center = Offset(cx, y))
                        drawCircle(
                            color = statusColor,
                            radius = haloRadius,
                            center = Offset(cx, y),
                            style = Stroke(width = 1.3.dp.toPx())
                        )
                    }
                    if (isSelected) {
                        drawCircle(
                            color = selectedOutline.copy(alpha = 0.30f),
                            radius = haloRadius + 2.dp.toPx(),
                            center = Offset(cx, y)
                        )
                    }
                    drawCircle(color = nodeStrokeColor, radius = nodeRadius + 1.6.dp.toPx(), center = Offset(cx, y))
                    drawCircle(color = coreColor, radius = nodeRadius, center = Offset(cx, y))
                }

                val closePair = metric == ChemChartMetric.CL_PH && abs(fy - py) < 22.dp.toPx()

                if (metric == ChemChartMetric.CL_PH || metric == ChemChartMetric.CHLORINE || metric == ChemChartMetric.ALL) {
                    val outOfRange = fcVal !in clSpec.idealMin..clSpec.idealMax
                    drawNode(fy, TREND_FC_COLOR, fcStatus, outOfRange)
                    val res = textMeasurer.measure(
                        "%.1f".format(Locale.US, fcVal),
                        style = compactValStyle.copy(color = if (outOfRange) fcStatus else fcTextCol)
                    )
                    val ly = when {
                        closePair -> if (fy <= py) (fy - res.size.height - 6.dp.toPx()).coerceAtLeast(topPad) else (fy + 8.dp.toPx()).coerceAtMost(baselineY - res.size.height)
                        fy < topPad + 16.dp.toPx() -> fy + 8.dp.toPx()
                        else -> fy - res.size.height - 6.dp.toPx()
                    }
                    val minY = topPad - 2.dp.toPx()
                    drawText(
                        res,
                        topLeft = Offset(
                            x = (cx - res.size.width / 2f).coerceIn(leftPad, (leftPad + plotW - res.size.width).coerceAtLeast(leftPad)),
                            y = ly.coerceIn(minY, (baselineY - res.size.height).coerceAtLeast(minY))
                        )
                    )
                }

                if (metric == ChemChartMetric.CL_PH || metric == ChemChartMetric.PH || metric == ChemChartMetric.ALL) {
                    val outOfRange = phVal !in phSpec.idealMin..phSpec.idealMax
                    drawNode(py, TREND_PH_COLOR, phStatus, outOfRange)
                    val res = textMeasurer.measure(
                        "%.1f".format(Locale.US, phVal),
                        style = compactValStyle.copy(color = if (outOfRange) phStatus else phTextCol)
                    )
                    val ly = when {
                        closePair -> if (py < fy) (py - res.size.height - 6.dp.toPx()).coerceAtLeast(topPad) else (py + 8.dp.toPx()).coerceAtMost(baselineY - res.size.height)
                        py < topPad + 16.dp.toPx() -> py + 8.dp.toPx()
                        else -> py - res.size.height - 6.dp.toPx()
                    }
                    val minY = topPad - 2.dp.toPx()
                    drawText(
                        res,
                        topLeft = Offset(
                            x = (cx - res.size.width / 2f).coerceIn(leftPad, (leftPad + plotW - res.size.width).coerceAtLeast(leftPad)),
                            y = ly.coerceIn(minY, (baselineY - res.size.height).coerceAtLeast(minY))
                        )
                    )
                }

                if (metric == ChemChartMetric.ALKALINITY || metric == ChemChartMetric.ALL) {
                    val outOfRange = taVal !in taSpec.idealMin..taSpec.idealMax
                    drawNode(ty, TREND_TA_COLOR, taStatus, outOfRange)
                    if (metric == ChemChartMetric.ALKALINITY) {
                        val res = textMeasurer.measure(
                            taVal.roundToIntCompat().toString(),
                            style = compactValStyle.copy(color = if (outOfRange) taStatus else taTextCol)
                        )
                        val ly = if (ty < topPad + 16.dp.toPx()) ty + 8.dp.toPx() else ty - res.size.height - 6.dp.toPx()
                        val minY = topPad - 2.dp.toPx()
                        drawText(
                            res,
                            topLeft = Offset(
                                x = (cx - res.size.width / 2f).coerceIn(leftPad, (leftPad + plotW - res.size.width).coerceAtLeast(leftPad)),
                                y = ly.coerceIn(minY, (baselineY - res.size.height).coerceAtLeast(minY))
                            )
                        )
                    }
                }

                // Date label cleanly centered along bottom X-axis
                val lbl = dateLabels.getOrElse(idx) { "#${idx + 1}" }
                val lblRes = textMeasurer.measure(
                    text = lbl,
                    style = axisLabelStyle.copy(
                        color = if (isSelected) selectedOutline else dateIdleColor,
                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold
                    )
                )
                drawText(
                    textLayoutResult = lblRes,
                    topLeft = Offset(
                        x = (cx - lblRes.size.width / 2f).coerceIn(2f, (size.width - lblRes.size.width - 2f).coerceAtLeast(2f)),
                        y = baselineY + 6.dp.toPx()
                    )
                )
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Medium
        )
    }
}

private fun formatMetricVal(value: Float, metric: ChemChartMetric): String {
    return when (metric) {
        ChemChartMetric.PH -> "%.1f".format(Locale.US, value)
        ChemChartMetric.CHLORINE -> "%.1f".format(Locale.US, value)
        ChemChartMetric.ALKALINITY -> value.roundToIntCompat().toString()
        ChemChartMetric.CL_PH,
        ChemChartMetric.ALL -> "${value.roundToIntCompat()}%"
    }
}

private fun Float.roundToIntCompat(): Int = kotlin.math.round(this).toInt()
