package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Engineering
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.BrandBodyFontFamily
import com.example.ui.theme.BrandDisplayFontFamily
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

internal object ExecutiveLoginPalette {
    val DeepNavyTop = Color(0xFF040D1E)
    val DeepNavyMid = Color(0xFF081A36)
    val DeepNavyBottom = Color(0xFF0B2347)
    val GlassSurface = Color(0xFF0F2442)
    val GlassTray = Color(0xFF08162C)
    val OceanCyan = Color(0xFF38BDF8)
    val OceanAzure = Color(0xFF0284C7)
    val SovereignGold = Color(0xFFF5BD02)
    val SovereignAmber = Color(0xFFD97706)
    val CrispWhite = Color(0xFFF8FAFC)
    val SlateLight = Color(0xFFCBD5E1)
    val SlateMuted = Color(0xFF94A3B8)
    val SlateDim = Color(0xFF64748B)
    val HairlineBorder = Color(0x1EFFFFFF)
    val ErrorCoral = Color(0xFFF87171)
    val EmeraldLive = Color(0xFF10B981)
}

private val EXECUTIVE_KEYPAD_ROWS: List<List<String>> = listOf(
    listOf("1", "2", "3"),
    listOf("4", "5", "6"),
    listOf("7", "8", "9"),
    listOf("Clear", "0", "Delete")
)

/**
 * Full-bleed atmospheric deep-ocean backdrop with subtle ambient glow
 * that shifts smoothly between Cyan (Field Tech) and Sovereign Gold (Admin).
 */
fun Modifier.executiveOceanBackdrop(accentGlow: Color): Modifier = this.drawBehind {
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                ExecutiveLoginPalette.DeepNavyTop,
                ExecutiveLoginPalette.DeepNavyMid,
                ExecutiveLoginPalette.DeepNavyBottom
            )
        )
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                accentGlow.copy(alpha = 0.16f),
                accentGlow.copy(alpha = 0.04f),
                Color.Transparent
            ),
            center = Offset(size.width * 0.5f, size.height * 0.12f),
            radius = size.width * 0.72f
        ),
        radius = size.width * 0.72f,
        center = Offset(size.width * 0.5f, size.height * 0.12f)
    )
    val arcCenter = Offset(size.width * 0.5f, size.height * 0.11f)
    listOf(0.32f, 0.52f).forEachIndexed { idx, factor ->
        drawCircle(
            color = Color.White.copy(alpha = if (idx == 0) 0.045f else 0.025f),
            radius = size.width * factor,
            center = arcCenter,
            style = Stroke(width = 1.dp.toPx())
        )
    }
}

@Composable
fun ExecutiveBrandCrest(
    companyName: String,
    activeStatusBadge: String?,
    accentColor: Color,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val animatedAccent by animateColorAsState(
        targetValue = accentColor,
        animationSpec = tween(durationMillis = 260),
        label = "brand_crest_accent"
    )
    val logoSize = if (compact) 54.dp else 64.dp
    val outerGlowSize = if (compact) 64.dp else 74.dp

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(outerGlowSize)
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            animatedAccent.copy(alpha = 0.28f),
                            Color.Transparent
                        )
                    ),
                    shape = CircleShape
                )
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(logoSize + 4.dp)
                    .clip(CircleShape)
                    .background(ExecutiveLoginPalette.DeepNavyTop)
                    .border(
                        width = 1.5.dp,
                        color = animatedAccent.copy(alpha = 0.75f),
                        shape = CircleShape
                    )
                    .padding(2.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.rainbow_pools_brand_logo_1794217019344),
                    contentDescription = companyName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(logoSize)
                        .clip(CircleShape)
                )
            }
        }

        Spacer(modifier = Modifier.height(if (compact) 8.dp else 10.dp))

        Text(
            text = companyName,
            fontFamily = BrandDisplayFontFamily,
            fontWeight = FontWeight.ExtraBold,
            fontSize = if (compact) 19.sp else 21.sp,
            lineHeight = if (compact) 23.sp else 26.sp,
            letterSpacing = (-0.3).sp,
            color = ExecutiveLoginPalette.CrispWhite,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp)
        )

        Spacer(modifier = Modifier.height(3.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .width(14.dp)
                    .height(1.dp)
                    .background(animatedAccent.copy(alpha = 0.5f))
            )
            Spacer(modifier = Modifier.width(7.dp))
            Text(
                text = "FIELD SERVICE & DISPATCH",
                fontFamily = BrandBodyFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 9.5.sp,
                letterSpacing = 1.5.sp,
                color = animatedAccent.copy(alpha = 0.90f),
                maxLines = 1,
                softWrap = false
            )
            Spacer(modifier = Modifier.width(7.dp))
            Box(
                modifier = Modifier
                    .width(14.dp)
                    .height(1.dp)
                    .background(animatedAccent.copy(alpha = 0.5f))
            )
        }

        if (!activeStatusBadge.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                color = ExecutiveLoginPalette.EmeraldLive.copy(alpha = 0.14f),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, ExecutiveLoginPalette.EmeraldLive.copy(alpha = 0.35f))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(ExecutiveLoginPalette.EmeraldLive)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = activeStatusBadge,
                        fontFamily = BrandBodyFontFamily,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFA7F3D0),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun ExecutiveWorkspaceSegmentedSwitch(
    selectedPortal: Int,
    onSelectPortal: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ExecutiveLoginPalette.GlassTray.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, ExecutiveLoginPalette.HairlineBorder),
        shadowElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("intro_role_selector")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            WorkspaceSegmentTile(
                title = "Field Tech",
                subtitle = "Routes & service",
                icon = Icons.Default.Engineering,
                selected = selectedPortal == 0,
                activeAccent = ExecutiveLoginPalette.OceanCyan,
                activeGradient = listOf(Color(0xFF0C3B6E), Color(0xFF0A4E86)),
                onClick = { onSelectPortal(0) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("role_door_tech")
            )
            WorkspaceSegmentTile(
                title = "Admin Portal",
                subtitle = "Dispatch & billing",
                icon = Icons.Default.AdminPanelSettings,
                selected = selectedPortal == 1,
                activeAccent = ExecutiveLoginPalette.SovereignGold,
                activeGradient = listOf(Color(0xFF2E2411), Color(0xFF1A2844)),
                onClick = { onSelectPortal(1) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("role_door_admin")
            )
        }
    }
}

