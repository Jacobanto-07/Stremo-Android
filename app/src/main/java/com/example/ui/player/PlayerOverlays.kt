package com.example.ui.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.designsystem.components.StatusPill
import com.example.designsystem.components.StremoActionButton
import com.example.designsystem.components.StremoFocusCard
import com.example.designsystem.theme.StremoColors
import com.example.domain.model.AuthorizedPlaybackSource
import com.example.domain.model.PlaybackTrackOption
import com.example.domain.model.SeriesEpisode
import com.example.domain.model.SourceAvailabilityStatus

@Composable
fun BufferingAndErrorOverlay(
  isResolvingSources: Boolean,
  isBuffering: Boolean,
  errorTitle: String?,
  errorMessage: String?,
  onRetry: () -> Unit,
  onOpenSources: () -> Unit,
  modifier: Modifier = Modifier,
) {
  if (errorMessage != null) {
    Box(
      modifier = modifier.fillMaxSize().background(StremoColors.Obsidian.copy(alpha = 0.72f)),
      contentAlignment = Alignment.Center,
    ) {
      Surface(
        shape = RoundedCornerShape(20.dp),
        color = StremoColors.SurfaceNavy,
        border = BorderStroke(1.dp, StremoColors.StatusError.copy(alpha = 0.65f)),
        modifier = Modifier.widthIn(max = 520.dp).padding(20.dp).testTag("player_error_overlay"),
      ) {
        Column(
          modifier = Modifier.padding(22.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.ErrorOutline,
              contentDescription = null,
              tint = StremoColors.StatusError,
              modifier = Modifier.size(26.dp),
            )
            Text(
              text = errorTitle ?: "Playback Error",
              style = MaterialTheme.typography.titleLarge,
              color = StremoColors.TextPrimary,
            )
          }
          Text(
            text = errorMessage,
            style = MaterialTheme.typography.bodyMedium,
            color = StremoColors.TextSecondary,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StremoActionButton(
              onClick = onRetry,
              isPrimary = true,
              modifier = Modifier.testTag("player_retry_button"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  imageVector = Icons.Rounded.Refresh,
                  contentDescription = null,
                  tint = StremoColors.TextPrimary,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = "Retry Stream",
                  style = MaterialTheme.typography.labelLarge,
                  color = StremoColors.TextPrimary,
                )
              }
            }
            StremoActionButton(
              onClick = onOpenSources,
              isPrimary = false,
              modifier = Modifier.testTag("player_error_sources_button"),
            ) {
              Text(
                text = "Switch Source",
                style = MaterialTheme.typography.labelLarge,
                color = StremoColors.ElectricBlue,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
              )
            }
          }
        }
      }
    }
  } else if (isResolvingSources || isBuffering) {
    Box(
      modifier = modifier.fillMaxSize(),
      contentAlignment = Alignment.Center,
    ) {
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = StremoColors.Obsidian.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, StremoColors.BorderSubtle),
        modifier = Modifier.testTag("player_buffering_indicator"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          CircularProgressIndicator(
            color = StremoColors.ElectricBlue,
            strokeWidth = 2.5.dp,
            modifier = Modifier.size(22.dp),
          )
          Text(
            text = if (isResolvingSources) "Resolving authorized sources…" else "Buffering stream…",
            style = MaterialTheme.typography.labelLarge,
            color = StremoColors.TextPrimary,
          )
        }
      }
    }
  }
}

