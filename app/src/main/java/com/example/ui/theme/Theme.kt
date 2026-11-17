package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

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
    tertiary = PoolTertiary,
    onTertiary = PoolOnTertiary,
    background = PoolBackgroundDark,
    onBackground = PoolOnBackgroundDark,
    surface = PoolSurfaceDark,
    onSurface = PoolOnSurfaceDark,
    surfaceVariant = PoolSurfaceVariantDark,
    onSurfaceVariant = PoolOnSurfaceVariantDark,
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
    background = PoolBackground,
    onBackground = PoolOnBackground,
    surface = PoolSurface,
    onSurface = PoolOnSurface,
    surfaceVariant = PoolSurfaceVariant,
    onSurfaceVariant = PoolOnSurfaceVariant,
  )

@Composable
fun MyApplicationTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  dynamicColor: Boolean = false,
  content: @Composable () -> Unit,
) {
  val colorScheme =
    when {
      dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
        val context = LocalContext.current
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
      }
      darkTheme -> DarkColorScheme
      else -> LightColorScheme
    }

  MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
}
