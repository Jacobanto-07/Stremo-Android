package com.example.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.domain.model.AuthorizedPlaybackSource
import com.example.domain.model.AuthorizedSubtitleTrack
import com.example.domain.model.MediaItem
import com.example.domain.model.MediaType
import com.example.domain.model.PlaybackProgress
import com.example.domain.model.PlaybackTrackOption
import com.example.domain.model.PlayerResizeMode
import com.example.domain.model.Plugin
import com.example.domain.model.PluginErrorSeverity
import com.example.domain.model.ProviderSourceCandidate
import com.example.domain.model.SeriesEpisode
import com.example.domain.model.SourceAvailabilityStatus
import com.example.domain.model.StreamFormat
import com.example.domain.repository.MediaRepository
import com.example.domain.repository.PlaybackProgressRepository
import com.example.domain.repository.PluginRepositoryStore
import com.example.domain.repository.SettingsRepository
import com.example.playback.PlaybackSourceResolver
import com.example.playback.PlayerSnapshot
import com.example.playback.StreamUrlValidationResult
import com.example.playback.StreamUrlValidator
import com.example.playback.StremoPlayerEngine
import com.example.playback.StremoPlayerEngineFactory
import com.example.provider.ProviderIntegrationManager
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class PlayerPanel {
  NONE,
  AUDIO,
  SUBTITLES,
  QUALITY,
  SOURCES,
}

data class PlayerUiState(
  val media: MediaItem? = null,
  val currentSeasonNumber: Int? = null,
  val currentEpisodeNumber: Int? = null,
  val currentEpisode: SeriesEpisode? = null,
  val nextEpisode: SeriesEpisode? = null,
  val activeSource: AuthorizedPlaybackSource? = null,
  val availableSources: List<AuthorizedPlaybackSource> = emptyList(),
  val sourceStatusByUrl: Map<String, ProviderSourceCandidate> = emptyMap(),
  val activeProviderPlugins: List<Plugin> = emptyList(),
  val activeSubtitlePlugins: List<Plugin> = emptyList(),
  val pluginSubtitles: List<AuthorizedSubtitleTrack> = emptyList(),
  val savedProgress: PlaybackProgress? = null,
  val snapshot: PlayerSnapshot = PlayerSnapshot(),
  val resizeMode: PlayerResizeMode = PlayerResizeMode.FIT,
  val isFullscreen: Boolean = true,
  val activePanel: PlayerPanel = PlayerPanel.NONE,
  val isResolvingSources: Boolean = true,
  val isRefreshingSources: Boolean = false,
  val sourceInputError: String? = null,
  val subtitleInputError: String? = null,
  val resolverDiagnostics: List<String> = emptyList(),
  val upNextDismissed: Boolean = false,
) {
  val headerTitle: String
    get() {
      val baseTitle = media?.title ?: "STREMO Player"
      val ep = currentEpisode
      return if (ep != null) "$baseTitle • ${ep.formattedCode}" else baseTitle
    }

  val headerSubtitle: String
    get() {
      val ep = currentEpisode
      val sourceLabel = activeSource?.let { "${it.pluginName} • ${it.format.displayName}" }
      return listOfNotNull(ep?.name, sourceLabel).joinToString(" • ")
    }

  val showUpNextOverlay: Boolean
    get() {
      if (nextEpisode == null || upNextDismissed || activeSource == null) return false
      val remaining = snapshot.durationMs - snapshot.currentPositionMs
      val nearEnd = snapshot.durationMs > 20_000L && remaining in 1L..15_000L
      return snapshot.hasEnded || nearEnd
    }
}

