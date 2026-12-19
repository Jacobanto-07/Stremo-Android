package com.example.ui.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.view.KeyEvent as AndroidKeyEvent
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.designsystem.components.StatusPill
import com.example.designsystem.components.StremoActionButton
import com.example.designsystem.theme.StremoColors
import com.example.designsystem.theme.StremoTheme
import com.example.domain.model.PlayerResizeMode
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class, ExperimentalLayoutApi::class)
@Composable
fun PlayerScreen(
  mediaId: String,
  seasonNumber: Int? = null,
  episodeNumber: Int? = null,
  initialStreamUrl: String? = null,
  initialSubtitleUrl: String? = null,
  resumeFromSaved: Boolean = true,
  onNavigateBack: () -> Unit,
  onOpenPlugins: () -> Unit,
  viewModel: PlayerViewModel = hiltViewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val device = StremoTheme.device
  val context = LocalContext.current
  val view = LocalView.current
  val lifecycleOwner = LocalLifecycleOwner.current

  var controlsVisible by remember { mutableStateOf(true) }
  var lastInteractionTick by remember { mutableLongStateOf(0L) }
  val rootFocusRequester = remember { FocusRequester() }
  val playPauseFocusRequester = remember { FocusRequester() }

  LaunchedEffect(mediaId, seasonNumber, episodeNumber, initialStreamUrl, initialSubtitleUrl) {
    viewModel.loadPlayback(
      mediaId = mediaId,
      seasonNumber = seasonNumber,
      episodeNumber = episodeNumber,
      initialStreamUrl = initialStreamUrl,
      initialSubtitleUrl = initialSubtitleUrl,
      resumeFromSaved = resumeFromSaved,
    )
  }

  // Pause & persist progress cleanly on lifecycle pause/stop
  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
        viewModel.pausePlayback()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      viewModel.persistProgressNow()
    }
  }

  // Prevent TV screensavers and mobile screen lock during active video playback
  DisposableEffect(view, uiState.snapshot.isPlaying) {
    view.keepScreenOn = uiState.snapshot.isPlaying
    onDispose { view.keepScreenOn = false }
  }

  // Immersive full-screen bars handling (safe for Robolectric & hardware devices)
  DisposableEffect(uiState.isFullscreen) {
    val activity = context.findActivity()
    val window = activity?.window
    if (window != null) {
      val controller = WindowCompat.getInsetsController(window, view)
      controller.systemBarsBehavior =
        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
      if (uiState.isFullscreen) {
        controller.hide(WindowInsetsCompat.Type.systemBars())
        if (!device.isHardwareTv && activity.requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE) {
          activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
      } else {
        controller.show(WindowInsetsCompat.Type.systemBars())
        if (!device.isHardwareTv) {
          activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
      }
    }
    onDispose {
      val cleanupActivity = context.findActivity()
      val cleanupWindow = cleanupActivity?.window
      if (cleanupWindow != null) {
        WindowCompat.getInsetsController(cleanupWindow, view).show(WindowInsetsCompat.Type.systemBars())
      }
      if (cleanupActivity != null && !device.isHardwareTv) {
        cleanupActivity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
      }
    }
  }

  // Auto-hide controls after 5s while playing and no drawer is open
  LaunchedEffect(controlsVisible, uiState.snapshot.isPlaying, uiState.activePanel, lastInteractionTick) {
    if (controlsVisible && uiState.snapshot.isPlaying && uiState.activePanel == PlayerPanel.NONE) {
      delay(5_000L)
      controlsVisible = false
    }
  }

  // Request focus on Play/Pause when HUD is open, or root surface when HUD is hidden
  LaunchedEffect(controlsVisible, device.isTvLayout, uiState.activePanel) {
    if (uiState.activePanel == PlayerPanel.NONE) {
      if (controlsVisible && device.isTvLayout) {
        runCatching { playPauseFocusRequester.requestFocus() }
      } else if (!controlsVisible) {
        runCatching { rootFocusRequester.requestFocus() }
      }
    }
  }

  BackHandler {
    if (uiState.activePanel != PlayerPanel.NONE) {
      viewModel.closePanel()
    } else {
      viewModel.persistProgressNow()
      onNavigateBack()
    }
  }

  val wakeControls = {
    controlsVisible = true
    lastInteractionTick = System.currentTimeMillis()
  }

  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(Color.Black)
        .focusRequester(rootFocusRequester)
        .focusable()
        .onPreviewKeyEvent { keyEvent ->
          if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
          val k = keyEvent.key
          val nativeCode = keyEvent.nativeKeyEvent.keyCode
          wakeControls()
          when {
            k == Key.MediaPlayPause || nativeCode == AndroidKeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
              viewModel.togglePlayPause()
              true
            }
            k == Key.MediaPlay || nativeCode == AndroidKeyEvent.KEYCODE_MEDIA_PLAY -> {
              viewModel.engine.play()
              true
            }
            k == Key.MediaPause || nativeCode == AndroidKeyEvent.KEYCODE_MEDIA_PAUSE -> {
              viewModel.pausePlayback()
              true
            }
            k == Key.MediaRewind || nativeCode == AndroidKeyEvent.KEYCODE_MEDIA_REWIND -> {
              viewModel.seekBy(-10_000L)
              true
            }
            k == Key.MediaFastForward || nativeCode == AndroidKeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
              viewModel.seekBy(10_000L)
              true
            }
            k == Key.DirectionLeft || nativeCode == AndroidKeyEvent.KEYCODE_DPAD_LEFT -> {
              if (!controlsVisible && uiState.activePanel == PlayerPanel.NONE) {
                viewModel.seekBy(-10_000L)
                true
              } else {
                false
              }
            }
            k == Key.DirectionRight || nativeCode == AndroidKeyEvent.KEYCODE_DPAD_RIGHT -> {
              if (!controlsVisible && uiState.activePanel == PlayerPanel.NONE) {
                viewModel.seekBy(10_000L)
                true
              } else {
                false
              }
            }
            k == Key.DirectionCenter ||
              k == Key.Enter ||
              nativeCode == AndroidKeyEvent.KEYCODE_DPAD_CENTER ||
              nativeCode == AndroidKeyEvent.KEYCODE_ENTER -> {
              if (!controlsVisible && uiState.activePanel == PlayerPanel.NONE) {
                viewModel.togglePlayPause()
                true
              } else {
                false
              }
            }
            k == Key.Back || nativeCode == AndroidKeyEvent.KEYCODE_BACK -> {
              if (uiState.activePanel != PlayerPanel.NONE) {
                viewModel.closePanel()
                true
              } else {
                false
              }
            }
            else -> false
          }
        }
        .pointerInput(Unit) {
          detectTapGestures(
            onTap = {
              if (uiState.activePanel != PlayerPanel.NONE) {
                viewModel.closePanel()
              } else {
                controlsVisible = !controlsVisible
                if (controlsVisible) lastInteractionTick = System.currentTimeMillis()
              }
            },
            onDoubleTap = { offset ->
              wakeControls()
              if (offset.x < size.width / 2f) {
                viewModel.seekBy(-10_000L)
              } else {
                viewModel.seekBy(10_000L)
              }
            },
          )
        }
        .testTag("player_screen"),
  ) {
    // Video Rendering Surface (Media3 PlayerView with subtitles built-in)
    if (viewModel.engine.exoPlayer != null) {
      AndroidView(
        factory = { ctx ->
          PlayerView(ctx).apply {
            useController = false
            keepScreenOn = true
            player = viewModel.engine.exoPlayer
          }
        },
        update = { playerView ->
          playerView.player = viewModel.engine.exoPlayer
          playerView.resizeMode =
            when (uiState.resizeMode) {
              PlayerResizeMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
              PlayerResizeMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
              PlayerResizeMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            }
        },
        modifier = Modifier.fillMaxSize().testTag("player_video_surface"),
      )
    }

    // Buffering & Playback Error Recovery Overlay
    BufferingAndErrorOverlay(
      isResolvingSources = uiState.isResolvingSources,
      isBuffering = uiState.snapshot.isBuffering,
      errorTitle = uiState.snapshot.errorTitle,
      errorMessage = uiState.snapshot.errorMessage,
      onRetry = {
        wakeControls()
        viewModel.retryPlayback()
      },
      onOpenSources = {
        wakeControls()
        viewModel.openPanel(PlayerPanel.SOURCES)
      },
    )

    // Controls HUD (Mobile touch + Android TV / Firestick D-pad)
    AnimatedVisibility(
      visible = controlsVisible && uiState.activePanel == PlayerPanel.NONE,
      enter = fadeIn(),
      exit = fadeOut(),
    ) {
      Box(
        modifier =
          Modifier.fillMaxSize()
            .background(
              Brush.verticalGradient(
                colors = listOf(
                  StremoColors.Obsidian.copy(alpha = 0.82f),
                  Color.Transparent,
                  Color.Transparent,
                  StremoColors.Obsidian.copy(alpha = 0.9f),
                ),
              )
            )
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(
              horizontal = if (device.useTvTenFootSizing) 36.dp else 18.dp,
              vertical = if (device.useTvTenFootSizing) 24.dp else 14.dp,
            )
            .focusGroup()
            .focusRestorer(),
      ) {
        // Top Bar
        Row(
          modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = StremoColors.SurfaceNavy.copy(alpha = 0.88f),
              border = BorderStroke(1.dp, StremoColors.BorderSubtle),
            ) {
              IconButton(
                onClick = {
                  viewModel.persistProgressNow()
                  onNavigateBack()
                },
                modifier = Modifier.testTag("player_back_button"),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                  contentDescription = "Exit player",
                  tint = StremoColors.TextPrimary,
                )
              }
            }

            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = uiState.headerTitle,
                style = MaterialTheme.typography.titleLarge,
                color = StremoColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              if (uiState.headerSubtitle.isNotBlank()) {
                Text(
                  text = uiState.headerSubtitle,
                  style = MaterialTheme.typography.bodySmall,
                  color = StremoColors.ElectricBlue,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }

          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            uiState.activeSource?.let { src ->
              StatusPill(
                text = "${src.format.displayName} • ${uiState.snapshot.selectedQualityLabel}",
                color = StremoColors.ElectricBlue,
                containerColor = StremoColors.SurfaceNavy.copy(alpha = 0.9f),
              )
            }
            if (uiState.snapshot.videoHeight > 0) {
              StatusPill(
                text = "${uiState.snapshot.videoHeight}p",
                color = StremoColors.StatusActive,
                containerColor = StremoColors.SurfaceNavy.copy(alpha = 0.9f),
              )
            }
          }
        }

        // Bottom Transport & Settings Bar
        Column(
          modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          val duration = uiState.snapshot.durationMs.coerceAtLeast(0L)
          val position = uiState.snapshot.currentPositionMs.coerceAtLeast(0L)
          val sliderValue =
            if (duration > 0L) (position.toFloat() / duration.toFloat()).coerceIn(0f, 1f) else 0f

          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Text(
              text = PlayerViewModel.formatTimestamp(position),
              style = MaterialTheme.typography.labelMedium,
              color = StremoColors.TextPrimary,
              modifier = Modifier.testTag("player_position_text"),
            )
            Slider(
              value = sliderValue,
              onValueChange = { fraction ->
                wakeControls()
                if (duration > 0L) {
                  viewModel.seekTo((fraction * duration).toLong())
                }
              },
              colors =
                SliderDefaults.colors(
                  thumbColor = StremoColors.ElectricBlue,
                  activeTrackColor = StremoColors.ElectricBlue,
                  inactiveTrackColor = StremoColors.BorderSubtle,
                ),
              modifier = Modifier.weight(1f).testTag("player_seek_slider"),
            )
            Text(
              text = PlayerViewModel.formatTimestamp(duration),
              style = MaterialTheme.typography.labelMedium,
              color = StremoColors.TextSecondary,
              modifier = Modifier.testTag("player_duration_text"),
            )
          }

          FlowRow(
            modifier = Modifier.fillMaxWidth().focusGroup().focusRestorer(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            PlayerControlButton(
              icon = Icons.Rounded.Replay10,
              label = "-10s",
              onClick = {
                wakeControls()
                viewModel.seekBy(-10_000L)
              },
              testTag = "player_rewind_button",
            )

            PlayerControlButton(
              icon = if (uiState.snapshot.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
              label = if (uiState.snapshot.isPlaying) "Pause" else "Play",
              isPrimary = true,
              onClick = {
                wakeControls()
                viewModel.togglePlayPause()
              },
              modifier = Modifier.focusRequester(playPauseFocusRequester),
              testTag = "player_play_pause_button",
            )

            PlayerControlButton(
              icon = Icons.Rounded.Forward10,
              label = "+10s",
              onClick = {
                wakeControls()
                viewModel.seekBy(10_000L)
              },
              testTag = "player_forward_button",
            )

            PlayerControlButton(
              icon = Icons.Rounded.Audiotrack,
              label = "Audio",
              onClick = {
                wakeControls()
                viewModel.openPanel(PlayerPanel.AUDIO)
              },
              testTag = "player_audio_button",
            )

            PlayerControlButton(
              icon = Icons.Rounded.ClosedCaption,
              label = "Subtitles",
              onClick = {
                wakeControls()
                viewModel.openPanel(PlayerPanel.SUBTITLES)
              },
              testTag = "player_subtitles_button",
            )

            PlayerControlButton(
              icon = Icons.Rounded.HighQuality,
              label = uiState.snapshot.selectedQualityLabel,
              onClick = {
                wakeControls()
                viewModel.openPanel(PlayerPanel.QUALITY)
              },
              testTag = "player_quality_button",
            )

            PlayerControlButton(
              icon = Icons.Rounded.AspectRatio,
              label = uiState.resizeMode.label,
              onClick = {
                wakeControls()
                viewModel.cycleResizeMode()
              },
              testTag = "player_resize_button",
            )

            PlayerControlButton(
              icon = if (uiState.isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
              label = if (uiState.isFullscreen) "Exit Full" else "Fullscreen",
              onClick = {
                wakeControls()
                viewModel.toggleFullscreen()
              },
              testTag = "player_fullscreen_button",
            )

            PlayerControlButton(
              icon = Icons.Rounded.Link,
              label = "Sources",
              onClick = {
                wakeControls()
                viewModel.openPanel(PlayerPanel.SOURCES)
              },
              testTag = "player_sources_button",
            )

            uiState.nextEpisode?.let { nextEp ->
              PlayerControlButton(
                icon = Icons.Rounded.SkipNext,
                label = "Next ${nextEp.formattedCode}",
                onClick = {
                  wakeControls()
                  viewModel.playNextEpisode()
                },
                testTag = "player_next_episode_button",
              )
            }
          }
        }
      }
    }

    // Up Next Episode Overlay
    if (uiState.showUpNextOverlay && uiState.activePanel == PlayerPanel.NONE) {
      uiState.nextEpisode?.let { nextEp ->
        UpNextEpisodeOverlay(
          nextEpisode = nextEp,
          onPlayNext = { viewModel.playNextEpisode() },
          onDismiss = { viewModel.dismissUpNext() },
          modifier =
            Modifier.align(Alignment.BottomEnd)
              .windowInsetsPadding(WindowInsets.navigationBars)
              .padding(end = 24.dp, bottom = if (controlsVisible) 136.dp else 28.dp),
        )
      }
    }

    // Audio / Subtitles / Quality / Sources Side Drawer
    PlayerSettingsDrawer(
      uiState = uiState,
      onClose = { viewModel.closePanel() },
      onSelectAudio = { viewModel.selectAudioTrack(it) },
      onSelectSubtitle = { viewModel.selectSubtitleTrack(it) },
      onLoadExternalSubtitle = { url, label, lang -> viewModel.loadExternalSubtitle(url, label, lang) },
      onSelectQuality = { viewModel.selectVideoQuality(it) },
      onSelectSource = { viewModel.selectSource(it) },
      onLaunchAuthorizedUrl = { url, sub -> viewModel.launchAuthorizedUrl(url, sub) },
      onRefreshSources = { viewModel.refreshAvailableSources() },
      onOpenPlugins = onOpenPlugins,
    )
  }
}

@Composable
private fun PlayerControlButton(
  icon: ImageVector,
  label: String,
  onClick: () -> Unit,
  testTag: String,
  modifier: Modifier = Modifier,
  isPrimary: Boolean = false,
) {
  StremoActionButton(
    onClick = onClick,
    isPrimary = isPrimary,
    modifier = modifier.testTag(testTag),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = if (isPrimary) StremoColors.TextPrimary else StremoColors.ElectricBlue,
        modifier = Modifier.size(18.dp),
      )
      Spacer(modifier = Modifier.width(6.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = StremoColors.TextPrimary,
        maxLines = 1,
      )
    }
  }
}

private tailrec fun Context.findActivity(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
  }
