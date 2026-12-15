package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalIsDarkTheme
import java.util.Locale
import kotlin.math.log10
import kotlin.math.roundToInt

/**
 * Calculates the Langelier Saturation Index (LSI) at typical 82°F pool water temperature
 * with CYA-corrected carbonate alkalinity. Ideal balanced range: -0.30 to +0.30.
 */
fun calculatePoolLsiValue(
    ph: Double,
    alkalinity: Int,
    calciumHardness: Int = 300,
    cyanuricAcid: Int = 40
): Double {
    val carbonateAlk = (alkalinity - (cyanuricAcid / 3.0)).coerceAtLeast(10.0)
    val tf = 0.65 // ~82°F
    val cf = log10(calciumHardness.coerceAtLeast(25).toDouble()) - 0.40
    val af = log10(carbonateAlk)
    val tdsFactor = 12.14
    return ((ph + tf + cf + af - tdsFactor) * 100.0).roundToInt() / 100.0
}

/**
 * Interactive Langelier Saturation Index (LSI) Spectrum Gauge.
 * Displays corrosive (-1.0) -> ideal balanced (-0.30..+0.30) -> scaling (+1.0)
 * with a spring-animated indicator needle and dark-theme-native styling.
 */
@Composable
fun LsiSpectrumGaugeCard(
    lsiValue: Double,
    modifier: Modifier = Modifier,
    subtitle: String = "CYA-corrected • 82°F reference",
    compact: Boolean = false
) {
    val isDark = LocalIsDarkTheme.current
    val isCorrosive = lsiValue < -0.30
    val isScaling = lsiValue > 0.30
    val isBalanced = !isCorrosive && !isScaling

    // Map [-1.0, +1.0] to [0f, 1f]
    val targetFraction = ((lsiValue + 1.0) / 2.0).toFloat().coerceIn(0.02f, 0.98f)
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "lsi_needle_fraction"
    )

    val statusLabel = when {
        isCorrosive -> "CORROSIVE"
        isScaling -> "SCALING"
        else -> "BALANCED"
    }
    val guidanceText = when {
        isCorrosive -> "Aggressive water — may etch plaster or corrode heaters. Raise pH, alkalinity, or calcium."
        isScaling -> "Scale-forming water — risk of cloudy water & calcium buildup. Lower pH or alkalinity."
        else -> "Ideal saturation balance (-0.30 to +0.30) protecting surface finish and equipment."
    }

    val accentColor = when {
        isBalanced && isDark -> Color(0xFF34D399)
        isBalanced -> Color(0xFF059669)
        isCorrosive && isDark -> Color(0xFFFB7185)
        isCorrosive -> Color(0xFFE11D48)
        isDark -> Color(0xFFFBBF24)
        else -> Color(0xFFD97706)
    }
    val containerColor = when {
        isBalanced && isDark -> Color(0xFF062C22)
        isBalanced -> Color(0xFFF0FDF4)
        isCorrosive && isDark -> Color(0xFF3B0D18)
        isCorrosive -> Color(0xFFFFF1F2)
        isDark -> Color(0xFF362207)
        else -> Color(0xFFFFFBEB)
    }
    val pillBgColor = accentColor.copy(alpha = if (isDark) 0.22f else 0.14f)

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.2.dp, accentColor.copy(alpha = if (isDark) 0.45f else 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("lsi_spectrum_gauge_card")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = if (compact) 10.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 9.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isBalanced) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Column {
                        Text(
                            text = "LSI Water Balance Gauge",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (!compact) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = String.format(Locale.US, "%+.2f", lsiValue),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFeatureSettings = "tnum",
                            fontWeight = FontWeight.Black
                        ),
                        color = accentColor,
                        modifier = Modifier.testTag("lsi_gauge_value")
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = pillBgColor,
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.4.sp
                            ),
                            color = accentColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Spectrum Gradient Bar with Ideal Zone Markers & Animated Needle
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp)
                    .testTag("lsi_spectrum_canvas")
            ) {
                val barHeight = 10.dp.toPx()
                val barTop = (size.height - barHeight) / 2f
                val corner = CornerRadius(barHeight / 2f, barHeight / 2f)

                // Full corrosive -> balanced -> scaling gradient bar
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        0.0f to Color(0xFFE11D48),
                        0.28f to Color(0xFFF59E0B),
                        0.35f to Color(0xFF10B981),
                        0.50f to Color(0xFF059669),
                        0.65f to Color(0xFF10B981),
                        0.72f to Color(0xFFF59E0B),
                        1.0f to Color(0xFFEA580C)
                    ),
                    topLeft = Offset(0f, barTop),
                    size = Size(size.width, barHeight),
                    cornerRadius = corner
                )

                // Subtle ideal range bracket ticks at -0.30 (0.35) and +0.30 (0.65)
                val idealLeftX = size.width * 0.35f
                val idealRightX = size.width * 0.65f
                drawLine(
                    color = Color.White.copy(alpha = 0.85f),
                    start = Offset(idealLeftX, barTop - 2.dp.toPx()),
                    end = Offset(idealLeftX, barTop + barHeight + 2.dp.toPx()),
                    strokeWidth = 1.5.dp.toPx()
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.85f),
                    start = Offset(idealRightX, barTop - 2.dp.toPx()),
                    end = Offset(idealRightX, barTop + barHeight + 2.dp.toPx()),
                    strokeWidth = 1.5.dp.toPx()
                )

                // Animated needle marker
                if (size.width <= 0f) return@Canvas
                val needlePad = 9.dp.toPx().coerceAtMost(size.width / 2f)
                val needleX = (size.width * animatedFraction).coerceIn(needlePad, (size.width - needlePad).coerceAtLeast(needlePad))
                val centerY = size.height / 2f
                drawCircle(
                    color = Color.Black.copy(alpha = 0.25f),
                    radius = 9.dp.toPx(),
                    center = Offset(needleX, centerY + 1.dp.toPx())
                )
                drawCircle(
                    color = Color.White,
                    radius = 8.dp.toPx(),
                    center = Offset(needleX, centerY)
                )
                drawCircle(
                    color = accentColor,
                    radius = 8.dp.toPx(),
                    center = Offset(needleX, centerY),
                    style = Stroke(width = 2.6.dp.toPx())
                )
                drawCircle(
                    color = accentColor,
                    radius = 2.8.dp.toPx(),
                    center = Offset(needleX, centerY)
                )
            }

            // Scale axis labels
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "-1.0 Corrosive",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "-0.30  •  Ideal  •  +0.30",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = if (isBalanced) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "+1.0 Scaling",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!compact) {
                Text(
                    text = guidanceText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
