package com.example.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import com.example.platform.DeviceAdaptation
import com.example.platform.LocalDeviceAdaptation

private val StremoDarkColorScheme =
  darkColorScheme(
    primary = StremoColors.Violet,
    onPrimary = StremoColors.TextPrimary,
    primaryContainer = StremoColors.VioletDeep,
    onPrimaryContainer = StremoColors.TextPrimary,
    secondary = StremoColors.ElectricBlue,
    onSecondary = StremoColors.Obsidian,
    secondaryContainer = StremoColors.ElectricBlueDeep,
    onSecondaryContainer = StremoColors.TextPrimary,
    tertiary = StremoColors.CyanGlow,
    onTertiary = StremoColors.Obsidian,
    background = StremoColors.Obsidian,
    onBackground = StremoColors.TextPrimary,
    surface = StremoColors.MidnightNavy,
    onSurface = StremoColors.TextPrimary,
    surfaceVariant = StremoColors.SurfaceNavy,
    onSurfaceVariant = StremoColors.TextSecondary,
    surfaceContainerLowest = StremoColors.Obsidian,
    surfaceContainerLow = StremoColors.MidnightNavy,
    surfaceContainer = StremoColors.SurfaceNavy,
    surfaceContainerHigh = StremoColors.ElevatedNavy,
    surfaceContainerHighest = StremoColors.HighestNavy,
    outline = StremoColors.BorderSubtle,
    outlineVariant = StremoColors.BorderBright,
    error = StremoColors.StatusError,
    onError = StremoColors.Obsidian,
    errorContainer = StremoColors.StatusErrorContainer,
    onErrorContainer = StremoColors.StatusError,
  )

val LocalStremoTokens = staticCompositionLocalOf { createDesignTokens(isTvLayout = false) }

object StremoTheme {
  val tokens: StremoDesignTokens
    @Composable
    @ReadOnlyComposable
    get() = LocalStremoTokens.current

  val device: DeviceAdaptation
    @Composable
    @ReadOnlyComposable
    get() = LocalDeviceAdaptation.current
}

@Composable
fun StremoTheme(
  deviceAdaptation: DeviceAdaptation = LocalDeviceAdaptation.current,
  content: @Composable () -> Unit,
) {
  val tokens = createDesignTokens(isTvLayout = deviceAdaptation.useTvTenFootSizing)
  val typography = createStremoTypography(isTvLayout = deviceAdaptation.useTvTenFootSizing)

  CompositionLocalProvider(
    LocalDeviceAdaptation provides deviceAdaptation,
    LocalStremoTokens provides tokens,
  ) {
    MaterialTheme(
      colorScheme = StremoDarkColorScheme,
      typography = typography,
      shapes = StremoShapes,
      content = content,
    )
  }
}
