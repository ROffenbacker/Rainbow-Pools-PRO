package com.example.ui.theme

import android.app.Activity
import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.data.model.CompanyBranding

enum class AppThemeMode(
    val label: String,
    val shortLabel: String,
    val previewAccent: Color
) {
    AUTO("Automatic (System)", "Auto", Color(0xFF0288D1)),
    DARK("Lagoon Dark", "Dark", Color(0xFF4FC3F7)),
    LIGHT("Sunlit Light", "Light", Color(0xFF0288D1)),
    EMERALD_OASIS("Emerald Oasis", "Emerald", Color(0xFF059669)),
    SUNSET_CORAL("Coastal Sunset", "Sunset", Color(0xFFEA580C)),
    OBSIDIAN_CARBON("Obsidian Carbon", "Obsidian", Color(0xFF34D399)),
    DEEP_REEF("Deep Reef", "Reef", Color(0xFF818CF8)),
    SUN_GLARE("Sun Mode (High Contrast)", "Sun Mode", Color(0xFFD97706));

    fun next(): AppThemeMode {
        val list = entries
        return list[(ordinal + 1) % list.size]
    }
}

val LocalIsDarkTheme = compositionLocalOf { false }
val LocalAppThemeMode = compositionLocalOf { AppThemeMode.AUTO }
val LocalCompanyBranding = compositionLocalOf { CompanyBranding() }
val LocalReducedMotion = compositionLocalOf { false }

fun resolveSystemReducedMotion(context: Context): Boolean = runCatching {
    Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f
    ) == 0f
}.getOrDefault(false)

internal fun parseBrandingColorOrNull(hex: String?): Color? {
    val cleaned = hex?.trim().orEmpty()
    if (!Regex("^#([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})$").matches(cleaned)) return null
    return runCatching { Color(android.graphics.Color.parseColor(cleaned)) }.getOrNull()
}

internal fun contrastingOnColor(background: Color): Color =
    if (background.luminance() > 0.45f) Color(0xFF0B1F3A) else Color.White

fun resolveDarkTheme(themeMode: AppThemeMode, systemInDarkTheme: Boolean): Boolean = when (themeMode) {
    AppThemeMode.AUTO -> systemInDarkTheme
    AppThemeMode.DARK,
    AppThemeMode.OBSIDIAN_CARBON,
    AppThemeMode.DEEP_REEF -> true
    AppThemeMode.LIGHT,
    AppThemeMode.EMERALD_OASIS,
    AppThemeMode.SUNSET_CORAL,
    AppThemeMode.SUN_GLARE -> false
}

fun resolveHeaderGradientColors(themeMode: AppThemeMode, isDark: Boolean): List<Color> = when (themeMode) {
    AppThemeMode.SUN_GLARE -> listOf(
        Color(0xFF021A3B),
        Color(0xFF003B73),
        Color(0xFF005AA7)
    )
    AppThemeMode.EMERALD_OASIS -> listOf(
        Color(0xEE064E3B),
        Color(0xCC047857),
        Color(0xAA0D9488)
    )
    AppThemeMode.SUNSET_CORAL -> listOf(
        Color(0xEE7C2D12),
        Color(0xCCC2410C),
        Color(0xAAD97706)
    )
    AppThemeMode.OBSIDIAN_CARBON -> listOf(
        Color(0xF2090D12),
        Color(0xDD111827),
        Color(0xCC065F46)
    )
    AppThemeMode.DEEP_REEF -> listOf(
        Color(0xEE1E1B4B),
        Color(0xCC3730A3),
        Color(0xAA0891B2)
    )
    AppThemeMode.DARK -> listOf(
        Color(0xF5040B18),
        Color(0xEB082044),
        Color(0xD9035388)
    )
    AppThemeMode.LIGHT, AppThemeMode.AUTO -> if (isDark) {
        listOf(
            Color(0xF5040B18),
            Color(0xEB082044),
            Color(0xD9035388)
        )
    } else {
        listOf(
            Color(0xF2061638),
            Color(0xE00A356B),
            Color(0xCC0277BD)
        )
    }
}

