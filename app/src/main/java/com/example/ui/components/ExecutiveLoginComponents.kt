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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Backspace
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
    val DeepNavyTop = Color(0xFF030B1A)
    val DeepNavyMid = Color(0xFF071731)
    val DeepNavyBottom = Color(0xFF0B2246)
    val GlassSurface = Color(0xFF0D203D)
    val GlassTray = Color(0xFF08152B)
    val OceanCyan = Color(0xFF38BDF8)
    val OceanAzure = Color(0xFF0284C7)
    val SovereignGold = Color(0xFFF5BD02)
    val SovereignAmber = Color(0xFFD97706)
    val CrispWhite = Color(0xFFF8FAFC)
    val SlateLight = Color(0xFFCBD5E1)
    val SlateMuted = Color(0xFF8FA3BF)
    val SlateDim = Color(0xFF64748B)
    val HairlineBorder = Color(0x22FFFFFF)
    val ErrorCoral = Color(0xFFF87171)
    val EmeraldLive = Color(0xFF10B981)
}

private data class KeypadSpec(val key: String, val letters: String = "")

private val EXECUTIVE_KEYPAD_ROWS: List<List<KeypadSpec>> = listOf(
    listOf(KeypadSpec("1", ""), KeypadSpec("2", "ABC"), KeypadSpec("3", "DEF")),
    listOf(KeypadSpec("4", "GHI"), KeypadSpec("5", "JKL"), KeypadSpec("6", "MNO")),
    listOf(KeypadSpec("7", "PQRS"), KeypadSpec("8", "TUV"), KeypadSpec("9", "WXYZ")),
    listOf(KeypadSpec("Clear"), KeypadSpec("0", "+"), KeypadSpec("Delete"))
)