@Composable
fun UpNextEpisodeOverlay(
  nextEpisode: SeriesEpisode,
  onPlayNext: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(18.dp),
    color = StremoColors.SurfaceNavy.copy(alpha = 0.96f),
    border = BorderStroke(1.dp, StremoColors.ElectricBlue.copy(alpha = 0.75f)),
    modifier = modifier.widthIn(max = 380.dp).testTag("player_up_next_overlay"),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.SkipNext,
          contentDescription = null,
          tint = StremoColors.ElectricBlue,
        )
        Text(
          text = "Up Next • ${nextEpisode.formattedCode}",
          style = MaterialTheme.typography.labelLarge,
          color = StremoColors.ElectricBlue,
        )
      }
      Text(
        text = nextEpisode.name,
        style = MaterialTheme.typography.titleMedium,
        color = StremoColors.TextPrimary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StremoActionButton(
          onClick = onPlayNext,
          isPrimary = true,
          modifier = Modifier.testTag("player_up_next_play_button"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Rounded.PlayArrow,
              contentDescription = null,
              tint = StremoColors.TextPrimary,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = "Play Next",
              style = MaterialTheme.typography.labelLarge,
              color = StremoColors.TextPrimary,
            )
          }
        }
        StremoActionButton(
          onClick = onDismiss,
          isPrimary = false,
          modifier = Modifier.testTag("player_up_next_dismiss"),
        ) {
          Text(
            text = "Dismiss",
            style = MaterialTheme.typography.labelLarge,
            color = StremoColors.TextSecondary,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlayerSettingsDrawer(
  uiState: PlayerUiState,
  onClose: () -> Unit,
  onSelectAudio: (PlaybackTrackOption) -> Unit,
  onSelectSubtitle: (PlaybackTrackOption?) -> Unit,
  onLoadExternalSubtitle: (String, String, String) -> Unit,
  onSelectQuality: (PlaybackTrackOption?) -> Unit,
  onSelectSource: (AuthorizedPlaybackSource) -> Unit,
  onLaunchAuthorizedUrl: (String, String?) -> Unit,
  onRefreshSources: () -> Unit = {},
  onOpenPlugins: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val panel = uiState.activePanel
  if (panel == PlayerPanel.NONE) return

  val drawerFocusRequester = remember { FocusRequester() }
  LaunchedEffect(panel) {
    runCatching { drawerFocusRequester.requestFocus() }
  }

  val panelTitle =
    when (panel) {
      PlayerPanel.AUDIO -> "Audio Tracks"
      PlayerPanel.SUBTITLES -> "Subtitles & Captions"
      PlayerPanel.QUALITY -> "Playback Quality"
      PlayerPanel.SOURCES -> "Authorized Stream Sources"
      PlayerPanel.NONE -> ""
    }
  val panelIcon =
    when (panel) {
      PlayerPanel.AUDIO -> Icons.Rounded.Audiotrack
      PlayerPanel.SUBTITLES -> Icons.Rounded.ClosedCaption
      PlayerPanel.QUALITY -> Icons.Rounded.HighQuality
      PlayerPanel.SOURCES -> Icons.Rounded.Link
      PlayerPanel.NONE -> Icons.Rounded.Extension
    }

  Box(
    modifier = modifier.fillMaxSize().background(StremoColors.Obsidian.copy(alpha = 0.6f)),
    contentAlignment = Alignment.CenterEnd,
  ) {
    Surface(
      shape = RoundedCornerShape(topStart = 22.dp, bottomStart = 22.dp),
      color = StremoColors.MidnightNavy,
      border = BorderStroke(1.dp, StremoColors.BorderBright.copy(alpha = 0.55f)),
      modifier =
        Modifier.fillMaxHeight()
          .widthIn(min = 280.dp, max = 440.dp)
          .fillMaxWidth(0.9f)
          .focusGroup()
          .focusRestorer()
          .testTag("player_drawer_${panel.name.lowercase()}"),
    ) {
      Column(
        modifier = Modifier.fillMaxSize().padding(18.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
          ) {
            Icon(
              imageVector = panelIcon,
              contentDescription = null,
              tint = StremoColors.ElectricBlue,
            )
            Text(
              text = panelTitle,
              style = MaterialTheme.typography.titleLarge,
              color = StremoColors.TextPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          IconButton(
            onClick = onClose,
            modifier = Modifier.focusRequester(drawerFocusRequester).testTag("player_drawer_close"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = "Close panel",
              tint = StremoColors.TextPrimary,
            )
          }
        }

        when (panel) {
          PlayerPanel.AUDIO -> {
            if (uiState.snapshot.audioTracks.isEmpty()) {
              Text(
                text = "No alternate audio tracks reported for the active stream.",
                style = MaterialTheme.typography.bodyMedium,
                color = StremoColors.TextSecondary,
              )
            } else {
              uiState.snapshot.audioTracks.forEach { track ->
                TrackChoiceCard(
                  title = track.label,
                  subtitle = track.detail,
                  selected = track.isSelected,
                  onClick = { onSelectAudio(track) },
                  testTag = "audio_track_${track.id}",
                )
              }
            }
          }

          PlayerPanel.SUBTITLES -> {
            TrackChoiceCard(
              title = "Subtitles Off",
              subtitle = "Disable closed captions and subtitle overlays",
              selected = uiState.snapshot.subtitlesDisabled || uiState.snapshot.subtitleTracks.none { it.isSelected },
              onClick = { onSelectSubtitle(null) },
              testTag = "subtitle_track_off",
            )

            uiState.snapshot.subtitleTracks.forEach { track ->
              TrackChoiceCard(
                title = track.label,
                subtitle = track.detail,
                selected = track.isSelected && !uiState.snapshot.subtitlesDisabled,
                onClick = { onSelectSubtitle(track) },
                testTag = "subtitle_track_${track.id}",
              )
            }

            var subUrl by remember { mutableStateOf("") }
            var subLang by remember { mutableStateOf("en") }
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = StremoColors.SurfaceNavy,
              border = BorderStroke(1.dp, StremoColors.BorderSubtle),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Subtitles,
                    contentDescription = null,
                    tint = StremoColors.ElectricBlue,
                    modifier = Modifier.size(18.dp),
                  )
                  Text(
                    text = "Load Authorized Subtitle Track",
                    style = MaterialTheme.typography.titleSmall,
                    color = StremoColors.TextPrimary,
                  )
                }
                OutlinedTextField(
                  value = subUrl,
                  onValueChange = { subUrl = it },
                  label = { Text("HTTPS Subtitle URL (.vtt / .srt / .ttml)") },
                  placeholder = { Text("https://.../captions.vtt") },
                  singleLine = true,
                  colors = playerTextFieldColors(),
                  modifier = Modifier.fillMaxWidth().testTag("player_subtitle_url_input"),
                )
                OutlinedTextField(
                  value = subLang,
                  onValueChange = { subLang = it },
                  label = { Text("Language Code") },
                  placeholder = { Text("en") },
                  singleLine = true,
                  colors = playerTextFieldColors(),
                  modifier = Modifier.fillMaxWidth().testTag("player_subtitle_lang_input"),
                )
                if (!uiState.subtitleInputError.isNullOrBlank()) {
                  Text(
                    text = uiState.subtitleInputError,
                    style = MaterialTheme.typography.labelSmall,
                    color = StremoColors.StatusError,
                  )
                }
                StremoActionButton(
                  onClick = { onLoadExternalSubtitle(subUrl, "Loaded ($subLang)", subLang) },
                  isPrimary = true,
                  enabled = subUrl.isNotBlank(),
                  modifier = Modifier.testTag("player_load_subtitle_button"),
                ) {
                  Text(
                    text = "Load Subtitles",
                    style = MaterialTheme.typography.labelLarge,
                    color = StremoColors.TextPrimary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                  )
                }
              }
            }
          }

          PlayerPanel.QUALITY -> {
            val isAuto = uiState.snapshot.selectedQualityLabel.startsWith("Auto")
            TrackChoiceCard(
              title = "Auto (Adaptive ABR)",
              subtitle = "Automatically adjusts bitrate for HLS & DASH streams",
              selected = isAuto,
              onClick = { onSelectQuality(null) },
              testTag = "quality_auto",
            )
            if (uiState.snapshot.videoQualities.isEmpty()) {
              Text(
                text = "Adaptive resolution tiers appear once an HLS or DASH multivariant stream prepares.",
                style = MaterialTheme.typography.bodySmall,
                color = StremoColors.TextMuted,
              )
            } else {
              uiState.snapshot.videoQualities.forEach { quality ->
                TrackChoiceCard(
                  title = quality.label,
                  subtitle = quality.detail,
                  selected = quality.isSelected && !isAuto,
                  onClick = { onSelectQuality(quality) },
                  testTag = "quality_${quality.id}",
                )
              }
            }
          }

          PlayerPanel.SOURCES -> {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "Plugin-Provided Sources (${uiState.availableSources.size})",
                style = MaterialTheme.typography.titleSmall,
                color = StremoColors.TextPrimary,
              )
              StremoActionButton(
                onClick = onRefreshSources,
                isPrimary = false,
                enabled = !uiState.isRefreshingSources,
                modifier = Modifier.testTag("player_refresh_sources_button"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Refresh sources",
                    tint = StremoColors.ElectricBlue,
                    modifier = Modifier.size(15.dp),
                  )
                  Spacer(modifier = Modifier.width(4.dp))
                  Text(
                    text = if (uiState.isRefreshingSources) "Checking…" else "Refresh",
                    style = MaterialTheme.typography.labelSmall,
                    color = StremoColors.ElectricBlue,
                  )
                }
              }
            }
            if (uiState.availableSources.isNotEmpty()) {
              uiState.availableSources.forEach { source ->
                val candidate = uiState.sourceStatusByUrl[source.streamUrl]
                val statusLabel =
                  candidate?.let {
                    val lat = it.latencyMs?.let { ms -> " ${ms}ms" }.orEmpty()
                    "${it.availabilityStatus.label}$lat"
                  }
                val subtitleLine =
                  listOfNotNull(
                    source.pluginName,
                    source.format.displayName,
                    source.qualityLabel,
                    statusLabel,
                  ).joinToString(" • ")
                TrackChoiceCard(
                  title = source.label,
                  subtitle = subtitleLine,
                  selected = uiState.activeSource?.streamUrl == source.streamUrl,
                  onClick = { onSelectSource(source) },
                  testTag = "source_option_${source.id}",
                )
              }
            } else {
              val primaryDiag = uiState.resolverDiagnostics.firstOrNull()
              val isAuthDiag =
                uiState.resolverDiagnostics.any {
                  it.contains("401") || it.contains("403") || it.contains("Authorization", ignoreCase = true)
                }
              Surface(
                shape = RoundedCornerShape(14.dp),
                color =
                  if (isAuthDiag) StremoColors.StatusErrorContainer
                  else StremoColors.SurfaceNavy,
                border =
                  BorderStroke(
                    1.dp,
                    if (isAuthDiag) StremoColors.StatusError.copy(alpha = 0.5f)
                    else StremoColors.StatusWarning.copy(alpha = 0.4f),
                  ),
                modifier = Modifier.fillMaxWidth().testTag("player_no_sources_notice"),
              ) {
                Column(
                  modifier = Modifier.padding(14.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Text(
                    text =
                      if (isAuthDiag) "Provider Authorization Failed"
                      else "No Active Provider Stream Configured",
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isAuthDiag) StremoColors.StatusError else StremoColors.StatusWarning,
                  )
                  Text(
                    text =
                      primaryDiag
                        ?: if (uiState.activeProviderPlugins.isEmpty()) {
                          "Install and enable an authorized provider plugin (such as Media3 Playback Adapter) or enter an authorized HTTPS HLS/DASH/MP4 stream URL below."
                        } else {
                          "Active plugins (${uiState.activeProviderPlugins.joinToString { it.name }}) returned 0 playable stream URLs for this title. TMDB metadata is never used as playback streams."
                        },
                    style = MaterialTheme.typography.bodySmall,
                    color = StremoColors.TextSecondary,
                  )
                  if (uiState.resolverDiagnostics.size > 1) {
                    uiState.resolverDiagnostics.drop(1).take(3).forEach { extra ->
                      Text(
                        text = "• $extra",
                        style = MaterialTheme.typography.labelSmall,
                        color = StremoColors.TextMuted,
                      )
                    }
                  }
                  StremoActionButton(
                    onClick = onOpenPlugins,
                    isPrimary = false,
                    modifier = Modifier.testTag("player_open_plugins_button"),
                  ) {
                    Text(
                      text = "Open Plugin Manager",
                      style = MaterialTheme.typography.labelLarge,
                      color = StremoColors.ElectricBlue,
                      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                  }
                }
              }
            }

            var customStreamUrl by remember { mutableStateOf("") }
            var customSubtitleUrl by remember { mutableStateOf("") }

            Surface(
              shape = RoundedCornerShape(14.dp),
              color = StremoColors.SurfaceNavy,
              border = BorderStroke(1.dp, StremoColors.ElectricBlue.copy(alpha = 0.45f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Text(
                  text = "Launch Authorized Stream URL",
                  style = MaterialTheme.typography.titleSmall,
                  color = StremoColors.TextPrimary,
                )
                Text(
                  text = "Supports authorized HTTPS HLS (.m3u8), DASH (.mpd), and progressive MP4.",
                  style = MaterialTheme.typography.bodySmall,
                  color = StremoColors.TextMuted,
                )
                OutlinedTextField(
                  value = customStreamUrl,
                  onValueChange = { customStreamUrl = it },
                  label = { Text("Authorized HTTPS Stream URL") },
                  placeholder = { Text("https://.../playlist.m3u8") },
                  singleLine = true,
                  colors = playerTextFieldColors(),
                  modifier = Modifier.fillMaxWidth().testTag("player_custom_stream_input"),
                )
                OutlinedTextField(
                  value = customSubtitleUrl,
                  onValueChange = { customSubtitleUrl = it },
                  label = { Text("Optional Subtitle URL (.vtt / .srt)") },
                  placeholder = { Text("https://.../subtitles.vtt") },
                  singleLine = true,
                  colors = playerTextFieldColors(),
                  modifier = Modifier.fillMaxWidth().testTag("player_custom_sub_input"),
                )
                if (!uiState.sourceInputError.isNullOrBlank()) {
                  Text(
                    text = uiState.sourceInputError,
                    style = MaterialTheme.typography.labelSmall,
                    color = StremoColors.StatusError,
                    modifier = Modifier.testTag("player_source_input_error"),
                  )
                }
                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  StatusPill(text = "HLS", color = StremoColors.ElectricBlue, containerColor = StremoColors.MidnightNavy)
                  StatusPill(text = "DASH", color = StremoColors.VioletBright, containerColor = StremoColors.MidnightNavy)
                  StatusPill(text = "MP4", color = StremoColors.StatusActive, containerColor = StremoColors.MidnightNavy)
                }
                StremoActionButton(
                  onClick = {
                    onLaunchAuthorizedUrl(
                      customStreamUrl,
                      customSubtitleUrl.takeIf { it.isNotBlank() },
                    )
                  },
                  isPrimary = true,
                  enabled = customStreamUrl.isNotBlank(),
                  modifier = Modifier.testTag("player_launch_custom_url_button"),
                ) {
                  Text(
                    text = "Play Authorized Stream",
                    style = MaterialTheme.typography.labelLarge,
                    color = StremoColors.TextPrimary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                  )
                }
              }
            }
          }

          PlayerPanel.NONE -> Unit
        }
      }
    }
  }
}

