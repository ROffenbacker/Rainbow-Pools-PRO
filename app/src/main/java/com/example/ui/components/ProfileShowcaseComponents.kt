package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Pool
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.Customer
import com.example.data.model.RouteStop
import com.example.data.model.ServiceReport
import com.example.data.model.Technician
import com.example.data.model.WeeklyProgressCalculator
import com.example.ui.theme.LocalIsDarkTheme
import java.util.Locale
import kotlin.math.abs
import kotlin.math.log10

data class TechnicianVisualPalette(
    val primary: Color,
    val secondary: Color,
    val gradient: Brush,
    val softTint: Color,
    val badgeBg: Color,
    val badgeText: Color,
    val roleTitle: String
)

fun getTechnicianInitials(name: String): String {
    val parts = name.trim().split(" ").filter { it.isNotBlank() }
    return when {
        parts.size >= 2 -> "${parts[0].first().uppercase()}${parts[1].first().uppercase()}"
        parts.isNotEmpty() -> parts[0].take(2).uppercase()
        else -> "RP"
    }
}

fun getTechnicianVisualPalette(
    tech: Technician,
    isDark: Boolean,
    themeMode: com.example.ui.theme.AppThemeMode = com.example.ui.theme.AppThemeMode.AUTO
): TechnicianVisualPalette {
    val idx = if (tech.isLead) 0 else (abs(tech.id.ifBlank { tech.name }.hashCode()) % 3) + 1
    return when (themeMode) {
        com.example.ui.theme.AppThemeMode.EMERALD_OASIS -> when (idx) {
            0 -> TechnicianVisualPalette(
                primary = Color(0xFF059669),
                secondary = Color(0xFFF5BD02),
                gradient = Brush.linearGradient(listOf(Color(0xFF022C22), Color(0xFF047857), Color(0xFF0D9488))),
                softTint = Color(0xFFECFDF5),
                badgeBg = Color(0xFFF5BD02),
                badgeText = Color(0xFF064E3B),
                roleTitle = "LEAD OPERATIONS & ADMIN"
            )
            1 -> TechnicianVisualPalette(
                primary = Color(0xFF0D9488),
                secondary = Color(0xFF34D399),
                gradient = Brush.linearGradient(listOf(Color(0xFF134E4A), Color(0xFF0D9488), Color(0xFF14B8A6))),
                softTint = Color(0xFFF0FDFA),
                badgeBg = Color(0xFFCCFBF1),
                badgeText = Color(0xFF115E59),
                roleTitle = "SENIOR ROUTE SPECIALIST"
            )
            2 -> TechnicianVisualPalette(
                primary = Color(0xFF047857),
                secondary = Color(0xFF10B981),
                gradient = Brush.linearGradient(listOf(Color(0xFF064E3B), Color(0xFF059669), Color(0xFF10B981))),
                softTint = Color(0xFFECFDF5),
                badgeBg = Color(0xFFD1FAE5),
                badgeText = Color(0xFF065F46),
                roleTitle = "WATER CHEMISTRY TECH"
            )
            else -> TechnicianVisualPalette(
                primary = Color(0xFF15803D),
                secondary = Color(0xFF4ADE80),
                gradient = Brush.linearGradient(listOf(Color(0xFF14532D), Color(0xFF15803D), Color(0xFF0D9488))),
                softTint = Color(0xFFF0FDF4),
                badgeBg = Color(0xFFDCFCE7),
                badgeText = Color(0xFF166534),
                roleTitle = "FIELD ROUTE TECHNICIAN"
            )
        }
        com.example.ui.theme.AppThemeMode.SUNSET_CORAL -> when (idx) {
            0 -> TechnicianVisualPalette(
                primary = Color(0xFFEA580C),
                secondary = Color(0xFFF5BD02),
                gradient = Brush.linearGradient(listOf(Color(0xFF431407), Color(0xFFC2410C), Color(0xFFD97706))),
                softTint = Color(0xFFFFF7ED),
                badgeBg = Color(0xFFF5BD02),
                badgeText = Color(0xFF431407),
                roleTitle = "LEAD OPERATIONS & ADMIN"
            )
            1 -> TechnicianVisualPalette(
                primary = Color(0xFFD97706),
                secondary = Color(0xFFFB923C),
                gradient = Brush.linearGradient(listOf(Color(0xFF78350F), Color(0xFFD97706), Color(0xFFF59E0B))),
                softTint = Color(0xFFFFFBEB),
                badgeBg = Color(0xFFFEF3C7),
                badgeText = Color(0xFF92400E),
                roleTitle = "SENIOR ROUTE SPECIALIST"
            )
            2 -> TechnicianVisualPalette(
                primary = Color(0xFFC2410C),
                secondary = Color(0xFFF97316),
                gradient = Brush.linearGradient(listOf(Color(0xFF7C2D12), Color(0xFFEA580C), Color(0xFFF97316))),
                softTint = Color(0xFFFFF7ED),
                badgeBg = Color(0xFFFFEDD5),
                badgeText = Color(0xFF9A3412),
                roleTitle = "WATER CHEMISTRY TECH"
            )
            else -> TechnicianVisualPalette(
                primary = Color(0xFFE11D48),
                secondary = Color(0xFFFB7185),
                gradient = Brush.linearGradient(listOf(Color(0xFF881337), Color(0xFFC2410C), Color(0xFFEA580C))),
                softTint = Color(0xFFFFF1F2),
                badgeBg = Color(0xFFFFE4E6),
                badgeText = Color(0xFF9F1239),
                roleTitle = "FIELD ROUTE TECHNICIAN"
            )
        }
        com.example.ui.theme.AppThemeMode.OBSIDIAN_CARBON -> when (idx) {
            0 -> TechnicianVisualPalette(
                primary = Color(0xFF10B981),
                secondary = Color(0xFFF5BD02),
                gradient = Brush.linearGradient(listOf(Color(0xFF090D12), Color(0xFF111827), Color(0xFF065F46))),
                softTint = Color(0xFF34D399).copy(alpha = 0.14f),
                badgeBg = Color(0xFFF5BD02),
                badgeText = Color(0xFF090D12),
                roleTitle = "LEAD OPERATIONS & ADMIN"
            )
            1 -> TechnicianVisualPalette(
                primary = Color(0xFF14B8A6),
                secondary = Color(0xFF34D399),
                gradient = Brush.linearGradient(listOf(Color(0xFF090D12), Color(0xFF134E4A), Color(0xFF0D9488))),
                softTint = Color(0xFF14B8A6).copy(alpha = 0.15f),
                badgeBg = Color(0xFF065F46),
                badgeText = Color(0xFF6EE7B7),
                roleTitle = "SENIOR ROUTE SPECIALIST"
            )
            2 -> TechnicianVisualPalette(
                primary = Color(0xFF059669),
                secondary = Color(0xFF38BDF8),
                gradient = Brush.linearGradient(listOf(Color(0xFF0B0F15), Color(0xFF064E3B), Color(0xFF0E7490))),
                softTint = Color(0xFF10B981).copy(alpha = 0.15f),
                badgeBg = Color(0xFF0C4A6E),
                badgeText = Color(0xFF7DD3FC),
                roleTitle = "WATER CHEMISTRY TECH"
            )
            else -> TechnicianVisualPalette(
                primary = Color(0xFF22C55E),
                secondary = Color(0xFF4ADE80),
                gradient = Brush.linearGradient(listOf(Color(0xFF090D12), Color(0xFF14532D), Color(0xFF059669))),
                softTint = Color(0xFF22C55E).copy(alpha = 0.15f),
                badgeBg = Color(0xFF14532D),
                badgeText = Color(0xFF86EFAC),
                roleTitle = "FIELD ROUTE TECHNICIAN"
            )
        }
        com.example.ui.theme.AppThemeMode.DEEP_REEF -> when (idx) {
            0 -> TechnicianVisualPalette(
                primary = Color(0xFF6366F1),
                secondary = Color(0xFFF5BD02),
                gradient = Brush.linearGradient(listOf(Color(0xFF13113C), Color(0xFF3730A3), Color(0xFF0891B2))),
                softTint = Color(0xFF818CF8).copy(alpha = 0.16f),
                badgeBg = Color(0xFFF5BD02),
                badgeText = Color(0xFF13113C),
                roleTitle = "LEAD OPERATIONS & ADMIN"
            )
            1 -> TechnicianVisualPalette(
                primary = Color(0xFF0891B2),
                secondary = Color(0xFF22D3EE),
                gradient = Brush.linearGradient(listOf(Color(0xFF13113C), Color(0xFF155E75), Color(0xFF06B6D4))),
                softTint = Color(0xFF22D3EE).copy(alpha = 0.15f),
                badgeBg = Color(0xFF164E63),
                badgeText = Color(0xFF67E8F9),
                roleTitle = "SENIOR ROUTE SPECIALIST"
            )
            2 -> TechnicianVisualPalette(
                primary = Color(0xFF7C3AED),
                secondary = Color(0xFFA78BFA),
                gradient = Brush.linearGradient(listOf(Color(0xFF1E1042), Color(0xFF5B21B6), Color(0xFF6366F1))),
                softTint = Color(0xFFA78BFA).copy(alpha = 0.16f),
                badgeBg = Color(0xFF4C1D95),
                badgeText = Color(0xFFDDD6FE),
                roleTitle = "WATER CHEMISTRY TECH"
            )
            else -> TechnicianVisualPalette(
                primary = Color(0xFF4F46E5),
                secondary = Color(0xFF818CF8),
                gradient = Brush.linearGradient(listOf(Color(0xFF0E1026), Color(0xFF312E81), Color(0xFF4F46E5))),
                softTint = Color(0xFF6366F1).copy(alpha = 0.16f),
                badgeBg = Color(0xFF312E81),
                badgeText = Color(0xFFC7D2FE),
                roleTitle = "FIELD ROUTE TECHNICIAN"
            )
        }
        else -> when (idx) {
            0 -> TechnicianVisualPalette(
                primary = Color(0xFF0284C7),
                secondary = Color(0xFFF5BD02),
                gradient = Brush.linearGradient(listOf(Color(0xFF091E46), Color(0xFF0C4A8A), Color(0xFF0284C7))),
                softTint = if (isDark) Color(0xFF0284C7).copy(alpha = 0.16f) else Color(0xFFF0F9FF),
                badgeBg = Color(0xFFF5BD02),
                badgeText = Color(0xFF0B2562),
                roleTitle = "LEAD OPERATIONS & ADMIN"
            )
            1 -> TechnicianVisualPalette(
                primary = Color(0xFF0369A1),
                secondary = Color(0xFF38BDF8),
                gradient = Brush.linearGradient(listOf(Color(0xFF082F49), Color(0xFF0369A1), Color(0xFF0EA5E9))),
                softTint = if (isDark) Color(0xFF0EA5E9).copy(alpha = 0.16f) else Color(0xFFF0F9FF),
                badgeBg = if (isDark) Color(0xFF0C4A6E) else Color(0xFFE0F2FE),
                badgeText = if (isDark) Color(0xFF7DD3FC) else Color(0xFF075985),
                roleTitle = "SENIOR ROUTE SPECIALIST"
            )
            2 -> TechnicianVisualPalette(
                primary = Color(0xFF2563EB),
                secondary = Color(0xFF38BDF8),
                gradient = Brush.linearGradient(listOf(Color(0xFF1E1B4B), Color(0xFF1D4ED8), Color(0xFF0284C7))),
                softTint = if (isDark) Color(0xFF3B82F6).copy(alpha = 0.15f) else Color(0xFFEFF6FF),
                badgeBg = if (isDark) Color(0xFF1E3A8A) else Color(0xFFDBEAFE),
                badgeText = if (isDark) Color(0xFF93C5FD) else Color(0xFF1D4ED8),
                roleTitle = "WATER CHEMISTRY TECH"
            )
            else -> TechnicianVisualPalette(
                primary = Color(0xFF4338CA),
                secondary = Color(0xFF818CF8),
                gradient = Brush.linearGradient(listOf(Color(0xFF1E1B4B), Color(0xFF3730A3), Color(0xFF2563EB))),
                softTint = if (isDark) Color(0xFF6366F1).copy(alpha = 0.16f) else Color(0xFFEEF2FF),
                badgeBg = if (isDark) Color(0xFF312E81) else Color(0xFFE0E7FF),
                badgeText = if (isDark) Color(0xFFA5B4FC) else Color(0xFF3730A3),
                roleTitle = "FIELD ROUTE TECHNICIAN"
            )
        }
    }
}

