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
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.data.model.ServiceReport
import com.example.data.model.WaterChemistryReadingEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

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
    ALL(
        label = "All 3",
        unit = "% range",
        minY = 0f,
        maxY = 100f,
        idealMin = 25f,
        idealMax = 65f,
        target = 45f,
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
        color = Color(0xFF0EA5E9)
    ),
    CHLORINE(
        label = "Chlorine",
        unit = "ppm",
        minY = 0.0f,
        maxY = 8.0f,
        idealMin = 2.0f,
        idealMax = 4.0f,
        target = 3.0f,
        color = Color(0xFF10B981)
    ),
    ALKALINITY(
        label = "Alkalinity",
        unit = "ppm",
        minY = 40f,
        maxY = 180f,
        idealMin = 80f,
        idealMax = 120f,
        target = 100f,
        color = Color(0xFFF59E0B)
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChemistryHistoryChartCard(
    customerId: String,
    customerName: String,
    serviceReports: List<ServiceReport>,
    waterReadings: List<WaterChemistryReadingEntity>,
    onOpenWaterLab: () -> Unit = {},
    modifier: Modifier = Modifier,
    nowMillis: Long = remember { System.currentTimeMillis() }
) {
    var selectedMetric by remember { mutableStateOf(ChemChartMetric.ALL) }
    val points = remember(customerId, serviceReports, waterReadings, nowMillis) {
        ChemicalHistoryAggregator.collectFourWeekReadings(
            customerId = customerId,
            serviceReports = serviceReports,
            waterReadings = waterReadings,
            nowMillis = nowMillis
        )
    }
    var selectedIndex by remember(customerId, points.size) {
        mutableStateOf(if (points.isNotEmpty()) points.lastIndex else -1)
    }

    LaunchedEffect(points.size) {
        selectedIndex = if (points.isNotEmpty()) points.lastIndex else -1
    }

    ElevatedCard(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 3.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("chem_history_4w_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Header Row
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
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.ShowChart,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.chem_chart_4w_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "${points.size} reading(s) in last 28 days • $customerName",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }

                TextButton(
                    onClick = onOpenWaterLab,
                    modifier = Modifier.testTag("chem_chart_open_lab_btn")
                ) {
                    Icon(Icons.Default.WaterDrop, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Log Test", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Metric Filter Chips
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ChemChartMetric.entries.forEach { metric ->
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
                            selectedContainerColor = metric.color.copy(alpha = 0.16f),
                            selectedLabelColor = metric.color
                        ),
                        modifier = Modifier.testTag("chem_chart_metric_${metric.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (points.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("chem_history_4w_empty")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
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
                // Legend Strip for ALL view or Ideal Target Band for single metric
                if (selectedMetric == ChemChartMetric.ALL) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LegendDot(color = ChemChartMetric.PH.color, label = "pH (7.2–7.6)")
                        LegendDot(color = ChemChartMetric.CHLORINE.color, label = "FC (2–4 ppm)")
                        LegendDot(color = ChemChartMetric.ALKALINITY.color, label = "TA (80–120)")
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LegendDot(
                            color = selectedMetric.color,
                            label = "${selectedMetric.label} Trend"
                        )
                        Text(
                            text = "Ideal: ${formatMetricVal(selectedMetric.idealMin, selectedMetric)}–${formatMetricVal(selectedMetric.idealMax, selectedMetric)} ${selectedMetric.unit}".trim(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF059669)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                ChemistryLineChartCanvas(
                    points = points,
                    metric = selectedMetric,
                    selectedIndex = selectedIndex,
                    nowMillis = nowMillis,
                    onSelectPoint = { idx -> selectedIndex = idx },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(168.dp)
                        .testTag("chem_history_4w_canvas")
                )

                // Selected Point Inspection Pill + 4-Week Averages
                val inspected = points.getOrNull(selectedIndex) ?: points.last()
                val dateFmt = remember { SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()) }
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("chem_history_selected_callout")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${dateFmt.format(Date(inspected.timestampMillis))} • ${inspected.sourceLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "pH ${"%.1f".format(Locale.US, inspected.ph)}  •  Free Cl ${"%.1f".format(Locale.US, inspected.freeChlorine)} ppm  •  Alk ${inspected.totalAlkalinity} ppm",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChemistryLineChartCanvas(
    points: List<ChemReadingPoint>,
    metric: ChemChartMetric,
    selectedIndex: Int,
    nowMillis: Long,
    onSelectPoint: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val axisLabelStyle = TextStyle(
        color = Color(0xFF64748B),
        fontSize = 10.sp,
        fontWeight = FontWeight.Medium
    )
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val surfaceColor = MaterialTheme.colorScheme.surface
    val windowStart = nowMillis - ChemicalHistoryAggregator.FOUR_WEEKS_MILLIS
    val windowSpan = ChemicalHistoryAggregator.FOUR_WEEKS_MILLIS.toFloat()

    Canvas(
        modifier = modifier.pointerInput(points) {
            detectTapGestures { tapOffset ->
                val leftPad = 36.dp.toPx()
                val rightPad = 12.dp.toPx()
                val chartW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                var closestIdx = -1
                var minDistance = Float.MAX_VALUE
                points.forEachIndexed { idx, pt ->
                    val fracX = ((pt.timestampMillis - windowStart).toFloat() / windowSpan).coerceIn(0f, 1f)
                    val px = leftPad + fracX * chartW
                    val dist = abs(tapOffset.x - px)
                    if (dist < minDistance) {
                        minDistance = dist
                        closestIdx = idx
                    }
                }
                if (closestIdx >= 0) {
                    onSelectPoint(closestIdx)
                }
            }
        }
    ) {
        val leftPad = 36.dp.toPx()
        val rightPad = 12.dp.toPx()
        val topPad = 10.dp.toPx()
        val bottomPad = 24.dp.toPx()
        val chartW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
        val chartH = (size.height - topPad - bottomPad).coerceAtLeast(1f)

        fun mapX(timestampMillis: Long): Float {
            val frac = ((timestampMillis - windowStart).toFloat() / windowSpan).coerceIn(0f, 1f)
            return leftPad + frac * chartW
        }

        fun mapYNormalized(value: Float, minVal: Float, maxVal: Float): Float {
            val frac = ((value - minVal) / (maxVal - minVal)).coerceIn(0f, 1f)
            return topPad + chartH * (1f - frac)
        }

        // Draw Ideal Target Zone Band (single-metric mode)
        if (metric != ChemChartMetric.ALL) {
            val idealTopY = mapYNormalized(metric.idealMax, metric.minY, metric.maxY)
            val idealBotY = mapYNormalized(metric.idealMin, metric.minY, metric.maxY)
            drawRect(
                color = Color(0xFF10B981).copy(alpha = 0.13f),
                topLeft = Offset(leftPad, idealTopY),
                size = Size(chartW, (idealBotY - idealTopY).coerceAtLeast(1f))
            )
            val targetY = mapYNormalized(metric.target, metric.minY, metric.maxY)
            drawLine(
                color = Color(0xFF10B981).copy(alpha = 0.6f),
                start = Offset(leftPad, targetY),
                end = Offset(leftPad + chartW, targetY),
                strokeWidth = 1.2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
            )
        }

        // Horizontal Y-axis grid lines & labels (3 lines: max, mid, min)
        val gridFractions = listOf(0f, 0.5f, 1f)
        gridFractions.forEach { frac ->
            val y = topPad + chartH * (1f - frac)
            drawLine(
                color = gridColor,
                start = Offset(leftPad, y),
                end = Offset(leftPad + chartW, y),
                strokeWidth = 1.dp.toPx()
            )
            val labelText = if (metric == ChemChartMetric.ALL) {
                "${(frac * 100).roundToIntCompat()}%"
            } else {
                val valAtTick = metric.minY + frac * (metric.maxY - metric.minY)
                formatMetricVal(valAtTick, metric)
            }
            val measured = textMeasurer.measure(labelText, style = axisLabelStyle)
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(
                    x = (leftPad - measured.size.width - 4.dp.toPx()).coerceAtLeast(0f),
                    y = (y - measured.size.height / 2f).coerceIn(0f, size.height - measured.size.height)
                )
            )
        }

        // Vertical Week dividers & X-axis labels (-4w, -3w, -2w, -1w, Today)
        val weekLabels = listOf("-4w", "-3w", "-2w", "-1w", "Now")
        weekLabels.forEachIndexed { idx, label ->
            val frac = idx / 4f
            val x = leftPad + frac * chartW
            drawLine(
                color = gridColor.copy(alpha = 0.45f),
                start = Offset(x, topPad),
                end = Offset(x, topPad + chartH),
                strokeWidth = 1.dp.toPx()
            )
            val measured = textMeasurer.measure(label, style = axisLabelStyle)
            val labelX = when (idx) {
                0 -> x
                4 -> (x - measured.size.width).coerceAtLeast(leftPad)
                else -> x - measured.size.width / 2f
            }
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(x = labelX, y = topPad + chartH + 6.dp.toPx())
            )
        }

        // Series to render
        val seriesToDraw = if (metric == ChemChartMetric.ALL) {
            listOf(ChemChartMetric.PH, ChemChartMetric.CHLORINE, ChemChartMetric.ALKALINITY)
        } else {
            listOf(metric)
        }

        seriesToDraw.forEach { series ->
            val coords = points.map { pt ->
                val rawVal = when (series) {
                    ChemChartMetric.PH -> pt.ph.toFloat()
                    ChemChartMetric.CHLORINE -> pt.freeChlorine.toFloat()
                    ChemChartMetric.ALKALINITY -> pt.totalAlkalinity.toFloat()
                    ChemChartMetric.ALL -> pt.ph.toFloat()
                }
                Offset(mapX(pt.timestampMillis), mapYNormalized(rawVal, series.minY, series.maxY))
            }

            // Fill gradient under curve when viewing a single metric
            if (metric != ChemChartMetric.ALL && coords.size >= 2) {
                val fillPath = Path().apply {
                    moveTo(coords.first().x, topPad + chartH)
                    coords.forEach { lineTo(it.x, it.y) }
                    lineTo(coords.last().x, topPad + chartH)
                    close()
                }
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(series.color.copy(alpha = 0.24f), Color.Transparent),
                        startY = topPad,
                        endY = topPad + chartH
                    )
                )
            }

            // Connecting polyline
            if (coords.size >= 2) {
                val linePath = Path().apply {
                    moveTo(coords.first().x, coords.first().y)
                    for (i in 1 until coords.size) {
                        lineTo(coords[i].x, coords[i].y)
                    }
                }
                drawPath(
                    path = linePath,
                    color = series.color,
                    style = Stroke(
                        width = 2.6.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }

            // Data point markers
            coords.forEachIndexed { idx, offset ->
                val isSelected = idx == selectedIndex
                if (isSelected) {
                    drawCircle(
                        color = series.color.copy(alpha = 0.25f),
                        radius = 8.dp.toPx(),
                        center = offset
                    )
                }
                drawCircle(
                    color = series.color,
                    radius = if (isSelected) 5.dp.toPx() else 3.8.dp.toPx(),
                    center = offset
                )
                drawCircle(
                    color = surfaceColor,
                    radius = if (isSelected) 2.2.dp.toPx() else 1.6.dp.toPx(),
                    center = offset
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
        ChemChartMetric.ALL -> "${value.roundToIntCompat()}%"
    }
}

private fun Float.roundToIntCompat(): Int = kotlin.math.round(this).toInt()
