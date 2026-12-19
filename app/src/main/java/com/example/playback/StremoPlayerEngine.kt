package com.example.playback

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.example.domain.model.AuthorizedPlaybackSource
import com.example.domain.model.AuthorizedSubtitleTrack
import com.example.domain.model.PlaybackTrackOption
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlayerSnapshot(
  val isPlaying: Boolean = false,
  val isBuffering: Boolean = false,
  val hasEnded: Boolean = false,
  val playbackState: Int = Player.STATE_IDLE,
  val currentPositionMs: Long = 0L,
  val bufferedPositionMs: Long = 0L,
  val durationMs: Long = 0L,
  val videoWidth: Int = 0,
  val videoHeight: Int = 0,
  val errorTitle: String? = null,
  val errorMessage: String? = null,
  val isNetworkError: Boolean = false,
  val audioTracks: List<PlaybackTrackOption> = emptyList(),
  val subtitleTracks: List<PlaybackTrackOption> = emptyList(),
  val subtitlesDisabled: Boolean = false,
  val videoQualities: List<PlaybackTrackOption> = emptyList(),
  val selectedQualityLabel: String = "Auto",
)

interface StremoPlayerEngine {
  val state: StateFlow<PlayerSnapshot>
  val exoPlayer: ExoPlayer?

  fun prepare(
    source: AuthorizedPlaybackSource,
    extraSubtitles: List<AuthorizedSubtitleTrack>,
    startPositionMs: Long,
    preferredQualityProfile: String,
    playWhenReady: Boolean = true,
  )

  fun play()
  fun pause()
  fun togglePlayPause()
  fun seekTo(positionMs: Long)
  fun seekBy(deltaMs: Long)
  fun retry()
  fun selectAudioTrack(option: PlaybackTrackOption)
  fun selectSubtitleTrack(option: PlaybackTrackOption?)
  fun addAndSelectSubtitleTrack(track: AuthorizedSubtitleTrack)
  fun selectVideoQuality(option: PlaybackTrackOption?)
  fun release()
}

interface StremoPlayerEngineFactory {
  fun create(): StremoPlayerEngine
}

@Singleton
class Media3PlayerEngineFactory @Inject constructor(
  @ApplicationContext private val context: Context,
) : StremoPlayerEngineFactory {
  override fun create(): StremoPlayerEngine = Media3ExoPlayerEngine(context)
}