fun resolveCardHeroGradientColors(themeMode: AppThemeMode, isDark: Boolean): List<Color> = when (themeMode) {
    AppThemeMode.SUN_GLARE -> listOf(
        Color(0xFF021A3B),
        Color(0xFF003B73),
        Color(0xFF005AA7)
    )
    AppThemeMode.EMERALD_OASIS -> listOf(
        Color(0xFF022C22),
        Color(0xFF047857),
        Color(0xFF0D9488)
    )
    AppThemeMode.SUNSET_CORAL -> listOf(
        Color(0xFF431407),
        Color(0xFFC2410C),
        Color(0xFFD97706)
    )
    AppThemeMode.OBSIDIAN_CARBON -> listOf(
        Color(0xFF090D12),
        Color(0xFF111827),
        Color(0xFF065F46)
    )
    AppThemeMode.DEEP_REEF -> listOf(
        Color(0xFF13113C),
        Color(0xFF3730A3),
        Color(0xFF0891B2)
    )
    AppThemeMode.DARK -> listOf(
        Color(0xFF050E20),
        Color(0xFF092552),
        Color(0xFF0369A1)
    )
    AppThemeMode.LIGHT, AppThemeMode.AUTO -> if (isDark) {
        listOf(
            Color(0xFF050E20),
            Color(0xFF092552),
            Color(0xFF0369A1)
        )
    } else {
        listOf(
            Color(0xFF081B42),
            Color(0xFF0B4182),
            Color(0xFF0284C7)
        )
    }
}

fun resolveCardDarkSurfaceColor(themeMode: AppThemeMode, isDark: Boolean): Color = when (themeMode) {
    AppThemeMode.SUN_GLARE -> Color(0xFF021A3B)
    AppThemeMode.EMERALD_OASIS -> Color(0xFF042F2E)
    AppThemeMode.SUNSET_CORAL -> Color(0xFF3B140A)
    AppThemeMode.OBSIDIAN_CARBON -> Color(0xFF0B0F15)
    AppThemeMode.DEEP_REEF -> Color(0xFF13153A)
    AppThemeMode.DARK -> Color(0xFF081426)
    AppThemeMode.LIGHT, AppThemeMode.AUTO -> if (isDark) Color(0xFF081426) else Color(0xFF0B1F3A)
}

private val DarkColorScheme =
    darkColorScheme(
        primary = PoolPrimaryDark,
        onPrimary = PoolOnPrimaryDark,
        primaryContainer = PoolPrimaryContainerDark,
        onPrimaryContainer = PoolOnPrimaryContainerDark,
        secondary = PoolSecondaryDark,
        onSecondary = PoolOnSecondaryDark,
        secondaryContainer = PoolSecondaryContainerDark,
        onSecondaryContainer = PoolOnSecondaryContainerDark,
        tertiary = Color(0xFF64FFDA),
        onTertiary = Color(0xFF00382E),
        tertiaryContainer = Color(0xFF004D40),
        onTertiaryContainer = Color(0xFFA7FFEB),
        background = PoolBackgroundDark,
        onBackground = PoolOnBackgroundDark,
        surface = PoolSurfaceDark,
        onSurface = PoolOnSurfaceDark,
        surfaceVariant = PoolSurfaceVariantDark,
        onSurfaceVariant = PoolOnSurfaceVariantDark,
        outline = Color(0xFF2B456B),
        outlineVariant = Color(0xFF192C48)
    )