data class PoolLsiSnapshot(
    val lsi: Double,
    val statusLabel: String,
    val statusColor: Color,
    val isBalanced: Boolean
)

fun computePoolLsiSnapshot(report: ServiceReport?): PoolLsiSnapshot? {
    if (report == null) return null
    val cya = report.cyanuricAcid.toDouble().coerceAtLeast(0.0)
    val corrTa = (report.totalAlkalinity.toDouble() - cya * 0.33).coerceAtLeast(10.0)
    val tf = (report.waterTempF.toDouble() - 32.0) * 0.0082 + 0.48
    val cf = log10(report.calciumHardness.toDouble().coerceAtLeast(25.0)) - 0.4
    val af = log10(corrTa)
    val tdsFactor = if (report.saltPpm > 1500) 12.22 else 12.1
    val lsi = (report.pH + tf + cf + af) - tdsFactor
    val balanced = abs(lsi) <= 0.30
    val label = when {
        lsi < -0.30 -> "Corrosive Water"
        lsi > 0.30 -> "Scale-Forming"
        else -> "Sparkling Balanced"
    }
    val color = when {
        balanced -> Color(0xFF0284C7)
        abs(lsi) <= 0.50 -> Color(0xFFF59E0B)
        else -> Color(0xFFEF4444)
    }
    return PoolLsiSnapshot(lsi = lsi, statusLabel = label, statusColor = color, isBalanced = balanced)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomerChemistrySparkline(
    reports: List<ServiceReport>,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val themeMode = com.example.ui.theme.LocalAppThemeMode.current
    val chronological = remember(reports) {
        reports.sortedBy { it.serviceTimestamp }.takeLast(10)
    }
    if (chronological.isEmpty()) return

    val chemPoints = remember(chronological) {
        chronological.map { r ->
            ChemReadingPoint(
                timestampMillis = r.serviceTimestamp,
                ph = r.pH,
                freeChlorine = r.freeChlorine,
                totalAlkalinity = r.totalAlkalinity,
                sourceLabel = "Service Visit"
            )
        }
    }

    var selectedMetric by remember { mutableStateOf(ChemChartMetric.CL_PH) }
    var selectedIndex by remember(chemPoints.size) { mutableStateOf(chemPoints.lastIndex) }
    LaunchedEffect(chemPoints.size) {
        selectedIndex = chemPoints.lastIndex
    }

    val dateFmt = remember { java.text.SimpleDateFormat("M/d", Locale.getDefault()) }
    val detailDateFmt = remember { java.text.SimpleDateFormat("MMM d", Locale.getDefault()) }

    val balancedCount = remember(chemPoints) {
        chemPoints.count { p -> p.freeChlorine in 2.0..4.0 && p.ph in 7.2..7.6 }
    }
    val balanceRatio = balancedCount.toFloat() / chemPoints.size.coerceAtLeast(1)
    val balanceColor = when {
        balanceRatio >= 0.75f -> Color(0xFF10B981)
        balanceRatio >= 0.45f -> Color(0xFFF59E0B)
        else -> Color(0xFFEF4444)
    }

    val fcColor = Color(0xFF0EA5E9)
    val phColor = Color(0xFFA855F7)
    val taColor = Color(0xFF10B981)
    val bgColor = if (isDark) {
        com.example.ui.theme.resolveCardDarkSurfaceColor(themeMode, true)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val stageBg = if (isDark) Color(0xFF0B1324) else MaterialTheme.colorScheme.surface
    val titleColor = if (isDark) Color(0xFFE0F2FE) else MaterialTheme.colorScheme.onSurface
    val subColor = if (isDark) Color(0xFF94A3B8) else MaterialTheme.colorScheme.onSurfaceVariant

    val metricChoices = remember {
        listOf(
            ChemChartMetric.CL_PH,
            ChemChartMetric.CHLORINE,
            ChemChartMetric.PH,
            ChemChartMetric.ALKALINITY
        )
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.36f else 0.24f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("customer_water_balance_trend_card")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Water Chemistry Trend (${chemPoints.size} visit${if (chemPoints.size == 1) "" else "s"})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Unified dual-axis Free Chlorine & pH with aligned ideal zone",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = subColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = balanceColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, balanceColor.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = "$balancedCount/${chemPoints.size} Balanced",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = balanceColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                metricChoices.forEach { metric ->
                    val isSelected = selectedMetric == metric
                    val chipAccent = when (metric) {
                        ChemChartMetric.PH -> phColor
                        ChemChartMetric.ALKALINITY -> taColor
                        else -> fcColor
                    }
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedMetric = metric },
                        label = {
                            Text(
                                text = metric.label,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = chipAccent.copy(alpha = 0.22f),
                            selectedLabelColor = if (isDark) Color.White else chipAccent
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = subColor.copy(alpha = 0.28f),
                            selectedBorderColor = chipAccent.copy(alpha = 0.72f)
                        ),
                        modifier = Modifier
                            .height(32.dp)
                            .testTag("customer_water_balance_metric_${metric.name.lowercase(Locale.US)}")
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = stageBg,
                border = BorderStroke(1.dp, subColor.copy(alpha = if (isDark) 0.20f else 0.16f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                DualAxisChemistryTrendCanvas(
                    points = chemPoints,
                    metric = selectedMetric,
                    selectedIndex = selectedIndex,
                    dateFormatter = dateFmt,
                    onSelectPoint = { tappedIdx -> selectedIndex = tappedIdx },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(196.dp)
                        .padding(horizontal = 4.dp, vertical = 6.dp)
                        .testTag("customer_water_balance_trend_canvas")
                )
            }

            val inspected = chemPoints.getOrNull(selectedIndex) ?: chemPoints.last()
            val fcStatusColor = when {
                inspected.freeChlorine in 2.0..4.0 -> Color(0xFF10B981)
                inspected.freeChlorine in 1.0..5.0 -> Color(0xFFF59E0B)
                else -> Color(0xFFEF4444)
            }
            val phStatusColor = when {
                inspected.ph in 7.2..7.6 -> Color(0xFF10B981)
                inspected.ph in 7.0..7.8 -> Color(0xFFF59E0B)
                else -> Color(0xFFEF4444)
            }
            val taStatusColor = when {
                inspected.totalAlkalinity in 80..120 -> Color(0xFF10B981)
                inspected.totalAlkalinity in 60..140 -> Color(0xFFF59E0B)
                else -> Color(0xFFEF4444)
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = stageBg.copy(alpha = if (isDark) 0.75f else 0.9f),
                border = BorderStroke(1.dp, subColor.copy(alpha = 0.22f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("customer_water_balance_inspector")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = detailDateFmt.format(java.util.Date(inspected.timestampMillis)),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = titleColor
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "FC %.1f".format(Locale.US, inspected.freeChlorine),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = fcStatusColor
                        )
                        Text(
                            text = "pH %.1f".format(Locale.US, inspected.ph),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = phStatusColor
                        )
                        Text(
                            text = "TA ${inspected.totalAlkalinity}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = taStatusColor
                        )
                    }
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (selectedMetric == ChemChartMetric.CL_PH || selectedMetric == ChemChartMetric.CHLORINE) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(fcColor))
                        Text("Free Cl (2.0–4.0)", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = fcColor)
                    }
                }
                if (selectedMetric == ChemChartMetric.CL_PH || selectedMetric == ChemChartMetric.PH) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(phColor))
                        Text("pH (7.2–7.6)", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = phColor)
                    }
                }
                if (selectedMetric == ChemChartMetric.ALKALINITY) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(taColor))
                        Text("Alkalinity (80–120)", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = taColor)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        modifier = Modifier
                            .size(width = 12.dp, height = 7.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color(0xFF10B981).copy(alpha = 0.35f))
                    )
                    Text("Ideal Zone", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF10B981))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(Color(0xFFF59E0B)))
                    Text("Watch", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF59E0B))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(Color(0xFFEF4444)))
                    Text("Adjust", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFEF4444))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TechnicianProfileDialog(
    technician: Technician,
    allCustomers: List<Customer>,
    allRouteStops: List<RouteStop>,
    allReports: List<ServiceReport>,
    hasAdminAccess: Boolean,
    onDismiss: () -> Unit,
    onJumpToTechRoute: (String) -> Unit,
    onSelectCustomer: (Customer) -> Unit = {},
    onEditTechnician: (() -> Unit)? = null,
    onChangePin: (() -> Unit)? = null,
    onDeleteTechnician: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val isDark = LocalIsDarkTheme.current
    val themeMode = com.example.ui.theme.LocalAppThemeMode.current
    val palette = getTechnicianVisualPalette(technician, isDark, themeMode)
    val initials = getTechnicianInitials(technician.name)

    val assignedPools = allCustomers.filter {
        it.isActive && it.assignedTechnician.trim().equals(technician.name.trim(), ignoreCase = true)
    }.sortedWith(compareBy({ it.serviceDayOfWeek }, { it.stopOrder }))

    val checkedOffCount = assignedPools.count { cust ->
        WeeklyProgressCalculator.evaluateStopCompletion(
            customer = cust,
            dayOfWeek = cust.serviceDayOfWeek,
            allRouteStops = allRouteStops,
            allReports = allReports
        ).isCheckedOff
    }
    val progressFraction = if (assignedPools.isNotEmpty()) {
        (checkedOffCount.toFloat() / assignedPools.size.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val totalGallons = assignedPools.sumOf { it.poolGallons }
    val monthlyManagedRev = assignedPools.sumOf { it.monthlyRate }
    val techReportsCount = allReports.count {
        it.technicianName.trim().equals(technician.name.trim(), ignoreCase = true)
    }
    val daysOfWeek = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
    val activeRouteDays = technician.assignedDays.split(",").map { it.trim() }.filter { it.isNotBlank() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.88f)
                .testTag("technician_profile_dialog")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Hero Banner
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.gradient)
                        .padding(horizontal = 16.dp, vertical = 16.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.2f),
                                border = BorderStroke(2.dp, if (technician.isLead) Color(0xFFF5BD02) else Color.White),
                                modifier = Modifier.size(58.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = initials,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Black,
                                        color = Color.White
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (technician.isLead) Color(0xFFF5BD02) else Color.White.copy(alpha = 0.22f)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (technician.isLead) Icons.Default.Star else Icons.Default.Verified,
                                                contentDescription = null,
                                                tint = if (technician.isLead) Color(0xFF0B2562) else Color.White,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = palette.roleTitle,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (technician.isLead) Color(0xFF0B2562) else Color.White
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = technician.name,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DirectionsCar,
                                        contentDescription = null,
                                        tint = Color(0xFFBAE6FD),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "${technician.truckNumber.ifBlank { "Fleet Truck" }} • ${if (technician.isActive) "Active Duty" else "Standby"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFFE0F2FE),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.16f))
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Close Profile", tint = Color.White)
                            }
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Quick Contact & Route Action Dock (Balanced 2-Row Layout)
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    onDismiss()
                                    onJumpToTechRoute(technician.name)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("tech_profile_open_route_btn")
                            ) {
                                Icon(Icons.Default.Route, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Open Route", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                            if (technician.phone.isNotBlank()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilledTonalButton(
                                        onClick = {
                                            com.example.util.IntentSafety.safeDialPhone(context, technician.phone)
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) {
                                        Icon(Icons.Default.Phone, contentDescription = "Call Technician", modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text("Call", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            com.example.util.IntentSafety.safeSendSms(context, technician.phone)
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) {
                                        Icon(Icons.Default.Sms, contentDescription = "Text Technician", modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text("Text", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }

                    // Weekly Checked-Off Performance Banner
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = palette.softTint),
                            border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.EmojiEvents,
                                            contentDescription = null,
                                            tint = Color(0xFF10B981),
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Weekly Route Check-Off",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                    Text(
                                        text = "$checkedOffCount / ${assignedPools.size} Checked Off",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFF10B981)
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                LinearProgressIndicator(
                                    progress = { progressFraction },
                                    color = Color(0xFF10B981),
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    TechMetricTile(
                                        label = "Pools",
                                        value = "${assignedPools.size}",
                                        modifier = Modifier.weight(1f)
                                    )
                                    TechMetricTile(
                                        label = "Volume",
                                        value = "${(totalGallons / 1000)}k gal",
                                        modifier = Modifier.weight(1f)
                                    )
                                    TechMetricTile(
                                        label = if (hasAdminAccess) "Revenue" else "Visits",
                                        value = if (hasAdminAccess) "$${monthlyManagedRev.toInt()}/mo" else "$techReportsCount",
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    // Route Days Breakdown
                    item {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = "Weekly Route Schedule & Day Load",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    daysOfWeek.forEach { day ->
                                        val dayPools = assignedPools.filter { it.serviceDayOfWeek.equals(day, ignoreCase = true) }
                                        val isScheduled = dayPools.isNotEmpty() || activeRouteDays.any { it.equals(day, ignoreCase = true) }
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = if (isScheduled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                            border = BorderStroke(
                                                1.dp,
                                                if (isScheduled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                            )
                                        ) {
                                            Text(
                                                text = "${day.take(3)} (${dayPools.size})",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (isScheduled) FontWeight.ExtraBold else FontWeight.Medium,
                                                color = if (isScheduled) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }
                                if (technician.email.isNotBlank() || technician.phone.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    HorizontalDivider()
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Direct Dispatch Contact",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = listOf(technician.phone, technician.email).filter { it.isNotBlank() }.joinToString(" • "),
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        if (technician.email.isNotBlank()) {
                                            IconButton(
                                                onClick = {
                                                    com.example.util.IntentSafety.safeSendEmail(context, technician.email)
                                                }
                                            ) {
                                                Icon(Icons.Default.Email, contentDescription = "Email Technician", tint = MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                HorizontalDivider()
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Home,
                                        contentDescription = "Starting Point",
                                        tint = if (technician.startLat != null && technician.startLon != null) Color(0xFF059669) else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Route Map Starting Point",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = when {
                                                technician.homeAddress.isNotBlank() -> technician.homeAddress
                                                technician.startLat != null && technician.startLon != null -> "Custom Home Start"
                                                else -> "HQ Depot Default (5350 Bogdonoff Dr, Seffner, FL)"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Admin Management Actions (Edit / Change PIN / Delete)
                    if (hasAdminAccess && (onEditTechnician != null || onChangePin != null || onDeleteTechnician != null)) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (onEditTechnician != null || onChangePin != null) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (onEditTechnician != null) {
                                            OutlinedButton(
                                                onClick = {
                                                    onDismiss()
                                                    onEditTechnician()
                                                },
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(48.dp)
                                                    .testTag("tech_profile_edit_btn")
                                            ) {
                                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = "Edit Tech",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        if (onChangePin != null) {
                                            FilledTonalButton(
                                                onClick = {
                                                    onDismiss()
                                                    onChangePin()
                                                },
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(48.dp)
                                                    .testTag("tech_profile_update_pin_btn")
                                            ) {
                                                Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = "Update PIN",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                                if (onDeleteTechnician != null) {
                                    OutlinedButton(
                                        onClick = {
                                            onDismiss()
                                            onDeleteTechnician()
                                        },
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = MaterialTheme.colorScheme.error
                                        ),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("tech_profile_delete_btn")
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Delete Technician",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Assigned Pools Roster
                    item {
                        Text(
                            text = "Assigned Pool Accounts (${assignedPools.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    if (assignedPools.isEmpty()) {
                        item {
                            Text(
                                text = "No active pool accounts currently assigned to ${technician.name}.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        items(assignedPools.take(12), key = { it.id }) { pool ->
                            val isPoolDone = WeeklyProgressCalculator.evaluateStopCompletion(
                                customer = pool,
                                dayOfWeek = pool.serviceDayOfWeek,
                                allRouteStops = allRouteStops,
                                allReports = allReports
                            ).isCheckedOff
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onDismiss()
                                        onSelectCustomer(pool)
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(
                                            imageVector = if (isPoolDone) Icons.Default.CheckCircle else Icons.Default.Pool,
                                            contentDescription = null,
                                            tint = if (isPoolDone) Color(0xFF10B981) else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = pool.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${pool.serviceDayOfWeek} • ${pool.poolType} • %,d gal".format(pool.poolGallons),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (isPoolDone) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = Color(0xFF10B981).copy(alpha = 0.18f)
                                        ) {
                                            Text(
                                                text = "✓ Done",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color(0xFF10B981),
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom Bar
                Surface(
                    tonalElevation = 8.dp,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                    Button(
                        onClick = onDismiss,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text("Done", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                    }
                }
            }
        }
    }
}

@Composable
private fun TechMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