@OptIn(UnstableApi::class)
class Media3ExoPlayerEngine(
  private val context: Context,
) : StremoPlayerEngine {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var tickerJob: Job? = null

  private val _state = MutableStateFlow(PlayerSnapshot())
  override val state: StateFlow<PlayerSnapshot> = _state.asStateFlow()

  private val trackSelector = DefaultTrackSelector(context)
  private var playerInstance: ExoPlayer? = null

  override val exoPlayer: ExoPlayer?
    get() = playerInstance

  private var currentSource: AuthorizedPlaybackSource? = null
  private var currentSubtitles: List<AuthorizedSubtitleTrack> = emptyList()
  private var currentQualityProfile: String = "Auto (Up to 4K HDR)"
  private var cachedTrackGroups: List<Tracks.Group> = emptyList()

  private val listener =
    object : Player.Listener {
      override fun onPlaybackStateChanged(playbackState: Int) {
        syncPlayerMetrics()
      }

      override fun onIsPlayingChanged(isPlaying: Boolean) {
        syncPlayerMetrics()
        if (isPlaying) startTicker() else stopTicker()
      }

      override fun onVideoSizeChanged(videoSize: VideoSize) {
        _state.update {
          it.copy(videoWidth = videoSize.width, videoHeight = videoSize.height)
        }
      }

      override fun onTracksChanged(tracks: Tracks) {
        parseTracks(tracks)
      }

      override fun onPlayerError(error: PlaybackException) {
        val (title, message, isNetwork) = mapPlaybackError(error)
        _state.update {
          it.copy(
            isPlaying = false,
            isBuffering = false,
            errorTitle = title,
            errorMessage = message,
            isNetworkError = isNetwork,
          )
        }
        stopTicker()
      }
    }

  private fun buildMediaSourceFactory(
    headers: Map<String, String>,
    streamUrl: String,
  ): DefaultMediaSourceFactory {
    val httpDataSourceFactory =
      DefaultHttpDataSource.Factory()
        .setUserAgent("STREMO-Media3/${com.example.BuildConfig.VERSION_NAME}")
        .setConnectTimeoutMs(15_000)
        .setReadTimeoutMs(20_000)
        .setAllowCrossProtocolRedirects(false)
    if (streamUrl.startsWith("https://") && headers.isNotEmpty()) {
      httpDataSourceFactory.setDefaultRequestProperties(headers)
    }
    return DefaultMediaSourceFactory(context).setDataSourceFactory(httpDataSourceFactory)
  }

  internal var mediaSourceCreator:
    (source: AuthorizedPlaybackSource, subtitles: List<AuthorizedSubtitleTrack>) -> MediaSource =
    { source, subtitles ->
      buildMediaSourceFactory(source.requestHeaders, source.streamUrl)
        .createMediaSource(buildMediaItem(source, subtitles))
    }

  private fun handlePreparationError(title: String, fallbackMessage: String, error: Throwable) {
    stopTicker()
    _state.update {
      it.copy(
        isPlaying = false,
        isBuffering = false,
        errorTitle = title,
        errorMessage =
          com.example.plugin.NetworkSecurityUtils.sanitizeSensitiveText(
            error.localizedMessage ?: fallbackMessage
          ),
        isNetworkError = false,
      )
    }
  }

  private fun ensurePlayer(): ExoPlayer {
    playerInstance?.let { return it }

    val mediaSourceFactory = buildMediaSourceFactory(emptyMap(), "")

    // Balanced buffer profile to stay memory-safe on 1-2 GB Fire TV Stick / Android TV devices
    val loadControl =
      DefaultLoadControl.Builder()
        .setBufferDurationsMs(
          /* minBufferMs = */ 15_000,
          /* maxBufferMs = */ 45_000,
          /* bufferForPlaybackMs = */ 2_000,
          /* bufferForPlaybackAfterRebufferMs = */ 4_000,
        )
        .setPrioritizeTimeOverSizeThresholds(true)
        .build()

    val audioAttributes =
      AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
        .build()

    return ExoPlayer.Builder(context)
      .setTrackSelector(trackSelector)
      .setMediaSourceFactory(mediaSourceFactory)
      .setLoadControl(loadControl)
      .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
      .setHandleAudioBecomingNoisy(true)
      .build()
      .also { created ->
        created.addListener(listener)
        playerInstance = created
      }
  }

  override fun prepare(
    source: AuthorizedPlaybackSource,
    extraSubtitles: List<AuthorizedSubtitleTrack>,
    startPositionMs: Long,
    preferredQualityProfile: String,
    playWhenReady: Boolean,
  ) {
    currentSource = source
    currentSubtitles = (source.subtitleTracks + extraSubtitles).distinctBy { it.subtitleUrl }
    currentQualityProfile = preferredQualityProfile

    val player = ensurePlayer()
    applyDefaultQualityConstraint(player, preferredQualityProfile)

    _state.update {
      it.copy(
        errorTitle = null,
        errorMessage = null,
        isNetworkError = false,
        hasEnded = false,
        isBuffering = true,
      )
    }

    try {
      val mediaSource = mediaSourceCreator(source, currentSubtitles)
      player.setMediaSource(mediaSource, startPositionMs.coerceAtLeast(0L))
      player.playWhenReady = playWhenReady
      player.prepare()
      syncPlayerMetrics()
    } catch (e: Exception) {
      handlePreparationError(
        title = "Unable to Start Playback",
        fallbackMessage = "Failed to prepare authorized stream.",
        error = e,
      )
    }
  }

  override fun play() {
    playerInstance?.play()
    syncPlayerMetrics()
  }

  override fun pause() {
    playerInstance?.pause()
    syncPlayerMetrics()
  }

  override fun togglePlayPause() {
    val player = playerInstance ?: return
    if (player.isPlaying) {
      player.pause()
    } else {
      if (player.playbackState == Player.STATE_ENDED) {
        player.seekTo(0L)
      }
      player.play()
    }
    syncPlayerMetrics()
  }

  override fun seekTo(positionMs: Long) {
    val player = playerInstance ?: return
    val duration = player.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
    val clamped = positionMs.coerceIn(0L, duration)
    player.seekTo(clamped)
    syncPlayerMetrics()
  }

  override fun seekBy(deltaMs: Long) {
    val player = playerInstance ?: return
    seekTo(player.currentPosition + deltaMs)
  }

  override fun retry() {
    val player = playerInstance
    val source = currentSource ?: return
    if (player == null) {
      prepare(source, currentSubtitles, _state.value.currentPositionMs, currentQualityProfile, true)
      return
    }
    val resumePos = player.currentPosition.coerceAtLeast(_state.value.currentPositionMs)
    _state.update {
      it.copy(
        errorTitle = null,
        errorMessage = null,
        isNetworkError = false,
        isBuffering = true,
      )
    }
    try {
      val mediaSource = mediaSourceCreator(source, currentSubtitles)
      player.setMediaSource(mediaSource, resumePos)
      player.playWhenReady = true
      player.prepare()
      syncPlayerMetrics()
    } catch (e: Exception) {
      handlePreparationError(
        title = "Unable to Retry Playback",
        fallbackMessage = "Failed to retry authorized stream.",
        error = e,
      )
    }
  }

  override fun selectAudioTrack(option: PlaybackTrackOption) {
    val player = playerInstance ?: return
    val group = cachedTrackGroups.getOrNull(option.groupIndex) ?: return
    player.trackSelectionParameters =
      player.trackSelectionParameters
        .buildUpon()
        .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
        .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
        .build()
  }

  override fun selectSubtitleTrack(option: PlaybackTrackOption?) {
    val player = playerInstance ?: return
    val builder = player.trackSelectionParameters.buildUpon()
    if (option == null) {
      builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
      builder.clearOverridesOfType(C.TRACK_TYPE_TEXT)
    } else {
      val group = cachedTrackGroups.getOrNull(option.groupIndex) ?: return
      builder
        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
        .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
    }
    player.trackSelectionParameters = builder.build()
  }

  override fun addAndSelectSubtitleTrack(track: AuthorizedSubtitleTrack) {
    val source = currentSource ?: return
    val previousSubtitles = currentSubtitles
    var player: ExoPlayer? = null
    var previousParams: androidx.media3.common.TrackSelectionParameters? = null
    try {
      val activePlayer = ensurePlayer()
      player = activePlayer
      previousParams = activePlayer.trackSelectionParameters
      val resumePos = activePlayer.currentPosition.coerceAtLeast(0L)
      val wasPlaying = activePlayer.isPlaying

      currentSubtitles = (currentSubtitles.filterNot { it.subtitleUrl == track.subtitleUrl } + track)
      activePlayer.trackSelectionParameters =
        activePlayer.trackSelectionParameters
          .buildUpon()
          .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
          .setPreferredTextLanguage(track.languageCode)
          .build()

      val mediaSource = mediaSourceCreator(source, currentSubtitles)
      activePlayer.setMediaSource(mediaSource, resumePos)
      activePlayer.playWhenReady = wasPlaying
      activePlayer.prepare()
      syncPlayerMetrics()
    } catch (e: Exception) {
      currentSubtitles = previousSubtitles
      if (player != null && previousParams != null) {
        runCatching { player.trackSelectionParameters = previousParams }
      }
      handlePreparationError(
        title = "Unable to Load Subtitles",
        fallbackMessage = "Failed to load authorized subtitle track.",
        error = e,
      )
    }
  }

  override fun selectVideoQuality(option: PlaybackTrackOption?) {
    val player = playerInstance ?: return
    val builder = player.trackSelectionParameters.buildUpon()
    if (option == null) {
      builder.clearOverridesOfType(C.TRACK_TYPE_VIDEO)
      builder.clearVideoSizeConstraints()
      _state.update { it.copy(selectedQualityLabel = "Auto") }
    } else {
      val group = cachedTrackGroups.getOrNull(option.groupIndex) ?: return
      builder
        .clearVideoSizeConstraints()
        .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
      _state.update { it.copy(selectedQualityLabel = option.label) }
    }
    player.trackSelectionParameters = builder.build()
  }

  override fun release() {
    stopTicker()
    scope.cancel()
    runCatching {
      playerInstance?.removeListener(listener)
      playerInstance?.release()
    }
    playerInstance = null
  }

  private fun applyDefaultQualityConstraint(player: ExoPlayer, profile: String) {
    val builder = player.trackSelectionParameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_VIDEO)
    when {
      profile.contains("720") -> {
        builder.setMaxVideoSize(1280, 720)
        _state.update { it.copy(selectedQualityLabel = "720p Cap") }
      }
      profile.contains("1080") -> {
        builder.setMaxVideoSize(1920, 1080)
        _state.update { it.copy(selectedQualityLabel = "1080p Cap") }
      }
      else -> {
        builder.clearVideoSizeConstraints()
        _state.update { it.copy(selectedQualityLabel = "Auto") }
      }
    }
    player.trackSelectionParameters = builder.build()
  }

  private fun buildMediaItem(
    source: AuthorizedPlaybackSource,
    subtitles: List<AuthorizedSubtitleTrack>,
  ): MediaItem {
    val builder = MediaItem.Builder().setUri(Uri.parse(source.streamUrl))
    source.format.mimeType?.let { builder.setMimeType(it) }

    if (subtitles.isNotEmpty()) {
      val subtitleConfigs =
        subtitles.map { sub ->
          MediaItem.SubtitleConfiguration.Builder(Uri.parse(sub.subtitleUrl))
            .setMimeType(sub.mimeType.ifBlank { MimeTypes.TEXT_VTT })
            .setLanguage(sub.languageCode)
            .setLabel(sub.label)
            .setSelectionFlags(if (sub.isDefault) C.SELECTION_FLAG_DEFAULT else 0)
            .build()
        }
      builder.setSubtitleConfigurations(subtitleConfigs)
    }
    return builder.build()
  }

  private fun parseTracks(tracks: Tracks) {
    cachedTrackGroups = tracks.groups
    val audioOptions = mutableListOf<PlaybackTrackOption>()
    val textOptions = mutableListOf<PlaybackTrackOption>()
    val videoOptions = mutableListOf<PlaybackTrackOption>()

    tracks.groups.forEachIndexed { groupIndex, group ->
      when (group.type) {
        C.TRACK_TYPE_AUDIO -> {
          for (i in 0 until group.length) {
            if (!group.isTrackSupported(i)) continue
            val fmt = group.getTrackFormat(i)
            val langName = formatLanguage(fmt.language)
            val channels =
              when (fmt.channelCount) {
                6 -> "5.1"
                8 -> "7.1"
                2 -> "Stereo"
                1 -> "Mono"
                else -> ""
              }
            val label = fmt.label ?: langName
            val detail = listOfNotNull(langName, channels.takeIf { it.isNotEmpty() }).joinToString(" • ")
            audioOptions +=
              PlaybackTrackOption(
                id = "audio_${groupIndex}_$i",
                groupIndex = groupIndex,
                trackIndex = i,
                label = label,
                language = fmt.language,
                detail = detail,
                bitrateBps = fmt.bitrate.takeIf { it > 0 },
                isSelected = group.isTrackSelected(i),
                isSupported = true,
              )
          }
        }

        C.TRACK_TYPE_TEXT -> {
          for (i in 0 until group.length) {
            if (!group.isTrackSupported(i)) continue
            val fmt = group.getTrackFormat(i)
            val langName = formatLanguage(fmt.language)
            val label = fmt.label ?: langName
            textOptions +=
              PlaybackTrackOption(
                id = "text_${groupIndex}_$i",
                groupIndex = groupIndex,
                trackIndex = i,
                label = label,
                language = fmt.language,
                detail = fmt.sampleMimeType ?: "Subtitles",
                isSelected = group.isTrackSelected(i),
                isSupported = true,
              )
          }
        }

        C.TRACK_TYPE_VIDEO -> {
          for (i in 0 until group.length) {
            if (!group.isTrackSupported(i)) continue
            val fmt = group.getTrackFormat(i)
            val height = fmt.height.takeIf { it > 0 } ?: continue
            val mbps =
              fmt.bitrate.takeIf { it > 0 }?.let { String.format(Locale.US, "%.1f Mbps", it / 1_000_000f) }
            val label = "${height}p"
            val detail = listOfNotNull("${fmt.width}x$height".takeIf { fmt.width > 0 }, mbps).joinToString(" • ")
            videoOptions +=
              PlaybackTrackOption(
                id = "video_${groupIndex}_$i",
                groupIndex = groupIndex,
                trackIndex = i,
                label = label,
                detail = detail,
                height = height,
                bitrateBps = fmt.bitrate.takeIf { it > 0 },
                isSelected = group.isTrackSelected(i),
                isSupported = true,
              )
          }
        }
      }
    }

    val textDisabled =
      playerInstance?.trackSelectionParameters?.disabledTrackTypes?.contains(C.TRACK_TYPE_TEXT) == true ||
        textOptions.none { it.isSelected }

    _state.update {
      it.copy(
        audioTracks = audioOptions,
        subtitleTracks = textOptions,
        subtitlesDisabled = textDisabled,
        videoQualities = videoOptions.sortedByDescending { q -> q.height ?: 0 },
      )
    }
  }

  private fun formatLanguage(code: String?): String {
    if (code.isNullOrBlank() || code == C.LANGUAGE_UNDETERMINED) return "Default"
    return Locale.forLanguageTag(code).displayLanguage.ifBlank { code.uppercase(Locale.US) }
  }

  private fun syncPlayerMetrics() {
    val player = playerInstance ?: return
    val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: _state.value.durationMs
    _state.update {
      it.copy(
        isPlaying = player.isPlaying,
        playbackState = player.playbackState,
        isBuffering = player.playbackState == Player.STATE_BUFFERING,
        hasEnded = player.playbackState == Player.STATE_ENDED,
        currentPositionMs = player.currentPosition.coerceAtLeast(0L),
        bufferedPositionMs = player.bufferedPosition.coerceAtLeast(0L),
        durationMs = duration,
      )
    }
  }

  private fun startTicker() {
    if (tickerJob?.isActive == true) return
    tickerJob =
      scope.launch {
        while (isActive) {
          syncPlayerMetrics()
          delay(500L)
        }
      }
  }

  private fun stopTicker() {
    tickerJob?.cancel()
    tickerJob = null
  }

  private fun mapPlaybackError(error: PlaybackException): Triple<String, String, Boolean> {
    return when (error.errorCode) {
      PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
      PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
      PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED ->
        Triple(
          "Network Connection Error",
          "Unable to reach the authorized stream host (${error.errorCodeName}). Check your connection and retry.",
          true,
        )
      PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
      PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ->
        Triple(
          "Stream Unavailable",
          "The authorized stream returned an error or expired (${error.errorCodeName}). Try refreshing your provider.",
          true,
        )
      PlaybackException.ERROR_CODE_DRM_PROVISIONING_FAILED,
      PlaybackException.ERROR_CODE_DRM_LICENSE_ACQUISITION_FAILED,
      PlaybackException.ERROR_CODE_DRM_SCHEME_UNSUPPORTED ->
        Triple(
          "Protected Stream Authorization Error",
          "This DRM-protected stream could not be authorized on this device.",
          false,
        )
      PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
      PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
      PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
      PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED ->
        Triple(
          "Unsupported Stream Format",
          "Stream format could not be parsed. STREMO supports HLS (.m3u8), DASH (.mpd), and progressive MP4.",
          false,
        )
      else ->
        Triple(
          "Playback Error",
          error.localizedMessage ?: "ExoPlayer encountered ${error.errorCodeName}.",
          false,
        )
    }
  }
}
