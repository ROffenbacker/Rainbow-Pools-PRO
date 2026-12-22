package com.example.ui.components

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalIsDarkTheme

/**
 * Shared Enterprise Design Tokens and reusable Material 3 UI primitives for Project Elevate.
 * Ensures consistent surface borders, semantic status badges, typography hierarchy,
 * and dark/light contrast across admin and field screens.
 */
object ElevateTokens {
    val SpaceXs: Dp = 4.dp
    val SpaceSm: Dp = 8.dp
    val SpaceMd: Dp = 12.dp
    val SpaceLg: Dp = 16.dp
    val SpaceXl: Dp = 20.dp
    val Space2Xl: Dp = 24.dp

    val CardRadius: Dp = 16.dp
    val TileRadius: Dp = 12.dp
    val PillRadius: Dp = 999.dp
    val ChipGap: Dp = 8.dp
    val ChipRowGap: Dp = 8.dp
    val HairlineWidth: Dp = 0.8.dp
    val CardBorderWidth: Dp = 1.dp
}

enum class ElevateStatusTone {
    SUCCESS,
    INFO,
    WARNING,
    CRITICAL,
    NEUTRAL
}

enum class ElevateDataProvenance(
    val label: String,
    val tone: ElevateStatusTone
) {
    MEASURED("Measured", ElevateStatusTone.INFO),
    CALCULATED("Calculated", ElevateStatusTone.NEUTRAL),
    AI_SUGGESTED("AI Suggested", ElevateStatusTone.WARNING)
}

fun <T> elevateTweenSpec(
    reducedMotion: Boolean,
    durationMillis: Int = 220
): FiniteAnimationSpec<T> = if (reducedMotion) snap() else tween(durationMillis = durationMillis)

private data class StatusPalette(
    val container: Color,
    val border: Color,
    val content: Color
)

@Composable
private fun rememberStatusPalette(tone: ElevateStatusTone): StatusPalette {
    val isDark = LocalIsDarkTheme.current
    return when (tone) {
        ElevateStatusTone.SUCCESS -> if (isDark) {
            StatusPalette(
                container = Color(0xFF064E3B).copy(alpha = 0.55f),
                border = Color(0xFF10B981).copy(alpha = 0.48f),
                content = Color(0xFF6EE7B7)
            )
        } else {
            StatusPalette(
                container = Color(0xFFECFDF5),
                border = Color(0xFFA7F3D0),
                content = Color(0xFF065F46)
            )
        }
        ElevateStatusTone.INFO -> if (isDark) {
            StatusPalette(
                container = Color(0xFF0C3B66).copy(alpha = 0.58f),
                border = Color(0xFF38BDF8).copy(alpha = 0.46f),
                content = Color(0xFFBAE6FD)
            )
        } else {
            StatusPalette(
                container = Color(0xFFF0F9FF),
                border = Color(0xFFBAE6FD),
                content = Color(0xFF075985)
            )
        }
        ElevateStatusTone.WARNING -> if (isDark) {
            StatusPalette(
                container = Color(0xFF78350F).copy(alpha = 0.50f),
                border = Color(0xFFF59E0B).copy(alpha = 0.55f),
                content = Color(0xFFFDE68A)
            )
        } else {
            StatusPalette(
                container = Color(0xFFFFFBEB),
                border = Color(0xFFFDE68A),
                content = Color(0xFF92400E)
            )
        }
        ElevateStatusTone.CRITICAL -> if (isDark) {
            StatusPalette(
                container = Color(0xFF7F1D1D).copy(alpha = 0.55f),
                border = Color(0xFFF87171).copy(alpha = 0.55f),
                content = Color(0xFFFECACA)
            )
        } else {
            StatusPalette(
                container = Color(0xFFFEF2F2),
                border = Color(0xFFFECACA),
                content = Color(0xFF991B1B)
            )
        }
        ElevateStatusTone.NEUTRAL -> StatusPalette(
            container = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
            border = MaterialTheme.colorScheme.outlineVariant,
            content = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun ElevateStatusBadge(
    label: String,
    tone: ElevateStatusTone = ElevateStatusTone.NEUTRAL,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier
) {
    val palette = rememberStatusPalette(tone)
    Surface(
        shape = RoundedCornerShape(ElevateTokens.PillRadius),
        color = palette.container,
        border = BorderStroke(ElevateTokens.HairlineWidth, palette.border),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = palette.content,
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = palette.content,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ElevateProvenanceBadge(
    provenance: ElevateDataProvenance,
    labelOverride: String? = null,
    modifier: Modifier = Modifier
) {
    val icon = when (provenance) {
        ElevateDataProvenance.MEASURED -> Icons.Default.Verified
        ElevateDataProvenance.CALCULATED -> Icons.Default.Calculate
        ElevateDataProvenance.AI_SUGGESTED -> Icons.Default.AutoAwesome
    }
    ElevateStatusBadge(
        label = labelOverride ?: provenance.label,
        tone = provenance.tone,
        icon = icon,
        modifier = modifier
    )
}

@Composable
fun ElevateEnterpriseCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f),
    contentPadding: PaddingValues = PaddingValues(ElevateTokens.SpaceLg),
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(ElevateTokens.CardRadius),
        color = containerColor,
        border = BorderStroke(ElevateTokens.CardBorderWidth, borderColor),
        tonalElevation = 1.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(ElevateTokens.SpaceMd),
            content = content
        )
    }
}

@Composable
fun ElevateSectionHeader(
    title: String,
    subtitle: String? = null,
    badgeLabel: String? = null,
    badgeTone: ElevateStatusTone = ElevateStatusTone.INFO,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (!badgeLabel.isNullOrBlank()) {
            Spacer(modifier = Modifier.width(8.dp))
            ElevateStatusBadge(label = badgeLabel, tone = badgeTone)
        }
    }
}

@Composable
fun ElevateKpiTile(
    label: String,
    value: String,
    tone: ElevateStatusTone = ElevateStatusTone.NEUTRAL,
    icon: ImageVector? = null,
    supportingText: String? = null,
    modifier: Modifier = Modifier
) {
    val palette = rememberStatusPalette(tone)
    Surface(
        shape = RoundedCornerShape(ElevateTokens.TileRadius),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        border = BorderStroke(ElevateTokens.HairlineWidth, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = palette.content,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Text(
                    text = label.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        letterSpacing = 0.6.sp
                    ),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!supportingText.isNullOrBlank()) {
                Text(
                    text = supportingText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun ElevateEmptyStateCard(
    icon: ImageVector,
    title: String,
    message: String,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    ElevateEnterpriseCard(
        modifier = modifier,
        contentPadding = PaddingValues(24.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(ElevateTokens.TileRadius),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (!actionLabel.isNullOrBlank() && onActionClick != null) {
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedButton(
                    onClick = onActionClick,
                    shape = RoundedCornerShape(ElevateTokens.TileRadius)
                ) {
                    Text(actionLabel, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
