package com.example.platform

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class StremoPlatformFormFactor(val displayName: String) {
  TV("Android TV / Fire TV"),
  TABLET("Android Tablet"),
  PHONE("Android Smartphone"),
}

@Immutable
data class DeviceAdaptation(
  val formFactor: StremoPlatformFormFactor,
  val widthSizeClass: WindowWidthSizeClass,
  val isHardwareTv: Boolean,
  val isLandscape: Boolean,
  val hasTouchscreen: Boolean,
  val isFireTv: Boolean,
  val previewTvMode: Boolean = false,
) {
  /** True when TV styling/D-pad focus behavior is enabled (hardware TV or user preview toggle). */
  val isTvLayout: Boolean
    get() = isHardwareTv || previewTvMode

  /**
   * True when the viewport is wide enough to support 10-foot TV sizing, overscan margins,
   * and an always-expanded TV side rail (hardware TVs, tablets, and landscape screens).
   */
  val useTvTenFootSizing: Boolean
    get() = isHardwareTv || (previewTvMode && (isLandscape || formFactor == StremoPlatformFormFactor.TABLET))

  /**
   * Preserve the side navigation rail on actual TVs, tablets, and landscape screens.
   * Never force a side rail in narrow portrait mobile mode even if TV Preview is toggled on.
   */
  val useSideNavigation: Boolean
    get() = isHardwareTv || formFactor == StremoPlatformFormFactor.TABLET || isLandscape

  val horizontalSafePadding: Dp
    get() =
      when {
        isHardwareTv -> 48.dp
        useTvTenFootSizing && widthSizeClass == WindowWidthSizeClass.Expanded -> 48.dp
        useTvTenFootSizing -> 24.dp
        formFactor == StremoPlatformFormFactor.TABLET -> 28.dp
        isLandscape -> 20.dp
        else -> 16.dp
      }

  val verticalSafePadding: Dp
    get() =
      when {
        isHardwareTv -> 27.dp
        useTvTenFootSizing && widthSizeClass == WindowWidthSizeClass.Expanded -> 27.dp
        else -> 14.dp
      }

  val gridMinCardWidth: Dp
    get() =
      when {
        useTvTenFootSizing && widthSizeClass == WindowWidthSizeClass.Expanded -> 168.dp
        formFactor == StremoPlatformFormFactor.TABLET -> 158.dp
        else -> 148.dp
      }
}

val LocalDeviceAdaptation =
  staticCompositionLocalOf {
    DeviceAdaptation(
      formFactor = StremoPlatformFormFactor.PHONE,
      widthSizeClass = WindowWidthSizeClass.Compact,
      isHardwareTv = false,
      isLandscape = false,
      hasTouchscreen = true,
      isFireTv = false,
      previewTvMode = false,
    )
  }

object DeviceDetector {
  fun isHardwareTv(context: Context): Boolean {
    val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
    val isTvMode = uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
    val pm = context.packageManager
    val hasLeanback = pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
    val isFireTv = isAmazonFireTv(context)
    return isTvMode || hasLeanback || isFireTv
  }

  fun isAmazonFireTv(context: Context): Boolean {
    val pm = context.packageManager
    return pm.hasSystemFeature("amazon.hardware.fire_tv") ||
      android.os.Build.MANUFACTURER.equals("Amazon", ignoreCase = true) &&
      !pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
  }

  fun hasTouchscreen(context: Context): Boolean {
    return context.packageManager.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
  }
}

@Composable
fun rememberDeviceAdaptation(
  windowSizeClass: WindowSizeClass,
  previewTvMode: Boolean,
): DeviceAdaptation {
  val context = LocalContext.current
  val configuration = LocalConfiguration.current
  val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

  return remember(windowSizeClass, isLandscape, previewTvMode) {
    val isHardwareTv = DeviceDetector.isHardwareTv(context)
    val isFireTv = DeviceDetector.isAmazonFireTv(context)
    val hasTouchscreen = DeviceDetector.hasTouchscreen(context)

    val formFactor =
      when {
        isHardwareTv -> StremoPlatformFormFactor.TV
        windowSizeClass.widthSizeClass == WindowWidthSizeClass.Expanded ->
          StremoPlatformFormFactor.TABLET
        windowSizeClass.widthSizeClass == WindowWidthSizeClass.Medium && !isLandscape ->
          StremoPlatformFormFactor.TABLET
        else -> StremoPlatformFormFactor.PHONE
      }

    DeviceAdaptation(
      formFactor = formFactor,
      widthSizeClass = windowSizeClass.widthSizeClass,
      isHardwareTv = isHardwareTv,
      isLandscape = isLandscape,
      hasTouchscreen = hasTouchscreen,
      isFireTv = isFireTv,
      previewTvMode = previewTvMode,
    )
  }
}
