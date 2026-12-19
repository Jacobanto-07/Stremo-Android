package com.example.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.designsystem.components.SectionHeader
import com.example.designsystem.components.StatusPill
import com.example.designsystem.components.StremoActionButton
import com.example.designsystem.components.StremoFocusCard
import com.example.designsystem.theme.StremoColors
import com.example.designsystem.theme.StremoTheme
import com.example.platform.StremoCrashHandler

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
  viewModel: SettingsViewModel = hiltViewModel(),
) {
  val settings by viewModel.settingsState.collectAsStateWithLifecycle()
  val device = StremoTheme.device
  val horizontalPadding = device.horizontalSafePadding
  val context = LocalContext.current
  var lastCrash by remember(context) { mutableStateOf(StremoCrashHandler.readLastCrash(context)) }
  val isTmdbConfigured = remember {
    com.example.data.di.NetworkModule.isTmdbKeyConfigured(BuildConfig.TMDB_API_KEY)
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize().focusGroup().focusRestorer().testTag("settings_screen_list"),
    contentPadding =
      PaddingValues(
        start = horizontalPadding,
        end = horizontalPadding,
        top = if (device.useTvTenFootSizing) device.verticalSafePadding else 14.dp,
        bottom = 28.dp,
      ),
    verticalArrangement = Arrangement.spacedBy(18.dp),
  ) {
    item(key = "settings_header") {
      SectionHeader(
        title = "Settings",
        subtitle = "STREMO branding, TV adaptation, and Media3 streaming preferences",
      )
    }

    item(key = "settings_toggles") {
      Column(
        modifier = Modifier.fillMaxWidth().widthIn(max = 880.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        SettingsToggleCard(
          title = "TV 10-Foot Layout Preview",
          description =
            "Preview Android TV / Fire TV focus styling, overscan margins, and side navigation rail (side rail displays in landscape, on tablets, and on TVs).",
          checked = settings.previewTvMode,
          onCheckedChange = viewModel::setPreviewTvMode,
          testTag = "setting_preview_tv_mode",
        )

        SettingsToggleCard(
          title = "Show Sample Catalogue Badges",
          description =
            "Displays explicit SAMPLE indicators across Phase 1 placeholder artwork and catalog cards.",
          checked = settings.showSampleBadges,
          onCheckedChange = viewModel::setShowSampleBadges,
          testTag = "setting_sample_badges",
        )

        SettingsToggleCard(
          title = "High-Contrast D-Pad Focus Ring",
          description =
            "Enhances electric-blue & violet focus borders when navigating with a TV remote or hardware keyboard.",
          checked = settings.highContrastFocusRing,
          onCheckedChange = viewModel::setHighContrastFocusRing,
          testTag = "setting_focus_ring",
        )
      }
    }

    item(key = "settings_quality_pref") {
      val qualities =
        listOf("Auto (Up to 4K HDR)", "1080p Full HD", "720p Data Saver")
      Surface(
        shape = RoundedCornerShape(18.dp),
        color = StremoColors.SurfaceNavy,
        border = BorderStroke(1.dp, StremoColors.BorderSubtle),
        modifier = Modifier.fillMaxWidth().widthIn(max = 880.dp),
      ) {
        Column(
          modifier = Modifier.padding(18.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(
            text = "Media3 Streaming Quality Profile",
            style = MaterialTheme.typography.titleMedium,
            color = StremoColors.TextPrimary,
          )
          Text(
            text =
              "Default adaptive bitrate cap for HLS, DASH, and progressive MP4 streams.",
            style = MaterialTheme.typography.bodySmall,
            color = StremoColors.TextSecondary,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            qualities.forEach { quality ->
              val selected = settings.media3PlaceholderQuality == quality
              StremoFocusCard(
                onClick = { viewModel.setMedia3PlaceholderQuality(quality) },
                shape = RoundedCornerShape(999.dp),
                containerColor =
                  if (selected) StremoColors.VioletDeep else StremoColors.MidnightNavy,
                focusedContainerColor =
                  if (selected) StremoColors.Violet else StremoColors.ElevatedNavy,
                unfocusedBorderColor =
                  if (selected) StremoColors.ElectricBlue else StremoColors.BorderSubtle,
              ) {
                Text(
                  text = quality,
                  style = MaterialTheme.typography.labelLarge,
                  color =
                    if (selected) StremoColors.TextPrimary else StremoColors.TextSecondary,
                  modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                )
              }
            }
          }
        }
      }
    }

    item(key = "settings_platform_profile") {
      Surface(
        shape = RoundedCornerShape(18.dp),
        color = StremoColors.SurfaceNavy,
        border = BorderStroke(1.dp, StremoColors.ElectricBlue.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth().widthIn(max = 880.dp),
      ) {
        Column(
          modifier = Modifier.padding(18.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(
            text = "Device & Architecture Profile",
            style = MaterialTheme.typography.titleMedium,
            color = StremoColors.TextPrimary,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            StatusPill(
              text = "Form Factor: ${device.formFactor.displayName}",
              color = StremoColors.ElectricBlue,
              containerColor = StremoColors.MidnightNavy,
            )
            StatusPill(
              text =
                when {
                  device.isHardwareTv -> "Navigation: TV Side Rail"
                  device.useSideNavigation && device.isTvLayout -> "Navigation: TV Preview Side Rail"
                  device.useSideNavigation -> "Navigation: Adaptive Side Rail"
                  device.previewTvMode -> "Navigation: Bottom Bar (TV Rail in Landscape)"
                  else -> "Navigation: Mobile Bottom Bar"
                },
              color = StremoColors.VioletBright,
              containerColor = StremoColors.MidnightNavy,
            )
            StatusPill(
              text = if (device.isLandscape) "Orientation: Landscape" else "Orientation: Portrait",
              color = StremoColors.TextSecondary,
              containerColor = StremoColors.MidnightNavy,
            )
            StatusPill(
              text = if (device.hasTouchscreen) "Touch: Available" else "Touch: D-Pad Remote Only",
              color = StremoColors.StatusActive,
              containerColor = StremoColors.MidnightNavy,
            )
          }
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            StatusPill(
              text = "HTTPS Enforced",
              color = StremoColors.StatusActive,
              containerColor = StremoColors.MidnightNavy,
            )
            StatusPill(
              text = if (isTmdbConfigured) "TMDB Key: Configured" else "TMDB Key: Sample Mode",
              color = if (isTmdbConfigured) StremoColors.StatusActive else StremoColors.ElectricBlue,
              containerColor = StremoColors.MidnightNavy,
            )
            StatusPill(
              text = if (lastCrash == null) "Crash Guard: Healthy" else "Last Crash Recorded",
              color = if (lastCrash == null) StremoColors.StatusActive else StremoColors.StatusError,
              containerColor = StremoColors.MidnightNavy,
            )
          }
          if (!isTmdbConfigured) {
            Text(
              text = "TMDB_API_KEY is not set. Configure it in AI Studio Secrets for live TMDB discovery; Sample Mode remains active.",
              style = MaterialTheme.typography.bodySmall,
              color = StremoColors.TextSecondary,
              modifier = Modifier.testTag("settings_tmdb_missing_hint"),
            )
          }
          lastCrash?.let { crash ->
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = StremoColors.StatusErrorContainer,
              modifier = Modifier.fillMaxWidth().testTag("settings_last_crash_card"),
            ) {
              Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Text(
                  text = "${crash.exceptionType} (${crash.threadName})",
                  style = MaterialTheme.typography.labelLarge,
                  color = StremoColors.StatusError,
                )
                Text(
                  text = crash.sanitizedMessage,
                  style = MaterialTheme.typography.bodySmall,
                  color = StremoColors.TextSecondary,
                )
                StremoActionButton(
                  onClick = {
                    StremoCrashHandler.clearLastCrash(context)
                    lastCrash = null
                  },
                  isPrimary = false,
                  modifier = Modifier.testTag("settings_clear_crash_button"),
                ) {
                  Text(
                    text = "Clear Diagnostic Note",
                    style = MaterialTheme.typography.labelMedium,
                    color = StremoColors.TextPrimary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                  )
                }
              }
            }
          }
          Text(
            text =
              "STREMO v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}) • Discover. Connect. Stream. • Compose, Material 3, Hilt, Room & Media3 ExoPlayer.",
            style = MaterialTheme.typography.bodySmall,
            color = StremoColors.TextMuted,
            modifier = Modifier.testTag("settings_version_footer"),
          )
        }
      }
    }
  }
}

@Composable
private fun SettingsToggleCard(
  title: String,
  description: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  testTag: String,
) {
  StremoFocusCard(
    onClick = { onCheckedChange(!checked) },
    shape = RoundedCornerShape(16.dp),
    containerColor = StremoColors.SurfaceNavy,
    focusedContainerColor = StremoColors.ElevatedNavy,
    focusScale = 1.015f,
    modifier = Modifier.fillMaxWidth().testTag(testTag),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(
        modifier = Modifier.weight(1f).padding(end = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          color = StremoColors.TextPrimary,
        )
        Text(
          text = description,
          style = MaterialTheme.typography.bodySmall,
          color = StremoColors.TextSecondary,
        )
      }
      Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors =
          SwitchDefaults.colors(
            checkedThumbColor = StremoColors.Obsidian,
            checkedTrackColor = StremoColors.ElectricBlue,
            uncheckedThumbColor = StremoColors.TextSecondary,
            uncheckedTrackColor = StremoColors.ElevatedNavy,
          ),
      )
    }
  }
}
