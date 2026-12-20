package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalReducedMotion
import com.example.util.ChemLevelStatus
import kotlin.math.abs
import kotlin.math.round
import kotlin.math.roundToInt

/**
 * Interactive, haptic-ticking photometer spectrum slider for pool water chemistry readings.
 * Renders an amber -> emerald (ideal zone) -> rose spectrum track with ideal-zone frame
 * and a responsive status-colored tactile thumb that expands while sliding.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InteractiveSpectrumSlider(
    value: Double,
    minRange: Double,
    maxRange: Double,
    idealStart: Double,
    idealEnd: Double,
    step: Double,
    status: ChemLevelStatus,
    onValueChange: (Double) -> Unit,
    modifier: Modifier = Modifier,
    minLabel: String? = null,
    maxLabel: String? = null,
    sliderTestTag: String? = null
) {
    val isDark = LocalIsDarkTheme.current
    val reducedMotion = LocalReducedMotion.current
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isDragged by interactionSource.collectIsDraggedAsState()
    val isPressed by interactionSource.collectIsPressedAsState()
    val isActive = isDragged || isPressed

    val safeStep = remember(step, minRange, maxRange) {
        if (step > 0.0) step
        else {
            val span = (maxRange - minRange).coerceAtLeast(0.1)
            when {
                span <= 2.5 -> 0.1
                span <= 12.0 -> 0.5
                span <= 150.0 -> 10.0
                span <= 500.0 -> 25.0
                else -> 100.0
            }
        }
    }

    val span = (maxRange - minRange).coerceAtLeast(0.01)
    val idealStartFrac = ((idealStart - minRange) / span).toFloat().coerceIn(0.06f, 0.90f)
    val idealEndFrac = ((idealEnd - minRange) / span).toFloat().coerceIn(idealStartFrac + 0.05f, 0.96f)

    val clampedValue = value.coerceIn(minRange, maxRange).toFloat()
    val animatedValue by animateFloatAsState(
        targetValue = clampedValue,
        animationSpec = elevateTweenSpec(reducedMotion, durationMillis = 140),
        label = "spectrumSliderValue"
    )
    val sliderDisplayValue = if (isActive) clampedValue else animatedValue

    var lastReported by remember(minRange, maxRange) { mutableDoubleStateOf(value) }
    if (!isActive) {
        lastReported = value
    }

    val statusColor by animateColorAsState(
        targetValue = when (status) {
            ChemLevelStatus.BALANCED -> Color(0xFF10B981)
            ChemLevelStatus.LOW -> Color(0xFFF59E0B)
            ChemLevelStatus.HIGH -> Color(0xFFEF4444)
        },
        animationSpec = elevateTweenSpec(reducedMotion, durationMillis = 160),
        label = "spectrumThumbColor"
    )

    val thumbDiameter by animateDpAsState(
        targetValue = if (isActive) 24.dp else 18.dp,
        animationSpec = elevateTweenSpec(reducedMotion, durationMillis = 110),
        label = "spectrumThumbSize"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Slider(
            value = sliderDisplayValue,
            onValueChange = { raw ->
                val rawDouble = raw.toDouble().coerceIn(minRange, maxRange)
                val snapped = minRange + round((rawDouble - minRange) / safeStep) * safeStep
                val clean = if (safeStep >= 1.0) {
                    snapped.roundToInt().toDouble().coerceIn(minRange, maxRange)
                } else {
                    ((snapped * 100.0).roundToInt() / 100.0).coerceIn(minRange, maxRange)
                }
                if (abs(clean - lastReported) >= safeStep * 0.25) {
                    lastReported = clean
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onValueChange(clean)
                }
            },
            valueRange = minRange.toFloat()..maxRange.toFloat(),
            interactionSource = interactionSource,
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .then(if (sliderTestTag != null) Modifier.testTag(sliderTestTag) else Modifier),
            thumb = {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(28.dp)
                ) {
                    if (isActive) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .background(statusColor.copy(alpha = 0.26f), CircleShape)
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(thumbDiameter)
                            .shadow(elevation = if (isActive) 5.dp else 2.dp, shape = CircleShape)
                            .background(
                                color = if (isDark) Color(0xFF0F172A) else Color.White,
                                shape = CircleShape
                            )
                            .border(
                                width = if (isActive) 3.dp else 2.5.dp,
                                color = statusColor,
                                shape = CircleShape
                            )
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (isActive) 7.dp else 5.dp)
                                .background(statusColor, CircleShape)
                        )
                    }
                }
            },
            track = { sliderState ->
                val activeFrac = ((sliderState.value - minRange.toFloat()) / span.toFloat()).coerceIn(0f, 1f)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(16.dp)
                ) {
                    val trackHeight = 6.5.dp.toPx()
                    val trackTop = (size.height - trackHeight) / 2f
                    val radius = CornerRadius(trackHeight / 2f, trackHeight / 2f)

                    // Subtle recessed track glow underneath
                    drawRoundRect(
                        color = (if (isDark) Color.White else Color.Black).copy(alpha = 0.08f),
                        topLeft = Offset(0f, trackTop + 1.dp.toPx()),
                        size = Size(size.width, trackHeight),
                        cornerRadius = radius
                    )

                    // Full photometer spectrum aligned to the parameter's true ideal zone
                    val lowEnd = (idealStartFrac - 0.04f).coerceIn(0.04f, 0.85f)
                    val highStart = (idealEndFrac + 0.04f).coerceIn((lowEnd + 0.08f).coerceAtMost(0.96f), 0.96f)
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            0.0f to Color(0xFFF59E0B),
                            lowEnd to Color(0xFFFBBF24),
                            idealStartFrac to Color(0xFF10B981),
                            idealEndFrac to Color(0xFF10B981),
                            highStart to Color(0xFFF97316),
                            1.0f to Color(0xFFEF4444)
                        ),
                        topLeft = Offset(0f, trackTop),
                        size = Size(size.width, trackHeight),
                        cornerRadius = radius
                    )

                    // Ideal-zone soft highlight frame + boundary ticks
                    val zoneLeft = size.width * idealStartFrac
                    val zoneRight = size.width * idealEndFrac
                    drawRoundRect(
                        color = Color(0xFF10B981).copy(alpha = if (isDark) 0.30f else 0.22f),
                        topLeft = Offset(zoneLeft, trackTop - 3.dp.toPx()),
                        size = Size((zoneRight - zoneLeft).coerceAtLeast(6f), trackHeight + 6.dp.toPx()),
                        cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                    )

                    val tickColor = if (isDark) Color(0xFFA7F3D0).copy(alpha = 0.85f) else Color(0xFF047857).copy(alpha = 0.7f)
                    drawLine(
                        color = tickColor,
                        start = Offset(zoneLeft, trackTop - 3.dp.toPx()),
                        end = Offset(zoneLeft, trackTop + trackHeight + 3.dp.toPx()),
                        strokeWidth = 1.5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = tickColor,
                        start = Offset(zoneRight, trackTop - 3.dp.toPx()),
                        end = Offset(zoneRight, trackTop + trackHeight + 3.dp.toPx()),
                        strokeWidth = 1.5.dp.toPx(),
                        cap = StrokeCap.Round
                    )

                    // Active thumb aura along the track
                    if (size.width > 0f) {
                        val thumbPad = 8.dp.toPx().coerceAtMost(size.width / 2f)
                        val centerX = (size.width * activeFrac).coerceIn(thumbPad, (size.width - thumbPad).coerceAtLeast(thumbPad))
                        drawCircle(
                            color = statusColor.copy(alpha = if (isActive) 0.30f else 0.16f),
                            radius = if (isActive) 11.dp.toPx() else 8.dp.toPx(),
                            center = Offset(centerX, size.height / 2f)
                        )
                    }
                }
            }
        )

        if (minLabel != null || maxLabel != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = minLabel.orEmpty(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.5.sp,
                        lineHeight = 11.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                )
                if (isActive) {
                    Text(
                        text = "Adjusting...",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.5.sp,
                            lineHeight = 11.sp
                        ),
                        fontWeight = FontWeight.Bold,
                        color = statusColor
                    )
                }
                Text(
                    text = maxLabel.orEmpty(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.5.sp,
                        lineHeight = 11.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                )
            }
        }
    }
}

/**
 * Interactive, slideable dosage gauge for the Chemical Dosing Station.
 * Displays an accent-colored liquid fill track, optional target marker for the
 * calculator's recommended dose, and haptic ticks on every step increment.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InteractiveDosageSlider(
    value: Double,
    maxRange: Double,
    step: Double,
    accentColor: Color,
    onValueChange: (Double) -> Unit,
    modifier: Modifier = Modifier,
    suggestedValue: Double? = null,
    zeroLabel: String = "0",
    maxLabel: String = "",
    sliderTestTag: String? = null
) {
    val isDark = LocalIsDarkTheme.current
    val reducedMotion = LocalReducedMotion.current
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isDragged by interactionSource.collectIsDraggedAsState()
    val isPressed by interactionSource.collectIsPressedAsState()
    val isActive = isDragged || isPressed

    val safeStep = step.coerceAtLeast(0.5)
    val effectiveMax = maxOf(
        maxRange,
        value,
        (suggestedValue ?: 0.0) * 1.15
    ).coerceAtLeast(safeStep)

    val clampedValue = value.coerceIn(0.0, effectiveMax).toFloat()
    val animatedValue by animateFloatAsState(
        targetValue = clampedValue,
        animationSpec = elevateTweenSpec(reducedMotion, durationMillis = 140),
        label = "dosageSliderValue"
    )
    val displayValue = if (isActive) clampedValue else animatedValue
    val isDosed = value > 0.0

    var lastReported by remember(effectiveMax) { mutableDoubleStateOf(value) }
    if (!isActive) {
        lastReported = value
    }

    val thumbDiameter by animateDpAsState(
        targetValue = if (isActive) 26.dp else 20.dp,
        animationSpec = elevateTweenSpec(reducedMotion, durationMillis = 110),
        label = "dosageThumbSize"
    )

    val trackBaseColor = if (isDark) {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.90f)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Slider(
            value = displayValue,
            onValueChange = { raw ->
                val snapped = (round(raw.toDouble() / safeStep) * safeStep).coerceIn(0.0, effectiveMax)
                val clean = if (safeStep >= 1.0) {
                    snapped.roundToInt().toDouble()
                } else {
                    (snapped * 100.0).roundToInt() / 100.0
                }
                if (abs(clean - lastReported) >= safeStep * 0.25) {
                    lastReported = clean
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onValueChange(clean)
                }
            },
            valueRange = 0f..effectiveMax.toFloat(),
            interactionSource = interactionSource,
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .then(if (sliderTestTag != null) Modifier.testTag(sliderTestTag) else Modifier),
            thumb = {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(28.dp)
                ) {
                    if (isActive) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .background(accentColor.copy(alpha = 0.26f), CircleShape)
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(thumbDiameter)
                            .shadow(elevation = if (isActive) 5.dp else 2.dp, shape = CircleShape)
                            .background(
                                color = if (isDosed || isActive) accentColor else (if (isDark) Color(0xFF1E293B) else Color.White),
                                shape = CircleShape
                            )
                            .border(
                                width = 2.5.dp,
                                color = if (isDosed || isActive) {
                                    if (isDark) Color(0xFF0F172A) else Color.White
                                } else {
                                    accentColor.copy(alpha = 0.75f)
                                },
                                shape = CircleShape
                            )
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (isActive) 6.dp else 5.dp)
                                .background(
                                    color = if (isDosed || isActive) Color.White else accentColor,
                                    shape = CircleShape
                                )
                        )
                    }
                }
            },
            track = { sliderState ->
                val fillFrac = (sliderState.value / effectiveMax.toFloat()).coerceIn(0f, 1f)
                val suggestedFrac = suggestedValue
                    ?.takeIf { it > 0.0 }
                    ?.let { (it / effectiveMax).toFloat().coerceIn(0.03f, 0.97f) }

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(15.dp)
                ) {
                    val trackHeight = 6.dp.toPx()
                    val trackTop = (size.height - trackHeight) / 2f
                    val radius = CornerRadius(trackHeight / 2f, trackHeight / 2f)

                    // Base empty track
                    drawRoundRect(
                        color = trackBaseColor,
                        topLeft = Offset(0f, trackTop),
                        size = Size(size.width, trackHeight),
                        cornerRadius = radius
                    )

                    // Active dosed gradient fill
                    val fillWidth = (size.width * fillFrac).coerceAtLeast(if (fillFrac > 0f) trackHeight else 0f)
                    if (fillWidth > 0f) {
                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    accentColor.copy(alpha = 0.65f),
                                    accentColor
                                ),
                                startX = 0f,
                                endX = fillWidth
                            ),
                            topLeft = Offset(0f, trackTop),
                            size = Size(fillWidth, trackHeight),
                            cornerRadius = radius
                        )
                    }

                    // Recommended target marker on track
                    if (suggestedFrac != null) {
                        val markerX = size.width * suggestedFrac
                        drawLine(
                            color = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7),
                            start = Offset(markerX, trackTop - 3.dp.toPx()),
                            end = Offset(markerX, trackTop + trackHeight + 3.dp.toPx()),
                            strokeWidth = 2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }
            }
        )

        if (maxLabel.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = zeroLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                )
                Text(
                    text = maxLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                )
            }
        }
    }
}