@Composable
private fun WorkspaceSegmentTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    selected: Boolean,
    activeAccent: Color,
    activeGradient: List<Color>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val borderColor by animateColorAsState(
        targetValue = if (selected) activeAccent.copy(alpha = 0.68f) else Color.Transparent,
        animationSpec = tween(220),
        label = "segment_border"
    )
    val iconContainerColor by animateColorAsState(
        targetValue = if (selected) activeAccent else Color.White.copy(alpha = 0.08f),
        animationSpec = tween(220),
        label = "segment_icon_bg"
    )
    val iconTint by animateColorAsState(
        targetValue = if (selected) Color(0xFF041126) else ExecutiveLoginPalette.SlateMuted,
        animationSpec = tween(220),
        label = "segment_icon_tint"
    )

    val bgModifier = if (selected) {
        Modifier.background(Brush.linearGradient(activeGradient), RoundedCornerShape(12.dp))
    } else {
        Modifier.background(Color.Transparent, RoundedCornerShape(12.dp))
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .then(bgModifier)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = activeAccent),
                role = Role.Tab,
                onClick = onClick
            )
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(iconContainerColor)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(16.dp)
            )
        }
        Spacer(modifier = Modifier.width(9.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontFamily = BrandDisplayFontFamily,
                fontSize = 13.5.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Bold,
                color = if (selected) ExecutiveLoginPalette.CrispWhite else ExecutiveLoginPalette.SlateLight,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontFamily = BrandBodyFontFamily,
                fontSize = 10.5.sp,
                lineHeight = 13.sp,
                fontWeight = FontWeight.Medium,
                color = if (selected) activeAccent.copy(alpha = 0.92f) else ExecutiveLoginPalette.SlateDim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ExecutivePinVaultSection(
    resetNonce: Int,
    subtitle: String?,
    accentColor: Color,
    onSubmitPin: suspend (String) -> String?,
    compact: Boolean = false
) {
    val coroutineScope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val latestOnSubmitPin by rememberUpdatedState(onSubmitPin)

    var localPin by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }
    var errorShakeNonce by remember { mutableIntStateOf(0) }
    var isVerifying by remember { mutableStateOf(false) }

    LaunchedEffect(resetNonce) {
        localPin = ""
        localError = null
        isVerifying = false
    }

    val handleKeyPress = remember(coroutineScope, haptics) {
        { key: String ->
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            when (key) {
                "Clear" -> {
                    if (!isVerifying) {
                        localPin = ""
                        localError = null
                    }
                }
                "Delete" -> {
                    if (!isVerifying && localPin.isNotEmpty()) {
                        localPin = localPin.dropLast(1)
                        localError = null
                    }
                }
                else -> {
                    if (!isVerifying && localPin.length < 4) {
                        val nextPin = localPin + key
                        localPin = nextPin
                        localError = null
                        if (nextPin.length == 4) {
                            isVerifying = true
                            coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
                                val err = try {
                                    latestOnSubmitPin(nextPin)
                                } finally {
                                    isVerifying = false
                                }
                                if (err != null) {
                                    localError = err
                                    errorShakeNonce += 1
                                    localPin = ""
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                fontFamily = BrandBodyFontFamily,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                color = ExecutiveLoginPalette.SlateMuted,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(if (compact) 8.dp else 12.dp))
        }

        ExecutivePinDotsRow(
            filledCount = localPin.length,
            hasError = localError != null,
            shakeNonce = errorShakeNonce,
            accentColor = accentColor
        )

        AnimatedVisibility(
            visible = localError != null,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(150))
        ) {
            Surface(
                color = ExecutiveLoginPalette.ErrorCoral.copy(alpha = 0.14f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, ExecutiveLoginPalette.ErrorCoral.copy(alpha = 0.35f)),
                modifier = Modifier.padding(top = 8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = ExecutiveLoginPalette.ErrorCoral,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = localError.orEmpty(),
                        fontFamily = BrandBodyFontFamily,
                        color = Color(0xFFFECACA),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(if (compact) 14.dp else 20.dp))

        ExecutivePinKeypadGrid(
            accentColor = accentColor,
            keyHeight = if (compact) 52.dp else 58.dp,
            rowSpacing = if (compact) 8.dp else 10.dp,
            onKeyClick = handleKeyPress
        )
    }
}

@Composable
private fun ExecutivePinDotsRow(
    filledCount: Int,
    hasError: Boolean,
    shakeNonce: Int,
    accentColor: Color
) {
    val shakeOffset = remember { Animatable(0f) }
    LaunchedEffect(shakeNonce) {
        if (shakeNonce > 0) {
            val pattern = listOf(-14f, 14f, -10f, 10f, -5f, 5f, 0f)
            for (target in pattern) {
                shakeOffset.animateTo(target, animationSpec = tween(durationMillis = 38))
            }
        }
    }

    val animatedAccent by animateColorAsState(
        targetValue = if (hasError) ExecutiveLoginPalette.ErrorCoral else accentColor,
        animationSpec = tween(200),
        label = "pin_dot_accent"
    )

    Row(
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.offset { IntOffset(shakeOffset.value.roundToInt(), 0) }
    ) {
        for (i in 0 until 4) {
            val isFilled = i < filledCount
            val dotScale by animateFloatAsState(
                targetValue = if (isFilled) 1.15f else 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                ),
                label = "pin_dot_scale_$i"
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(22.dp)
            ) {
                if (isFilled || hasError) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(animatedAccent.copy(alpha = 0.24f))
                    )
                }
                Box(
                    modifier = Modifier
                        .size(13.dp)
                        .graphicsLayer {
                            scaleX = dotScale
                            scaleY = dotScale
                        }
                        .clip(CircleShape)
                        .background(
                            when {
                                hasError -> ExecutiveLoginPalette.ErrorCoral
                                isFilled -> animatedAccent
                                else -> Color.Transparent
                            }
                        )
                        .border(
                            width = 1.5.dp,
                            color = when {
                                hasError -> ExecutiveLoginPalette.ErrorCoral
                                isFilled -> animatedAccent
                                else -> Color.White.copy(alpha = 0.36f)
                            },
                            shape = CircleShape
                        )
                )
            }
        }
    }
}

@Composable
private fun ExecutivePinKeypadGrid(
    accentColor: Color,
    keyHeight: Dp,
    rowSpacing: Dp,
    onKeyClick: (String) -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(rowSpacing),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 336.dp)
    ) {
        EXECUTIVE_KEYPAD_ROWS.forEach { row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                row.forEach { keyLabel ->
                    ExecutiveKeypadButton(
                        keyLabel = keyLabel,
                        accentColor = accentColor,
                        keyHeight = keyHeight,
                        onKeyClick = onKeyClick,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ExecutiveKeypadButton(
    keyLabel: String,
    accentColor: Color,
    keyHeight: Dp,
    onKeyClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isUtility = keyLabel == "Clear" || keyLabel == "Delete"
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "key_scale_$keyLabel"
    )
    val keyShape = RoundedCornerShape(16.dp)

    val containerColor = when {
        isPressed -> accentColor.copy(alpha = 0.22f)
        isUtility -> Color.Transparent
        else -> Color.White.copy(alpha = 0.065f)
    }
    val borderColor = when {
        isPressed -> accentColor.copy(alpha = 0.65f)
        isUtility -> Color.Transparent
        else -> Color.White.copy(alpha = 0.11f)
    }

    val onPress = remember(keyLabel, onKeyClick) { { onKeyClick(keyLabel) } }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(keyHeight)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(keyShape)
            .background(containerColor)
            .border(1.dp, borderColor, keyShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = accentColor),
                role = Role.Button,
                onClick = onPress
            )
            .testTag("pin_key_${keyLabel.lowercase()}")
    ) {
        when (keyLabel) {
            "Delete" -> {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Backspace,
                    contentDescription = "Delete",
                    tint = if (isPressed) ExecutiveLoginPalette.CrispWhite else ExecutiveLoginPalette.SlateLight,
                    modifier = Modifier.size(21.dp)
                )
            }
            "Clear" -> {
                Text(
                    text = "Clear",
                    fontFamily = BrandBodyFontFamily,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isPressed) ExecutiveLoginPalette.CrispWhite else ExecutiveLoginPalette.SlateMuted
                )
            }
            else -> {
                Text(
                    text = keyLabel,
                    fontFamily = BrandDisplayFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 24.sp,
                    color = ExecutiveLoginPalette.CrispWhite,
                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                )
            }
        }
    }
}

@Composable
fun ExecutiveSecurityFooter(
    companyName: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.VerifiedUser,
            contentDescription = null,
            tint = ExecutiveLoginPalette.SlateDim,
            modifier = Modifier.size(13.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = "Encrypted Local & Cloud Sync • $companyName",
            fontFamily = BrandBodyFontFamily,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            color = ExecutiveLoginPalette.SlateDim,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