@Composable
private fun TrackChoiceCard(
  title: String,
  subtitle: String,
  selected: Boolean,
  onClick: () -> Unit,
  testTag: String,
) {
  StremoFocusCard(
    onClick = onClick,
    shape = RoundedCornerShape(14.dp),
    containerColor = if (selected) StremoColors.VioletDeep else StremoColors.SurfaceNavy,
    focusedContainerColor = if (selected) StremoColors.Violet else StremoColors.ElevatedNavy,
    unfocusedBorderColor = if (selected) StremoColors.ElectricBlue else StremoColors.BorderSubtle,
    modifier = Modifier.fillMaxWidth().testTag(testTag),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(
        modifier = Modifier.weight(1f).padding(end = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
          color = StremoColors.TextPrimary,
        )
        if (subtitle.isNotBlank()) {
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = StremoColors.TextSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      if (selected) {
        Icon(
          imageVector = Icons.Rounded.CheckCircle,
          contentDescription = "Selected",
          tint = StremoColors.ElectricBlue,
          modifier = Modifier.size(20.dp),
        )
      }
    }
  }
}

@Composable
private fun playerTextFieldColors() =
  OutlinedTextFieldDefaults.colors(
    focusedBorderColor = StremoColors.ElectricBlue,
    unfocusedBorderColor = StremoColors.BorderSubtle,
    focusedTextColor = StremoColors.TextPrimary,
    unfocusedTextColor = StremoColors.TextPrimary,
    focusedLabelColor = StremoColors.ElectricBlue,
    unfocusedLabelColor = StremoColors.TextMuted,
  )