@HiltViewModel
class PlayerViewModel private constructor(
  private val mediaRepository: MediaRepository,
  private val playbackProgressRepository: PlaybackProgressRepository,
  private val playbackSourceResolver: PlaybackSourceResolver,
  private val pluginRepositoryStore: PluginRepositoryStore,
  private val settingsRepository: SettingsRepository,
  playerEngineFactory: StremoPlayerEngineFactory,
  private val providerIntegrationManager: ProviderIntegrationManager?,
  @Suppress("UNUSED_PARAMETER") internalMarker: Boolean,
) : ViewModel() {

  @Inject
  constructor(
    mediaRepository: MediaRepository,
    playbackProgressRepository: PlaybackProgressRepository,
    playbackSourceResolver: PlaybackSourceResolver,
    pluginRepositoryStore: PluginRepositoryStore,
    settingsRepository: SettingsRepository,
    playerEngineFactory: StremoPlayerEngineFactory,
    providerIntegrationManager: ProviderIntegrationManager,
  ) : this(
    mediaRepository = mediaRepository,
    playbackProgressRepository = playbackProgressRepository,
    playbackSourceResolver = playbackSourceResolver,
    pluginRepositoryStore = pluginRepositoryStore,
    settingsRepository = settingsRepository,
    playerEngineFactory = playerEngineFactory,
    providerIntegrationManager = providerIntegrationManager,
    internalMarker = true,
  )

  constructor(
    mediaRepository: MediaRepository,
    playbackProgressRepository: PlaybackProgressRepository,
    playbackSourceResolver: PlaybackSourceResolver,
    pluginRepositoryStore: PluginRepositoryStore,
    settingsRepository: SettingsRepository,
    playerEngineFactory: StremoPlayerEngineFactory,
  ) : this(
    mediaRepository = mediaRepository,
    playbackProgressRepository = playbackProgressRepository,
    playbackSourceResolver = playbackSourceResolver,
    pluginRepositoryStore = pluginRepositoryStore,
    settingsRepository = settingsRepository,
    playerEngineFactory = playerEngineFactory,
    providerIntegrationManager = null,
    internalMarker = false,
  )

  val engine: StremoPlayerEngine = playerEngineFactory.create()

  private val _uiState = MutableStateFlow(PlayerUiState())
  val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

  private var progressSaveJob: Job? = null
  private var loadedKey: String? = null
  private var preferredQualityProfile: String = "Auto (Up to 4K HDR)"
  private var lastReportedErrorMsg: String? = null

  init {
    viewModelScope.launch {
      engine.state.collect { snap ->
        _uiState.update { it.copy(snapshot = snap) }

        val err = snap.errorMessage
        if (err != null && err != lastReportedErrorMsg) {
          lastReportedErrorMsg = err
          val src = _uiState.value.activeSource
          if (src != null) {
            pluginRepositoryStore.reportPluginError(
              pluginId = src.pluginId,
              repositoryId = null,
              source = "Media3 ExoPlayer",
              message = err,
              severity = PluginErrorSeverity.ERROR,
            )
          }
        }
        if (snap.hasEnded) {
          val state = _uiState.value
          val media = state.media
          if (media != null && state.activeSource != null) {
            playbackProgressRepository.markCompleted(
              mediaId = media.id,
              seasonNumber = state.currentSeasonNumber,
              episodeNumber = state.currentEpisodeNumber,
              episodeTitle = state.currentEpisode?.name,
              durationMs = snap.durationMs,
            )
          }
        }
      }
    }
    startPeriodicProgressSaving()
  }

  fun loadPlayback(
    mediaId: String,
    seasonNumber: Int?,
    episodeNumber: Int?,
    initialStreamUrl: String?,
    initialSubtitleUrl: String?,
    resumeFromSaved: Boolean,
  ) {
    val requestKey = "$mediaId|$seasonNumber|$episodeNumber|$initialStreamUrl|$initialSubtitleUrl"
    if (loadedKey == requestKey) return
    loadedKey = requestKey

    viewModelScope.launch {
      _uiState.update {
        it.copy(
          isResolvingSources = true,
          currentSeasonNumber = seasonNumber,
          currentEpisodeNumber = episodeNumber,
          upNextDismissed = false,
          sourceInputError = null,
          subtitleInputError = null,
        )
      }

      preferredQualityProfile =
        runCatching {
          settingsRepository.getSettingsOnce().media3PlaceholderQuality
        }.getOrNull() ?: "Auto (Up to 4K HDR)"
      val media =
        mediaRepository.getMediaByIdOnce(mediaId)
          ?: runCatching {
            kotlinx.coroutines.withTimeoutOrNull(1_500L) {
              mediaRepository.observeMediaById(mediaId).first()
            }
          }.getOrNull()
      if (media == null) {
        _uiState.update {
          it.copy(
            isResolvingSources = false,
            resolverDiagnostics = listOf("Requested media item could not be found."),
          )
        }
        return@launch
      }

      mediaRepository.recordRecentlyViewed(mediaId)

      val resolvedSeason =
        if (media.type == MediaType.SERIES) seasonNumber ?: 1 else null
      val resolvedEpisodeNum =
        if (media.type == MediaType.SERIES) episodeNumber ?: 1 else null

      val (currentEp, nextEp) = resolveEpisodes(media, resolvedSeason, resolvedEpisodeNum)

      val progressKey =
        PlaybackProgressRepository.buildProgressKey(media.id, resolvedSeason, resolvedEpisodeNum)
      val savedProgress = playbackProgressRepository.getProgressOnce(progressKey)

      val resolved =
        playbackSourceResolver.resolveSources(
          media = media,
          seasonNumber = resolvedSeason,
          episodeNumber = resolvedEpisodeNum,
        )

      val combinedSources = buildList {
        addAll(resolved.sources)
        if (!initialStreamUrl.isNullOrBlank()) {
          val check = StreamUrlValidator.validateStreamUrl(initialStreamUrl)
          if (check is StreamUrlValidationResult.Valid) {
            add(
              0,
              AuthorizedPlaybackSource(
                id = "manual_launch_${check.normalizedUrl.hashCode()}",
                pluginId = "manual_authorized_url",
                pluginName = "Authorized Stream URL",
                label = "Authorized Stream (${check.format.displayName})",
                streamUrl = check.normalizedUrl,
                format = check.format,
                subtitleTracks = resolved.subtitleTracks,
                isAuthorized = true,
              ),
            )
          }
        }
      }.distinctBy { it.streamUrl }

      val extraSubtitles = buildList {
        addAll(resolved.subtitleTracks)
        if (!initialSubtitleUrl.isNullOrBlank()) {
          StreamUrlValidator.validateSubtitleUrl(initialSubtitleUrl)?.let { validSub ->
            add(
              AuthorizedSubtitleTrack(
                id = "launch_sub",
                label = "Authorized Subtitles",
                languageCode = "en",
                subtitleUrl = validSub,
                mimeType = StreamUrlValidator.inferSubtitleMimeType(validSub),
                isDefault = true,
              )
            )
          }
        }
      }.distinctBy { it.subtitleUrl }

      val selectedSource = combinedSources.firstOrNull()
      val startPos =
        if (resumeFromSaved && savedProgress?.shouldResume == true) savedProgress.positionMs else 0L

      _uiState.update {
        it.copy(
          media = media,
          currentSeasonNumber = resolvedSeason,
          currentEpisodeNumber = resolvedEpisodeNum,
          currentEpisode = currentEp,
          nextEpisode = nextEp,
          availableSources = combinedSources,
          activeSource = selectedSource,
          activeProviderPlugins = resolved.activeProviderPlugins,
          activeSubtitlePlugins = resolved.activeSubtitlePlugins,
          pluginSubtitles = extraSubtitles,
          savedProgress = savedProgress,
          isResolvingSources = false,
          resolverDiagnostics = resolved.diagnosticMessages,
          activePanel = if (selectedSource == null) PlayerPanel.SOURCES else PlayerPanel.NONE,
        )
      }

      if (selectedSource != null) {
        engine.prepare(
          source = selectedSource,
          extraSubtitles = extraSubtitles,
          startPositionMs = startPos,
          preferredQualityProfile = preferredQualityProfile,
          playWhenReady = true,
        )
      }

      if (providerIntegrationManager != null) {
        probeSourcesInBackground(media, resolvedSeason, resolvedEpisodeNum)
      }
    }
  }

  fun refreshAvailableSources() {
    val state = _uiState.value
    val media = state.media ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(isRefreshingSources = true) }
      val resolved =
        playbackSourceResolver.resolveSources(
          media = media,
          seasonNumber = state.currentSeasonNumber,
          episodeNumber = state.currentEpisodeNumber,
        )
      val mergedSources =
        (resolved.sources + state.availableSources).distinctBy { it.streamUrl }
      _uiState.update {
        it.copy(
          availableSources = mergedSources,
          activeProviderPlugins = resolved.activeProviderPlugins,
          activeSubtitlePlugins = resolved.activeSubtitlePlugins,
          resolverDiagnostics = resolved.diagnosticMessages,
          isRefreshingSources = false,
        )
      }
      if (providerIntegrationManager != null) {
        probeSourcesInBackground(media, state.currentSeasonNumber, state.currentEpisodeNumber)
      }
    }
  }

  private fun probeSourcesInBackground(
    media: MediaItem,
    seasonNumber: Int?,
    episodeNumber: Int?,
  ) {
    val manager = providerIntegrationManager ?: return
    viewModelScope.launch {
      val snapshot =
        runCatching {
          manager.resolveAndCheckSources(
            media = media,
            seasonNumber = seasonNumber,
            episodeNumber = episodeNumber,
          )
        }.getOrNull() ?: return@launch
      val mapByUrl = snapshot.candidates.associateBy { it.source.streamUrl }
      _uiState.update { current ->
        val merged =
          (snapshot.candidates.map { it.source } + current.availableSources)
            .distinctBy { it.streamUrl }
        current.copy(
          availableSources = merged,
          sourceStatusByUrl = current.sourceStatusByUrl + mapByUrl,
        )
      }
    }
  }

  private suspend fun resolveEpisodes(
    media: MediaItem,
    seasonNumber: Int?,
    episodeNumber: Int?,
  ): Pair<SeriesEpisode?, SeriesEpisode?> {
    if (media.type != MediaType.SERIES || seasonNumber == null || episodeNumber == null) {
      return null to null
    }
    var currentSeasonEpisodes = mediaRepository.observeEpisodes(media.id, seasonNumber).first()
    if (currentSeasonEpisodes.isEmpty()) {
      mediaRepository.loadSeasonEpisodes(media.id, seasonNumber)
      currentSeasonEpisodes = mediaRepository.observeEpisodes(media.id, seasonNumber).first()
    }
    val currentEp = currentSeasonEpisodes.firstOrNull { it.episodeNumber == episodeNumber }
    val nextInSeason =
      currentSeasonEpisodes
        .sortedBy { it.episodeNumber }
        .firstOrNull { it.episodeNumber > episodeNumber }
    if (nextInSeason != null) {
      return currentEp to nextInSeason
    }

    val seasons = mediaRepository.observeSeasons(media.id).first()
    val nextSeason =
      seasons.filter { it.seasonNumber > seasonNumber }.minByOrNull { it.seasonNumber }
    if (nextSeason != null) {
      var nextSeasonEpisodes =
        mediaRepository.observeEpisodes(media.id, nextSeason.seasonNumber).first()
      if (nextSeasonEpisodes.isEmpty()) {
        mediaRepository.loadSeasonEpisodes(media.id, nextSeason.seasonNumber)
        nextSeasonEpisodes =
          mediaRepository.observeEpisodes(media.id, nextSeason.seasonNumber).first()
      }
      val firstOfNext = nextSeasonEpisodes.minByOrNull { it.episodeNumber }
      return currentEp to firstOfNext
    }
    return currentEp to null
  }

  fun selectSource(source: AuthorizedPlaybackSource, resumeFromSaved: Boolean = true) {
    val state = _uiState.value
    val startPos =
      if (resumeFromSaved && state.savedProgress?.shouldResume == true) {
        state.savedProgress.positionMs
      } else {
        0L
      }
    lastReportedErrorMsg = null
    _uiState.update {
      it.copy(
        activeSource = source,
        activePanel = PlayerPanel.NONE,
        sourceInputError = null,
      )
    }
    engine.prepare(
      source = source,
      extraSubtitles = state.pluginSubtitles,
      startPositionMs = startPos,
      preferredQualityProfile = preferredQualityProfile,
      playWhenReady = true,
    )
  }

  fun launchAuthorizedUrl(rawStreamUrl: String, rawSubtitleUrl: String? = null) {
    when (val urlCheck = StreamUrlValidator.validateStreamUrl(rawStreamUrl)) {
      is StreamUrlValidationResult.Invalid -> {
        _uiState.update { it.copy(sourceInputError = urlCheck.reason) }
      }
      is StreamUrlValidationResult.Valid -> {
        val state = _uiState.value
        val subtitleList = buildList {
          addAll(state.pluginSubtitles)
          if (!rawSubtitleUrl.isNullOrBlank()) {
            val validSub = StreamUrlValidator.validateSubtitleUrl(rawSubtitleUrl)
            if (validSub == null) {
              _uiState.update {
                it.copy(sourceInputError = "Subtitle URL must be a valid HTTPS or content URI.")
              }
              return
            }
            add(
              AuthorizedSubtitleTrack(
                id = "custom_sub_${validSub.hashCode()}",
                label = "Loaded Subtitles",
                languageCode = "en",
                subtitleUrl = validSub,
                mimeType = StreamUrlValidator.inferSubtitleMimeType(validSub),
                isDefault = true,
              )
            )
          }
        }.distinctBy { it.subtitleUrl }

        val customSource =
          AuthorizedPlaybackSource(
            id = "authorized_url_${urlCheck.normalizedUrl.hashCode()}",
            pluginId = "authorized_stream_input",
            pluginName = "Authorized Stream",
            label = "Authorized ${urlCheck.format.displayName} Stream",
            streamUrl = urlCheck.normalizedUrl,
            format = urlCheck.format,
            subtitleTracks = subtitleList,
            isAuthorized = true,
          )
        val updatedSources =
          (listOf(customSource) + state.availableSources).distinctBy { it.streamUrl }
        val startPos =
          if (state.savedProgress?.shouldResume == true) state.savedProgress.positionMs else 0L

        lastReportedErrorMsg = null
        _uiState.update {
          it.copy(
            availableSources = updatedSources,
            activeSource = customSource,
            pluginSubtitles = subtitleList,
            activePanel = PlayerPanel.NONE,
            sourceInputError = null,
          )
        }
        engine.prepare(
          source = customSource,
          extraSubtitles = subtitleList,
          startPositionMs = startPos,
          preferredQualityProfile = preferredQualityProfile,
          playWhenReady = true,
        )
      }
    }
  }

  fun loadExternalSubtitle(rawSubtitleUrl: String, label: String = "External Subtitles", language: String = "en") {
    val validSub = StreamUrlValidator.validateSubtitleUrl(rawSubtitleUrl)
    if (validSub == null) {
      _uiState.update {
        it.copy(subtitleInputError = "Enter a valid HTTPS WebVTT (.vtt), SRT, or TTML subtitle URL.")
      }
      return
    }
    val track =
      AuthorizedSubtitleTrack(
        id = "ext_sub_${validSub.hashCode()}",
        label = label.ifBlank { "External Subtitles" },
        languageCode = language.ifBlank { "en" },
        subtitleUrl = validSub,
        mimeType = StreamUrlValidator.inferSubtitleMimeType(validSub),
        isDefault = true,
      )
    _uiState.update {
      it.copy(
        pluginSubtitles = (it.pluginSubtitles + track).distinctBy { s -> s.subtitleUrl },
        subtitleInputError = null,
      )
    }
    engine.addAndSelectSubtitleTrack(track)
  }

  fun togglePlayPause() {
    engine.togglePlayPause()
    persistProgressNow()
  }

  fun pausePlayback() {
    engine.pause()
    persistProgressNow()
  }

  fun seekTo(positionMs: Long) {
    engine.seekTo(positionMs)
    persistProgressNow()
  }

  fun seekBy(deltaMs: Long) {
    engine.seekBy(deltaMs)
    persistProgressNow()
  }

  fun retryPlayback() {
    lastReportedErrorMsg = null
    engine.retry()
  }

  fun selectAudioTrack(option: PlaybackTrackOption) {
    engine.selectAudioTrack(option)
    _uiState.update { it.copy(activePanel = PlayerPanel.NONE) }
  }

  fun selectSubtitleTrack(option: PlaybackTrackOption?) {
    engine.selectSubtitleTrack(option)
    _uiState.update { it.copy(activePanel = PlayerPanel.NONE) }
  }

  fun selectVideoQuality(option: PlaybackTrackOption?) {
    engine.selectVideoQuality(option)
    _uiState.update { it.copy(activePanel = PlayerPanel.NONE) }
  }

  fun cycleResizeMode() {
    _uiState.update { state ->
      val next =
        when (state.resizeMode) {
          PlayerResizeMode.FIT -> PlayerResizeMode.FILL
          PlayerResizeMode.FILL -> PlayerResizeMode.ZOOM
          PlayerResizeMode.ZOOM -> PlayerResizeMode.FIT
        }
      state.copy(resizeMode = next)
    }
  }

  fun toggleFullscreen() {
    _uiState.update { it.copy(isFullscreen = !it.isFullscreen) }
  }

  fun openPanel(panel: PlayerPanel) {
    _uiState.update {
      it.copy(
        activePanel = if (it.activePanel == panel) PlayerPanel.NONE else panel,
        sourceInputError = null,
        subtitleInputError = null,
      )
    }
  }

  fun closePanel() {
    _uiState.update { it.copy(activePanel = PlayerPanel.NONE) }
  }

  fun dismissUpNext() {
    _uiState.update { it.copy(upNextDismissed = true) }
  }

  fun playNextEpisode() {
    val state = _uiState.value
    val media = state.media ?: return
    val next = state.nextEpisode ?: return

    viewModelScope.launch {
      playbackProgressRepository.markCompleted(
        mediaId = media.id,
        seasonNumber = state.currentSeasonNumber,
        episodeNumber = state.currentEpisodeNumber,
        episodeTitle = state.currentEpisode?.name,
        durationMs = state.snapshot.durationMs,
      )
    }
    loadedKey = null
    loadPlayback(
      mediaId = media.id,
      seasonNumber = next.seasonNumber,
      episodeNumber = next.episodeNumber,
      initialStreamUrl = null,
      initialSubtitleUrl = null,
      resumeFromSaved = true,
    )
  }

  fun persistProgressNow() {
    val state = _uiState.value
    val media = state.media ?: return
    val source = state.activeSource ?: return
    val pos = state.snapshot.currentPositionMs
    val dur = state.snapshot.durationMs
    if (pos <= 0L && dur <= 0L) return

    viewModelScope.launch {
      playbackProgressRepository.saveProgress(
        mediaId = media.id,
        seasonNumber = state.currentSeasonNumber,
        episodeNumber = state.currentEpisodeNumber,
        episodeTitle = state.currentEpisode?.name,
        positionMs = pos,
        durationMs = dur,
        sourcePluginId = source.pluginId,
        sourcePluginName = source.pluginName,
        lastStreamUrl = source.streamUrl,
        lastFormat = source.format,
      )
    }
  }

  private fun startPeriodicProgressSaving() {
    progressSaveJob?.cancel()
    progressSaveJob =
      viewModelScope.launch {
        while (isActive) {
          delay(5_000L)
          if (_uiState.value.snapshot.isPlaying) {
            persistProgressNow()
          }
        }
      }
  }

  override fun onCleared() {
    progressSaveJob?.cancel()
    engine.release()
    super.onCleared()
  }

  companion object {
    fun formatTimestamp(ms: Long): String {
      val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
      val hours = totalSeconds / 3600L
      val minutes = (totalSeconds % 3600L) / 60L
      val seconds = totalSeconds % 60L
      return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
      } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
      }
    }
  }
}
