package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Customer
import com.example.ui.MainViewModel
import java.util.Locale

enum class ScheduleMetricMode {
    STOPS,
    GALLONAGE,
    DRIVE_TIME
}

enum class ScheduleDensityLevel(val label: String) {
    BALANCED("Balanced"),
    HEAVY("High Load"),
    OVER_CAPACITY("Over Capacity")
}

@Immutable
data class DayScheduleStats(
    val day: String,
    val shortDay: String,
    val isToday: Boolean,
    val isSelected: Boolean,
    val stopCount: Int,
    val totalGallons: Int,
    val estDriveMiles: Double,
    val estDriveMinutes: Int,
    val densityLevel: ScheduleDensityLevel = ScheduleDensityLevel.BALANCED
)

/**
 * Native Jetpack Compose Weekly Schedule Visualization inspired by Recharts & D3.js.
 * Displays interactive bars for daily stops, water gallonage volume, and travel drive times
 * with smooth benchmark reference lines and direct 1-tap day switching.
 */
@Composable
fun WeeklyScheduleVisualization(
    allCustomers: List<Customer>,
    selectedDay: String,
    onSelectDay: (String) -> Unit,
    modifier: Modifier = Modifier,
    initialExpanded: Boolean = true
) {
    var isExpanded by remember { mutableStateOf(initialExpanded) }
    var metricMode by remember { mutableStateOf(ScheduleMetricMode.STOPS) }

    val daysOfWeek = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
    val todayName = MainViewModel.getTodayDayOfWeek()

    val statsList = remember(allCustomers, selectedDay) {
        daysOfWeek.map { day ->
            val dayCusts = allCustomers.filter {
                val d = it.serviceDayOfWeek.trim()
                (d.equals(day, ignoreCase = true) || d.startsWith(day.take(3), ignoreCase = true) || day.startsWith(d.take(3), ignoreCase = true)) && it.isActive
            }
            val stopCount = dayCusts.size
            val gallons = dayCusts.sumOf { it.poolGallons }
            // Estimated travel metric: ~2.4 miles and 6 mins between clustered stops in Tampa/Seffner
            val estMiles = if (stopCount > 0) (stopCount * 2.8) + 4.0 else 0.0
            val estMins = if (stopCount > 0) ((estMiles * 2.2).toInt() + (stopCount * 22)) else 0
            val density = when {
                estMins > 480 || stopCount >= 15 -> ScheduleDensityLevel.OVER_CAPACITY
                estMins > 360 || stopCount >= 10 -> ScheduleDensityLevel.HEAVY
                else -> ScheduleDensityLevel.BALANCED
            }

            DayScheduleStats(
                day = day,
                shortDay = day.take(3),
                isToday = day.equals(todayName, ignoreCase = true),
                isSelected = day.equals(selectedDay, ignoreCase = true),
                stopCount = stopCount,
                totalGallons = gallons,
                estDriveMiles = estMiles,
                estDriveMinutes = estMins,
                densityLevel = density
            )
        }
    }

    val totalWeekStops = statsList.sumOf { it.stopCount }
    val totalWeekGallons = statsList.sumOf { it.totalGallons }
    val avgStopsPerDay = if (statsList.isNotEmpty()) totalWeekStops.toFloat() / statsList.size else 0f

    val busiestDay = statsList.maxByOrNull { it.stopCount }
    val lightestDay = statsList.filter { it.stopCount > 0 }.minByOrNull { it.stopCount } ?: statsList.firstOrNull()

    ElevatedCard(
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier.fillMaxWidth().testTag("weekly_schedule_viz_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Header: Title, Total Badge, Expand/Collapse
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { isExpanded = !isExpanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF0284C7).copy(alpha = 0.12f),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.BarChart,
                                contentDescription = null,
                                tint = Color(0xFF0284C7),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Weekly Schedule",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "$totalWeekStops STOPS",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "Tap any bar • ${"%,d".format(totalWeekGallons)} gal weekly volume",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = { isExpanded = !isExpanded }
                ) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (isExpanded) "Collapse Chart" else "Expand Chart",
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column {
                    Spacer(modifier = Modifier.height(12.dp))

                    // Metric Mode Selector (Concise 1-line labels prevent wrapping)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = metricMode == ScheduleMetricMode.STOPS,
                            onClick = { metricMode = ScheduleMetricMode.STOPS },
                            label = {
                                Text(
                                    "Stops",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Default.DateRange, contentDescription = null, modifier = Modifier.size(14.dp))
                            },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = metricMode == ScheduleMetricMode.GALLONAGE,
                            onClick = { metricMode = ScheduleMetricMode.GALLONAGE },
                            label = {
                                Text(
                                    "Volume",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Default.WaterDrop, contentDescription = null, modifier = Modifier.size(14.dp))
                            },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = metricMode == ScheduleMetricMode.DRIVE_TIME,
                            onClick = { metricMode = ScheduleMetricMode.DRIVE_TIME },
                            label = {
                                Text(
                                    "Drive",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Default.Speed, contentDescription = null, modifier = Modifier.size(14.dp))
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Canvas Bar Chart Component
                    ScheduleBarChartCanvas(
                        statsList = statsList,
                        metricMode = metricMode,
                        avgBenchmark = avgStopsPerDay,
                        onBarClick = { dayStats ->
                            onSelectDay(dayStats.day)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Summary KPI Badges Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFF0FDF4),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)) {
                                Text(
                                    text = "Peak Day",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF15803D),
                                    fontSize = 10.sp,
                                    maxLines = 1
                                )
                                Text(
                                    text = "${busiestDay?.day?.take(3) ?: "--"} (${busiestDay?.stopCount ?: 0})",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.sp,
                                    color = Color(0xFF14532D),
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFEFF6FF),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)) {
                                Text(
                                    text = "Daily Avg",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF1D4ED8),
                                    fontSize = 10.sp,
                                    maxLines = 1
                                )
                                Text(
                                    text = String.format(Locale.US, "%.1f/day", avgStopsPerDay),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.sp,
                                    color = Color(0xFF1E3A8A),
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFFEF3C7),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)) {
                                Text(
                                    text = "Lightest",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFB45309),
                                    fontSize = 10.sp,
                                    maxLines = 1
                                )
                                Text(
                                    text = "${lightestDay?.day?.take(3) ?: "--"} (${lightestDay?.stopCount ?: 0})",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.sp,
                                    color = Color(0xFF78350F),
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    val overCapDays = statsList.filter { it.densityLevel == ScheduleDensityLevel.OVER_CAPACITY }
                    val heavyDays = statsList.filter { it.densityLevel == ScheduleDensityLevel.HEAVY }
                    if (totalWeekStops > 0) {
                        Spacer(modifier = Modifier.height(8.dp))
                        val densityBg = when {
                            overCapDays.isNotEmpty() -> Color(0xFFFEF2F2)
                            heavyDays.isNotEmpty() -> Color(0xFFFFFBEB)
                            else -> Color(0xFFF0FDF4)
                        }
                        val densityFg = when {
                            overCapDays.isNotEmpty() -> Color(0xFFB91C1C)
                            heavyDays.isNotEmpty() -> Color(0xFFB45309)
                            else -> Color(0xFF047857)
                        }
                        val densityMsg = when {
                            overCapDays.isNotEmpty() ->
                                "Capacity Alert: ${overCapDays.joinToString(", ") { it.shortDay }} exceed 8h shift density"
                            heavyDays.isNotEmpty() ->
                                "Schedule Density: ${heavyDays.joinToString(", ") { it.shortDay }} high load (6–8h) • other days balanced"
                            else -> "Schedule Density: Balanced across all active service days"
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = densityBg,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("weekly_schedule_density_banner")
                        ) {
                            Text(
                                text = densityMsg,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = densityFg,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Custom Canvas drawing interactive bars, target dotted lines, values and day labels.
 */
@Composable
private fun ScheduleBarChartCanvas(
    statsList: List<DayScheduleStats>,
    metricMode: ScheduleMetricMode,
    avgBenchmark: Float,
    onBarClick: (DayScheduleStats) -> Unit,
    modifier: Modifier = Modifier
) {
    val maxMetricValue = remember(statsList, metricMode) {
        val maxVal = when (metricMode) {
            ScheduleMetricMode.STOPS -> statsList.maxOfOrNull { it.stopCount.toFloat() } ?: 1f
            ScheduleMetricMode.GALLONAGE -> statsList.maxOfOrNull { (it.totalGallons / 1000f) } ?: 1f
            ScheduleMetricMode.DRIVE_TIME -> statsList.maxOfOrNull { (it.estDriveMinutes / 60f) } ?: 1f
        }
        maxVal.coerceAtLeast(1f) * 1.25f // 25% top padding for labels
    }

    Box(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(statsList) {
                    detectTapGestures { offset ->
                        if (statsList.isEmpty() || size.width <= 0) return@detectTapGestures
                        val slotWidth = size.width / statsList.size
                        if (slotWidth <= 0) return@detectTapGestures
                        val index = (offset.x / slotWidth).toInt().coerceIn(0, statsList.lastIndex)
                        onBarClick(statsList[index])
                    }
                }
        ) {
            val chartWidth = size.width
            val chartHeight = size.height - 30.dp.toPx() // bottom space for day labels
            val barCount = statsList.size
            if (barCount == 0 || chartWidth <= 0f || chartHeight <= 0f) return@Canvas
            val slotWidth = chartWidth / barCount
            val barWidth = (slotWidth * 0.58f).coerceAtMost(38.dp.toPx())

            // Draw Benchmark Target Guideline (dashed line)
            val benchmarkFraction = (avgBenchmark / maxMetricValue).coerceIn(0.05f, 0.95f)
            val benchmarkY = chartHeight - (chartHeight * benchmarkFraction)
            drawLine(
                color = Color(0xFF94A3B8).copy(alpha = 0.5f),
                start = Offset(0f, benchmarkY),
                end = Offset(chartWidth, benchmarkY),
                strokeWidth = 2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
            )

            // Draw each day bar
            statsList.forEachIndexed { index, stat ->
                val centerX = (index * slotWidth) + (slotWidth / 2f)
                val left = centerX - (barWidth / 2f)

                val rawValue = when (metricMode) {
                    ScheduleMetricMode.STOPS -> stat.stopCount.toFloat()
                    ScheduleMetricMode.GALLONAGE -> stat.totalGallons / 1000f
                    ScheduleMetricMode.DRIVE_TIME -> stat.estDriveMinutes / 60f
                }

                val barFraction = (rawValue / maxMetricValue).coerceIn(0.04f, 1f)
                val barHeight = (chartHeight * barFraction).coerceAtLeast(6.dp.toPx())
                val top = chartHeight - barHeight

                // Select bar gradient
                val gradientBrush = when {
                    stat.isToday -> Brush.verticalGradient(
                        colors = listOf(Color(0xFF10B981), Color(0xFF047857)) // Emerald Green for TODAY
                    )
                    stat.isSelected -> Brush.verticalGradient(
                        colors = listOf(Color(0xFF00A3E0), Color(0xFF0840A5)) // Cyan to Royal Blue for SELECTED
                    )
                    stat.stopCount == 0 -> Brush.verticalGradient(
                        colors = listOf(Color(0xFFCBD5E1), Color(0xFF94A3B8)) // Gray for EMPTY
                    )
                    else -> Brush.verticalGradient(
                        colors = listOf(Color(0xFF38BDF8), Color(0xFF0284C7)) // Standard Blue
                    )
                }

                // Bar Rounded Rectangle
                drawRoundRect(
                    brush = gradientBrush,
                    topLeft = Offset(left, top),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                )

                // Selection Border
                if (stat.isSelected) {
                    drawRoundRect(
                        color = Color(0xFF0B2562),
                        topLeft = Offset(left - 2f, top - 2f),
                        size = Size(barWidth + 4f, barHeight + 4f),
                        cornerRadius = CornerRadius(9.dp.toPx(), 9.dp.toPx()),
                        style = Stroke(width = 3.dp.toPx())
                    )
                }

                // Today Indicator Ring
                if (stat.isToday && !stat.isSelected) {
                    drawRoundRect(
                        color = Color(0xFF10B981),
                        topLeft = Offset(left - 1.5f, top - 1.5f),
                        size = Size(barWidth + 3f, barHeight + 3f),
                        cornerRadius = CornerRadius(9.dp.toPx(), 9.dp.toPx()),
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
            }
        }

        // Overlay Labels for Values and Days (HTML/Text rendered accurately)
        Column(modifier = Modifier.fillMaxSize()) {
            // Upper area with values
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(bottom = 28.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.Bottom
            ) {
                statsList.forEach { stat ->
                    val valueLabel = when (metricMode) {
                        ScheduleMetricMode.STOPS -> "${stat.stopCount}"
                        ScheduleMetricMode.GALLONAGE -> "${(stat.totalGallons / 1000)}k"
                        ScheduleMetricMode.DRIVE_TIME -> String.format(Locale.US, "%.1fh", stat.estDriveMinutes / 60f)
                    }

                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Text(
                            text = valueLabel,
                            fontSize = 11.sp,
                            fontWeight = if (stat.isSelected || stat.isToday) FontWeight.ExtraBold else FontWeight.Bold,
                            color = when {
                                stat.isToday -> Color(0xFF047857)
                                stat.isSelected -> Color(0xFF0B2562)
                                stat.stopCount == 0 -> Color(0xFF94A3B8)
                                else -> MaterialTheme.colorScheme.onSurface
                            },
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            // Bottom Day Axis Labels (Mon, Tue, Wed, Thu, Fri, Sat)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                statsList.forEach { stat ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onBarClick(stat) },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = stat.shortDay,
                            fontSize = 11.sp,
                            fontWeight = if (stat.isSelected || stat.isToday) FontWeight.ExtraBold else FontWeight.SemiBold,
                            color = when {
                                stat.isSelected -> MaterialTheme.colorScheme.primary
                                stat.isToday -> Color(0xFF047857)
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )

                        if (stat.isToday) {
                            Box(
                                modifier = Modifier
                                    .size(4.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF10B981))
                            )
                        } else if (stat.isSelected) {
                            Box(
                                modifier = Modifier
                                    .size(4.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                        }
                    }
                }
            }
        }
    }
}
