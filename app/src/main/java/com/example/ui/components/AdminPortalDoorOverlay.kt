package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Engineering
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun AdminPortalDoorOverlay(
    adminName: String,
    isAdmin: Boolean = true,
    truckNumber: String = "",
    onDismissFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accentPrimary = if (isAdmin) Color(0xFFF5BD02) else Color(0xFF00E5FF)
    val accentSoftBg = if (isAdmin) Color(0x33F5BD02) else Color(0x3300E5FF)
    val accentBorder = if (isAdmin) Color(0x99F5BD02) else Color(0x9938BDF8)
    val accentText = if (isAdmin) Color(0xFFFDE68A) else Color(0xFFE0F2FE)
    val badgeTitle = if (isAdmin) "ADMIN PORTAL UNLOCKED" else "FIELD PORTAL UNLOCKED"
    val subtitleText = if (isAdmin) {
        "Opening Executive Dispatch & Command Center..."
    } else {
        val truckPrefix = truckNumber.trim().takeIf { it.isNotEmpty() }?.let { "$it • " } ?: ""
        "${truckPrefix}Loading Daily Route & Service Dispatch..."
    }
    val crestUnlockProgress = remember { Animatable(0f) }
    val seamGlowProgress = remember { Animatable(0f) }
    val doorOpenProgress = remember { Animatable(0f) }
    val backdropFadeProgress = remember { Animatable(1f) }
    val density = LocalDensity.current.density

    LaunchedEffect(Unit) {
        coroutineScope {
            // Phase 1: Center vault seal powers up and unlocks crisply
            launch {
                crestUnlockProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
                )
            }
            launch {
                seamGlowProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 220, easing = LinearEasing)
                )
            }
        }
        delay(60)
        // Phase 2: Executive portal doors swing open in 3D revealing live workspace
        doorOpenProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing)
        )
        // Phase 3: Ambient veil dissolves smoothly
        backdropFadeProgress.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 140, easing = LinearEasing)
        )
        onDismissFinished()
    }

    val openFraction = doorOpenProgress.value
    val unlockFraction = crestUnlockProgress.value
    val veilAlpha = backdropFadeProgress.value
    val crestAlpha = ((1f - openFraction * 2.2f).coerceIn(0f, 1f)) * veilAlpha

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .alpha(veilAlpha)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismissFinished
            )
            .testTag("admin_portal_door_overlay")
    ) {
        val halfWidthPx = with(LocalDensity.current) { (maxWidth / 2f).toPx() }

        // Soft cyan radiant portal bloom behind the opening doors
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .alpha((seamGlowProgress.value * (1f - openFraction * 0.65f)).coerceIn(0f, 1f))
        ) {
            val center = Offset(size.width / 2f, size.height / 2f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0x8838BDF8),
                        Color(0x330284C7),
                        Color.Transparent
                    ),
                    center = center,
                    radius = size.maxDimension * (0.28f + openFraction * 0.45f)
                ),
                radius = size.maxDimension * 0.72f,
                center = center
            )
        }

        Row(modifier = Modifier.fillMaxSize()) {
            // LEFT PORTAL DOOR
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .graphicsLayer {
                        cameraDistance = 14f * density
                        transformOrigin = TransformOrigin(0f, 0.5f)
                        rotationY = 86f * openFraction
                        translationX = -halfWidthPx * 0.24f * openFraction
                        alpha = (1f - openFraction * 0.45f).coerceIn(0f, 1f)
                    }
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xFF030B1D),
                                Color(0xFF081B40),
                                Color(0xFF0C2B62)
                            )
                        )
                    )
            ) {
                PortalDoorDetailCanvas(isLeftDoor = true, glowIntensity = seamGlowProgress.value)
                // Glowing cyan seam strip along inner edge
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .width(3.dp)
                        .fillMaxHeight()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0x4438BDF8),
                                    Color(0xFF38BDF8),
                                    Color(0xFFF5BD02),
                                    Color(0xFF38BDF8),
                                    Color(0x4438BDF8)
                                )
                            )
                        )
                )
            }

            // RIGHT PORTAL DOOR
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .graphicsLayer {
                        cameraDistance = 14f * density
                        transformOrigin = TransformOrigin(1f, 0.5f)
                        rotationY = -86f * openFraction
                        translationX = halfWidthPx * 0.24f * openFraction
                        alpha = (1f - openFraction * 0.45f).coerceIn(0f, 1f)
                    }
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xFF0C2B62),
                                Color(0xFF081B40),
                                Color(0xFF030B1D)
                            )
                        )
                    )
            ) {
                PortalDoorDetailCanvas(isLeftDoor = false, glowIntensity = seamGlowProgress.value)
                // Glowing cyan seam strip along inner edge
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .width(3.dp)
                        .fillMaxHeight()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0x4438BDF8),
                                    Color(0xFF38BDF8),
                                    Color(0xFFF5BD02),
                                    Color(0xFF38BDF8),
                                    Color(0x4438BDF8)
                                )
                            )
                        )
                )
            }
        }

        // CENTER VAULT SEAL & CLEARANCE BADGE
        if (crestAlpha > 0.02f) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp)
                    .graphicsLayer {
                        alpha = crestAlpha
                        val scale = 0.88f + (0.18f * unlockFraction) + (0.25f * openFraction)
                        scaleX = scale
                        scaleY = scale
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(144.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val radius = size.minDimension / 2f
                        drawCircle(
                            color = Color(0xFF38BDF8).copy(alpha = 0.25f + 0.45f * unlockFraction),
                            radius = radius - 4.dp.toPx(),
                            style = Stroke(width = 3.dp.toPx())
                        )
                        drawArc(
                            color = Color(0xFFF5BD02),
                            startAngle = -90f + (180f * unlockFraction),
                            sweepAngle = 140f,
                            useCenter = false,
                            style = Stroke(width = 4.dp.toPx())
                        )
                        drawArc(
                            color = Color(0xFF38BDF8),
                            startAngle = 90f - (180f * unlockFraction),
                            sweepAngle = 140f,
                            useCenter = false,
                            style = Stroke(width = 4.dp.toPx())
                        )
                    }

                    Image(
                        painter = painterResource(id = R.drawable.rainbow_pools_brand_logo_1794217019344),
                        contentDescription = if (isAdmin) "Rainbow Pools Admin Crest" else "Rainbow Pools Field Crest",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(96.dp)
                            .clip(CircleShape)
                            .border(2.5.dp, accentPrimary, CircleShape)
                    )

                    Surface(
                        shape = CircleShape,
                        color = accentPrimary,
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp)
                            .size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.LockOpen,
                                contentDescription = badgeTitle,
                                tint = Color(0xFF071739),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = accentSoftBg,
                    border = BorderStroke(1.dp, accentBorder)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = if (isAdmin) Icons.Default.AdminPanelSettings else Icons.Default.Engineering,
                            contentDescription = null,
                            tint = accentText,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = badgeTitle,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                letterSpacing = 1.2.sp
                            ),
                            fontWeight = FontWeight.Black,
                            color = accentText
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "Welcome back, $adminName",
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp),
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFBAE6FD),
                    textAlign = TextAlign.Center
                )
            }
        }

        // Subtle tap-to-enter footer pill
        if (veilAlpha > 0.2f) {
            Surface(
                onClick = onDismissFinished,
                shape = RoundedCornerShape(999.dp),
                color = Color(0xAA071739),
                border = BorderStroke(1.dp, Color(0x5538BDF8)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp)
                    .height(48.dp)
                    .testTag("admin_portal_door_skip_btn")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 18.dp)
                ) {
                    Text(
                        text = "Entering Portal • Tap to Skip",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFBAE6FD)
                    )
                }
            }
        }
    }
}