/**
 * Full-bleed atmospheric deep-ocean architectural backdrop with subtle caustic light rays
 * and ambient accent glow that responds smoothly to the active portal (Cyan vs Sovereign Gold).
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
    // Primary top-center luminous aura behind the company crest
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                accentGlow.copy(alpha = 0.22f),
                accentGlow.copy(alpha = 0.06f),
                Color.Transparent
            ),
            center = Offset(size.width * 0.5f, size.height * 0.14f),
            radius = size.width * 0.78f
        ),
        radius = size.width * 0.78f,
        center = Offset(size.width * 0.5f, size.height * 0.14f)
    )
    // Secondary warm champagne off-axis highlight for depth
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                ExecutiveLoginPalette.SovereignGold.copy(alpha = 0.07f),
                Color.Transparent
            ),
            center = Offset(size.width * 0.88f, size.height * 0.84f),
            radius = size.width * 0.65f
        ),
        radius = size.width * 0.65f,
        center = Offset(size.width * 0.88f, size.height * 0.84f)
    )
    // Whisper-thin architectural concentric arcs framing the brand emblem
    val arcCenter = Offset(size.width * 0.5f, size.height * 0.13f)
    listOf(0.36f, 0.54f, 0.74f).forEachIndexed { idx, factor ->
        drawCircle(
            color = Color.White.copy(alpha = if (idx == 0) 0.055f else 0.03f),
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
    modifier: Modifier = Modifier
) {
    val animatedAccent by animateColorAsState(
        targetValue = accentColor,
        animationSpec = tween(durationMillis = 260),
        label = "brand_crest_accent"
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Dual-ring illuminated emblem medallion
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(80.dp)
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            animatedAccent.copy(alpha = 0.30f),
                            Color.Transparent
                        )
                    ),
                    shape = CircleShape
                )
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(70.dp)
                    .clip(CircleShape)
                    .background(ExecutiveLoginPalette.DeepNavyTop)
                    .border(
                        width = 1.75.dp,
                        brush = Brush.sweepGradient(
                            colors = listOf(
                                ExecutiveLoginPalette.OceanCyan,
                                ExecutiveLoginPalette.SovereignGold,
                                Color.White.copy(alpha = 0.85f),
                                ExecutiveLoginPalette.OceanCyan
                            )
                        ),
                        shape = CircleShape
                    )
                    .padding(3.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.rainbow_pools_brand_logo_1794217019344),
                    contentDescription = companyName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = companyName,
            fontFamily = BrandDisplayFontFamily,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 22.sp,
            lineHeight = 27.sp,
            letterSpacing = (-0.4).sp,
            color = ExecutiveLoginPalette.CrispWhite,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp)
        )

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .width(16.dp)
                    .height(1.dp)
                    .background(animatedAccent.copy(alpha = 0.55f))
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "FIELD SERVICE & ROUTE DISPATCH",
                fontFamily = BrandBodyFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.sp,
                letterSpacing = 1.8.sp,
                color = animatedAccent.copy(alpha = 0.92f),
                maxLines = 1
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .width(16.dp)
                    .height(1.dp)
                    .background(animatedAccent.copy(alpha = 0.55f))
            )
        }

        if (!activeStatusBadge.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                color = ExecutiveLoginPalette.EmeraldLive.copy(alpha = 0.14f),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, ExecutiveLoginPalette.EmeraldLive.copy(alpha = 0.35f))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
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
                        fontSize = 11.sp,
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
        shape = RoundedCornerShape(20.dp),
        color = ExecutiveLoginPalette.GlassTray.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, ExecutiveLoginPalette.HairlineBorder),
        shadowElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("intro_role_selector")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(5.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            WorkspaceSegmentTile(
                title = "Field Tech",
                subtitle = "Routes & service",
                icon = Icons.Default.Engineering,
                selected = selectedPortal == 0,
                activeAccent = ExecutiveLoginPalette.OceanCyan,
                activeGradient = listOf(Color(0xFF0C3566), Color(0xFF0B508A)),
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
                activeGradient = listOf(Color(0xFF2B2212), Color(0xFF1A2540)),
                badgeText = "ADMIN",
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
    modifier: Modifier = Modifier,
    badgeText: String? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val borderColor by animateColorAsState(
        targetValue = if (selected) activeAccent.copy(alpha = 0.72f) else Color.Transparent,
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
        Modifier.background(Brush.linearGradient(activeGradient), RoundedCornerShape(15.dp))
    } else {
        Modifier.background(Color.Transparent, RoundedCornerShape(15.dp))
    }

    Box(
        modifier = modifier
            .heightIn(min = 66.dp)
            .clip(RoundedCornerShape(15.dp))
            .then(bgModifier)
            .border(1.dp, borderColor, RoundedCornerShape(15.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = activeAccent),
                role = Role.Tab,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(iconContainerColor)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(15.dp)
                    )
                }
                if (badgeText != null) {
                    Surface(
                        color = if (selected) {
                            ExecutiveLoginPalette.SovereignGold
                        } else {
                            ExecutiveLoginPalette.SovereignGold.copy(alpha = 0.18f)
                        },
                        shape = RoundedCornerShape(5.dp)
                    ) {
                        Text(
                            text = badgeText,
                            fontFamily = BrandBodyFontFamily,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.8.sp,
                            color = if (selected) Color(0xFF0B1F42) else ExecutiveLoginPalette.SovereignGold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(7.dp))

            Text(
                text = title,
                fontFamily = BrandDisplayFontFamily,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                color = if (selected) ExecutiveLoginPalette.CrispWhite else ExecutiveLoginPalette.SlateLight,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontFamily = BrandBodyFontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = if (selected) activeAccent.copy(alpha = 0.90f) else ExecutiveLoginPalette.SlateDim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ExecutivePinVaultSection(
    resetNonce: Int,
    subtitle: String,
    accentColor: Color,
    onSubmitPin: suspend (String) -> String?
) {
    val coroutineScope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val latestOnSubmitPin by rememberUpdatedState(onSubmitPin)

    // Local state keeps keypad taps instantaneous without recomposing the parent screen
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
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = subtitle,
            fontFamily = BrandBodyFontFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = ExecutiveLoginPalette.SlateMuted,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(14.dp))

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
                modifier = Modifier.padding(top = 12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = ExecutiveLoginPalette.ErrorCoral,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = localError.orEmpty(),
                        fontFamily = BrandBodyFontFamily,
                        color = Color(0xFFFECACA),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        ExecutivePinKeypadGrid(
            accentColor = accentColor,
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
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.offset { IntOffset(shakeOffset.value.roundToInt(), 0) }
    ) {
        for (i in 0 until 4) {
            val isFilled = i < filledCount
            val dotScale by animateFloatAsState(
                targetValue = if (isFilled) 1.12f else 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                ),
                label = "pin_dot_scale_$i"
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(24.dp)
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
                                else -> Color.White.copy(alpha = 0.34f)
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
    onKeyClick: (String) -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        EXECUTIVE_KEYPAD_ROWS.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                row.forEach { spec ->
                    ExecutiveKeypadButton(
                        spec = spec,
                        accentColor = accentColor,
                        onKeyClick = onKeyClick
                    )
                }
            }
        }
    }
}

@Composable
private fun ExecutiveKeypadButton(
    spec: KeypadSpec,
    accentColor: Color,
    onKeyClick: (String) -> Unit
) {
    val isUtility = spec.key == "Clear" || spec.key == "Delete"
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.92f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "key_scale_${spec.key}"
    )

    val containerColor = when {
        isPressed -> accentColor.copy(alpha = 0.26f)
        isUtility -> Color.White.copy(alpha = 0.03f)
        else -> Color.White.copy(alpha = 0.075f)
    }
    val borderBrush = if (isPressed) {
        Brush.verticalGradient(listOf(accentColor.copy(alpha = 0.85f), accentColor.copy(alpha = 0.35f)))
    } else if (isUtility) {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.09f), Color.White.copy(alpha = 0.02f)))
    } else {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.20f), Color.White.copy(alpha = 0.05f)))
    }

    val onPress = remember(spec.key, onKeyClick) { { onKeyClick(spec.key) } }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(68.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(containerColor)
            .border(1.dp, borderBrush, CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = accentColor),
                role = Role.Button,
                onClick = onPress
            )
            .testTag("pin_key_${spec.key.lowercase()}")
    ) {
        when (spec.key) {
            "Delete" -> {
                Icon(
                    imageVector = Icons.Default.Backspace,
                    contentDescription = "Delete",
                    tint = if (isPressed) ExecutiveLoginPalette.CrispWhite else ExecutiveLoginPalette.SlateLight,
                    modifier = Modifier.size(21.dp)
                )
            }
            "Clear" -> {
                Text(
                    text = "Clear",
                    fontFamily = BrandBodyFontFamily,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isPressed) ExecutiveLoginPalette.CrispWhite else ExecutiveLoginPalette.SlateMuted
                )
            }
            else -> {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = spec.key,
                        fontFamily = BrandDisplayFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 25.sp,
                        lineHeight = 27.sp,
                        color = ExecutiveLoginPalette.CrispWhite
                    )
                    if (spec.letters.isNotEmpty()) {
                        Text(
                            text = spec.letters,
                            fontFamily = BrandBodyFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 8.5.sp,
                            lineHeight = 10.sp,
                            letterSpacing = 1.4.sp,
                            color = if (isPressed) accentColor else ExecutiveLoginPalette.SlateDim
                        )
                    }
                }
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
            .padding(top = 6.dp, bottom = 4.dp),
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