private val LightColorScheme =
    lightColorScheme(
        primary = PoolBluePrimary,
        onPrimary = PoolBlueOnPrimary,
        primaryContainer = PoolBluePrimaryContainer,
        onPrimaryContainer = PoolBlueOnPrimaryContainer,
        secondary = PoolSecondary,
        onSecondary = PoolOnSecondary,
        secondaryContainer = PoolSecondaryContainer,
        onSecondaryContainer = PoolOnSecondaryContainer,
        tertiary = PoolTertiary,
        onTertiary = PoolOnTertiary,
        tertiaryContainer = PoolTertiaryContainer,
        onTertiaryContainer = PoolOnTertiaryContainer,
        background = PoolBackground,
        onBackground = PoolOnBackground,
        surface = PoolSurface,
        onSurface = PoolOnSurface,
        surfaceVariant = PoolSurfaceVariant,
        onSurfaceVariant = PoolOnSurfaceVariant,
        outline = Color(0xFFCBD5E1),
        outlineVariant = Color(0xFFE2E8F0)
    )

private val EmeraldOasisColorScheme =
    lightColorScheme(
        primary = EmeraldPrimary,
        onPrimary = EmeraldOnPrimary,
        primaryContainer = EmeraldPrimaryContainer,
        onPrimaryContainer = EmeraldOnPrimaryContainer,
        secondary = EmeraldSecondary,
        onSecondary = EmeraldOnSecondary,
        secondaryContainer = EmeraldSecondaryContainer,
        onSecondaryContainer = EmeraldOnSecondaryContainer,
        tertiary = Color(0xFF0284C7),
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFE0F2FE),
        onTertiaryContainer = Color(0xFF0C4A6E),
        background = EmeraldBackground,
        onBackground = EmeraldOnSurface,
        surface = EmeraldSurface,
        onSurface = EmeraldOnSurface,
        surfaceVariant = EmeraldSurfaceVariant,
        onSurfaceVariant = EmeraldOnSurfaceVariant,
        outline = Color(0xFF6EE7B7),
        outlineVariant = Color(0xFFA7F3D0)
    )

private val SunsetCoralColorScheme =
    lightColorScheme(
        primary = SunsetPrimary,
        onPrimary = SunsetOnPrimary,
        primaryContainer = SunsetPrimaryContainer,
        onPrimaryContainer = SunsetOnPrimaryContainer,
        secondary = SunsetSecondary,
        onSecondary = SunsetOnSecondary,
        secondaryContainer = SunsetSecondaryContainer,
        onSecondaryContainer = SunsetOnSecondaryContainer,
        tertiary = Color(0xFF0284C7),
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFE0F2FE),
        onTertiaryContainer = Color(0xFF0C4A6E),
        background = SunsetBackground,
        onBackground = SunsetOnSurface,
        surface = SunsetSurface,
        onSurface = SunsetOnSurface,
        surfaceVariant = SunsetSurfaceVariant,
        onSurfaceVariant = SunsetOnSurfaceVariant,
        outline = Color(0xFFFDBA74),
        outlineVariant = Color(0xFFFED7AA)
    )

private val ObsidianCarbonColorScheme =
    darkColorScheme(
        primary = ObsidianPrimary,
        onPrimary = ObsidianOnPrimary,
        primaryContainer = ObsidianPrimaryContainer,
        onPrimaryContainer = ObsidianOnPrimaryContainer,
        secondary = ObsidianSecondary,
        onSecondary = ObsidianOnSecondary,
        secondaryContainer = ObsidianSecondaryContainer,
        onSecondaryContainer = ObsidianOnSecondaryContainer,
        tertiary = Color(0xFFFBBF24),
        onTertiary = Color(0xFF451A03),
        tertiaryContainer = Color(0xFF78350F),
        onTertiaryContainer = Color(0xFFFEF3C7),
        background = ObsidianBackground,
        onBackground = ObsidianOnSurface,
        surface = ObsidianSurface,
        onSurface = ObsidianOnSurface,
        surfaceVariant = ObsidianSurfaceVariant,
        onSurfaceVariant = ObsidianOnSurfaceVariant,
        outline = Color(0xFF334155),
        outlineVariant = Color(0xFF1E293B)
    )