@Composable
private fun PortalDoorDetailCanvas(
    isLeftDoor: Boolean,
    glowIntensity: Float
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val gridAlpha = 0.08f + 0.06f * glowIntensity
        val panelColor = Color(0xFF38BDF8).copy(alpha = gridAlpha)
        val goldColor = Color(0xFFF5BD02).copy(alpha = 0.25f + 0.3f * glowIntensity)

        // Recessed futuristic vault framing ribs
        val insetX = size.width * 0.14f
        val topY = size.height * 0.16f
        val botY = size.height * 0.84f

        drawLine(
            color = panelColor,
            start = Offset(insetX, topY),
            end = Offset(size.width - insetX, topY),
            strokeWidth = 2.dp.toPx()
        )
        drawLine(
            color = panelColor,
            start = Offset(insetX, botY),
            end = Offset(size.width - insetX, botY),
            strokeWidth = 2.dp.toPx()
        )

        val latchX = if (isLeftDoor) size.width - 18.dp.toPx() else 18.dp.toPx()
        for (i in 1..4) {
            val y = size.height * (0.2f * i)
            drawCircle(
                color = goldColor,
                radius = 4.dp.toPx(),
                center = Offset(latchX, y)
            )
            drawLine(
                color = panelColor,
                start = Offset(if (isLeftDoor) insetX else latchX, y),
                end = Offset(if (isLeftDoor) latchX else size.width - insetX, y),
                strokeWidth = 1.dp.toPx()
            )
        }
    }
}