private val DeepReefColorScheme =
    darkColorScheme(
        primary = ReefPrimary,
        onPrimary = ReefOnPrimary,
        primaryContainer = ReefPrimaryContainer,
        onPrimaryContainer = ReefOnPrimaryContainer,
        secondary = ReefSecondary,
        onSecondary = ReefOnSecondary,
        secondaryContainer = ReefSecondaryContainer,
        onSecondaryContainer = ReefOnSecondaryContainer,
        tertiary = Color(0xFFFBBF24),
        onTertiary = Color(0xFF3B1A00),
        tertiaryContainer = Color(0xFF713F12),
        onTertiaryContainer = Color(0xFFFEF9C3),
        background = ReefBackground,
        onBackground = ReefOnSurface,
        surface = ReefSurface,
        onSurface = ReefOnSurface,
        surfaceVariant = ReefSurfaceVariant,
        onSurfaceVariant = ReefOnSurfaceVariant,
        outline = Color(0xFF4338CA),
        outlineVariant = Color(0xFF312E81)
    )

private val SunGlareColorScheme =
    lightColorScheme(
        primary = Color(0xFF00449E),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFD6E8FF),
        onPrimaryContainer = Color(0xFF001B3F),
        secondary = Color(0xFFB45309),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFFEF3C7),
        onSecondaryContainer = Color(0xFF451A03),
        tertiary = Color(0xFF047857),
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFD1FAE5),
        onTertiaryContainer = Color(0xFF022C22),
        background = Color(0xFFFFFFFF),
        onBackground = Color(0xFF050A14),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF050A14),
        surfaceVariant = Color(0xFFEFF3F8),
        onSurfaceVariant = Color(0xFF1E293B),
        outline = Color(0xFF475569),
        outlineVariant = Color(0xFF94A3B8)
    )

@Composable
fun MyApplicationTheme(
    themeMode: AppThemeMode = AppThemeMode.AUTO,
    darkTheme: Boolean = resolveDarkTheme(themeMode, isSystemInDarkTheme()),
    dynamicColor: Boolean = false,
    companyBranding: CompanyBranding? = null,
    reducedMotionOverride: Boolean? = null,
    content: @Composable () -> Unit,
) {
    val resolvedBranding = companyBranding ?: CompanyBranding()
    val context = LocalContext.current
    val reducedMotion = reducedMotionOverride ?: resolveSystemReducedMotion(context)
    val baseColorScheme =
        when {
            themeMode == AppThemeMode.SUN_GLARE -> SunGlareColorScheme
            dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }
            themeMode == AppThemeMode.EMERALD_OASIS -> EmeraldOasisColorScheme
            themeMode == AppThemeMode.SUNSET_CORAL -> SunsetCoralColorScheme
            themeMode == AppThemeMode.OBSIDIAN_CARBON -> ObsidianCarbonColorScheme
            themeMode == AppThemeMode.DEEP_REEF -> DeepReefColorScheme
            darkTheme -> DarkColorScheme
            else -> LightColorScheme
        }

    val colorScheme = if (resolvedBranding.isCustomThemeEnabled) {
        val brandPrimary = parseBrandingColorOrNull(resolvedBranding.primaryColorHex) ?: baseColorScheme.primary
        val brandSecondary = parseBrandingColorOrNull(resolvedBranding.secondaryColorHex) ?: baseColorScheme.secondary
        baseColorScheme.copy(
            primary = brandPrimary,
            onPrimary = contrastingOnColor(brandPrimary),
            secondary = brandSecondary,
            onSecondary = contrastingOnColor(brandSecondary)
        )
    } else {
        baseColorScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context as? Activity ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(activity.window, view)
            // Keep crisp light status bar icons over the deep ocean header in all modes
            controller.isAppearanceLightStatusBars = false
            controller.isAppearanceLightNavigationBars = !darkTheme
            // Keep the bottom system 3-button bar hidden until swiped up so the app fills the bottom edge
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.navigationBars())
        }
    }

    CompositionLocalProvider(
        LocalIsDarkTheme provides darkTheme,
        LocalAppThemeMode provides themeMode,
        LocalCompanyBranding provides resolvedBranding,
        LocalReducedMotion provides reducedMotion
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = AppShapes,
            content = content
        )
    }
}
