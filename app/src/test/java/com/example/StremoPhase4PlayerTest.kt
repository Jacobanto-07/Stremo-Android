package com.example

import android.content.Context
import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.mapper.EntityMappers.toDomain
import com.example.data.repository.PlaybackProgressRepositoryImpl
import com.example.data.repository.PluginRepositoryStoreImpl
import com.example.data.seed.SampleCatalogData
import com.example.database.StremoDatabase
import com.example.designsystem.theme.StremoTheme
import com.example.domain.model.AuthorizedPlaybackSource
import com.example.domain.model.AuthorizedSubtitleTrack
import com.example.domain.model.CatalogSortOption
import com.example.domain.model.MediaItem
import com.example.domain.model.MediaType
import com.example.domain.model.PlaybackProgress
import com.example.domain.model.PlaybackTrackOption
import com.example.domain.model.SeriesEpisode
import com.example.domain.model.SeriesSeason
import com.example.domain.model.StreamFormat
import com.example.domain.repository.CatalogSyncState
import com.example.domain.repository.MediaRepository
import com.example.domain.repository.PlaybackProgressRepository
import com.example.domain.repository.SettingsRepository
import com.example.domain.repository.UserSettings
import androidx.media3.exoplayer.source.SilenceMediaSource
import com.example.playback.Media3ExoPlayerEngine
import com.example.playback.PlaybackSourceResolver
import com.example.playback.PlayerSnapshot
import com.example.playback.PluginPlaybackSourceResolver
import com.example.playback.StreamUrlValidationResult
import com.example.playback.StreamUrlValidator
import com.example.playback.StremoPlayerEngine
import com.example.playback.StremoPlayerEngineFactory
import com.example.platform.DeviceAdaptation
import com.example.platform.StremoPlatformFormFactor
import com.example.plugin.DefaultPluginManifestClient
import com.example.ui.catalog.CatalogViewModel
import com.example.ui.catalog.MediaDetailScreen
import com.example.ui.home.HomeScreen
import com.example.ui.home.HomeViewModel
import com.example.ui.player.PlayerScreen
import com.example.ui.player.PlayerViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w1280dp-h800dp")
class StremoPhase4PlayerTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private lateinit var context: Context
  private lateinit var db: StremoDatabase

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    db =
      Room.inMemoryDatabaseBuilder(context, StremoDatabase::class.java)
        .allowMainThreadQueries()
        .build()
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun streamUrlValidatorEnforcesHttpsFormatsAndRejectsInsecureInputs() {
    val hls = StreamUrlValidator.validateStreamUrl("https://cdn.example.com/live/master.m3u8")
    assertTrue(hls is StreamUrlValidationResult.Valid)
    assertEquals(StreamFormat.HLS, (hls as StreamUrlValidationResult.Valid).format)

    val dash = StreamUrlValidator.validateStreamUrl("https://cdn.example.com/stream/manifest.mpd")
    assertTrue(dash is StreamUrlValidationResult.Valid)
    assertEquals(StreamFormat.DASH, (dash as StreamUrlValidationResult.Valid).format)

    val mp4 = StreamUrlValidator.validateStreamUrl("https://cdn.example.com/video/feature.mp4")
    assertTrue(mp4 is StreamUrlValidationResult.Valid)
    assertEquals(StreamFormat.PROGRESSIVE_MP4, (mp4 as StreamUrlValidationResult.Valid).format)

    assertTrue(
      StreamUrlValidator.validateStreamUrl("http://insecure.example.com/video.mp4")
        is StreamUrlValidationResult.Invalid
    )
    assertTrue(
      StreamUrlValidator.validateStreamUrl("https://bad.example.com/payload.dex")
        is StreamUrlValidationResult.Invalid
    )
    assertTrue(
      StreamUrlValidator.validateStreamUrl("https://user:pass@cdn.example.com/video.mp4")
        is StreamUrlValidationResult.Invalid
    )

    val vtt = StreamUrlValidator.validateSubtitleUrl("https://cdn.example.com/subs/en.vtt")
    assertNotNull(vtt)
    assertEquals(MimeTypes.TEXT_VTT, StreamUrlValidator.inferSubtitleMimeType(vtt!!))
    assertEquals(
      MimeTypes.APPLICATION_SUBRIP,
      StreamUrlValidator.inferSubtitleMimeType("https://cdn.example.com/subs/en.srt"),
    )
    assertNull(StreamUrlValidator.validateSubtitleUrl("http://insecure.example.com/subs.vtt"))
  }

  @Test
  fun pluginPlaybackSourceResolverQueriesActiveAuthorizedPluginsOnly() = runBlocking {
    val mockHttp =
      OkHttpClient.Builder()
        .addInterceptor { chain ->
          val req: Request = chain.request()
          val jsonBody =
            """
            {
              "authorizedIntegration": true,
              "sources": [
                {
                  "id": "src_dash_4k",
                  "label": "Authorized 4K DASH",
                  "streamUrl": "https://authorized.example.com/vod/manifest.mpd",
                  "format": "DASH",
                  "qualityLabel": "2160p",
                  "audioLanguages": ["en", "es"],
                  "isAuthorized": true
                },
                {
                  "id": "src_hls_hd",
                  "label": "Authorized 1080p HLS",
                  "streamUrl": "https://authorized.example.com/vod/master.m3u8",
                  "format": "HLS",
                  "qualityLabel": "1080p",
                  "isAuthorized": true
                }
              ]
            }
            """.trimIndent()
          Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(jsonBody.toResponseBody("application/json".toMediaType()))
            .build()
        }
        .build()

    val manifestClient = DefaultPluginManifestClient(context, mockHttp)
    val pluginStore = PluginRepositoryStoreImpl(db.pluginDao(), manifestClient)
    pluginStore.ensureSeeded()
    pluginStore.discoverAndRefreshAll()

    // Install & configure Media3 Playback Adapter + Subtitles Contract
    pluginStore.installPlugin("plugin_media3_source_adapter")
    pluginStore.updateTextField(
      "plugin_media3_source_adapter",
      "authorized_stream_endpoint",
      "https://authorized.example.com/resolver",
    )
    pluginStore.installPlugin("plugin_subtitles_contract")
    pluginStore.updateTextField(
      "plugin_subtitles_contract",
      "external_subtitle_url",
      "https://authorized.example.com/captions/en.vtt",
    )

    val resolver = PluginPlaybackSourceResolver(pluginStore, mockHttp)
    val media = SampleCatalogData.createSeedMediaEntities().first().toDomain()

    val resolved = resolver.resolveSources(media)
    assertEquals(2, resolved.sources.size)
    assertEquals(StreamFormat.DASH, resolved.sources[0].format)
    assertEquals(StreamFormat.HLS, resolved.sources[1].format)
    assertEquals(1, resolved.subtitleTracks.size)
    assertEquals("https://authorized.example.com/captions/en.vtt", resolved.subtitleTracks.first().subtitleUrl)

    // Disabling the stream adapter plugin immediately prevents source resolution
    pluginStore.toggleEnabledStatus("plugin_media3_source_adapter")
    val afterDisable = resolver.resolveSources(media)
    assertTrue(afterDisable.sources.isEmpty())
  }

  @Test
  fun playbackProgressRepositorySavesResumesAndCompletesInRoom() = runBlocking {
    val repo = PlaybackProgressRepositoryImpl(db.playbackDao())
    val movieId = "sample_aetheris_horizon"
    val seriesId = "sample_protocol_zero"

    repo.saveProgress(
      mediaId = movieId,
      seasonNumber = null,
      episodeNumber = null,
      episodeTitle = null,
      positionMs = 125_000L,
      durationMs = 600_000L,
      sourcePluginId = "plugin_media3_source_adapter",
      sourcePluginName = "Media3 Playback Adapter",
      lastStreamUrl = "https://authorized.example.com/movie.mp4",
      lastFormat = StreamFormat.PROGRESSIVE_MP4,
    )

    val movieProgress = repo.getProgressOnce(movieId)
    assertNotNull(movieProgress)
    assertTrue(movieProgress!!.shouldResume)
    assertEquals(125_000L, movieProgress.positionMs)

    repo.saveProgress(
      mediaId = seriesId,
      seasonNumber = 1,
      episodeNumber = 1,
      episodeTitle = "Cold Boot",
      positionMs = 45_000L,
      durationMs = 240_000L,
      sourcePluginId = "plugin_media3_source_adapter",
      sourcePluginName = "Media3 Playback Adapter",
      lastStreamUrl = "https://authorized.example.com/s1e1.m3u8",
      lastFormat = StreamFormat.HLS,
    )

    val resumeList = repo.observeResumeHistory().first()
    assertEquals(2, resumeList.size)

    repo.markCompleted(
      mediaId = movieId,
      seasonNumber = null,
      episodeNumber = null,
      episodeTitle = null,
      durationMs = 600_000L,
    )
    val completedMovie = repo.getProgressOnce(movieId)!!
    assertTrue(completedMovie.completed)
    assertFalse(completedMovie.shouldResume)
  }

  @Test
  fun mobilePlayerSupportsTouchControlsTracksSubtitlesQualityAndErrorRecovery() {
    val mediaRepo = FakePlayerMediaRepository()
    val progressRepo = PlaybackProgressRepositoryImpl(db.playbackDao())
    val manifestClient = DefaultPluginManifestClient(context, OkHttpClient())
    val pluginStore = PluginRepositoryStoreImpl(db.pluginDao(), manifestClient)
    val settingsRepo = FakePlayerSettingsRepository()
    val fakeEngine = FakeStremoPlayerEngine()

    val sourceResolver =
      object : PlaybackSourceResolver {
        override suspend fun resolveSources(
          media: MediaItem,
          seasonNumber: Int?,
          episodeNumber: Int?,
        ) =
          com.example.domain.model.ResolvedPlaybackSources(
            sources =
              listOf(
                AuthorizedPlaybackSource(
                  id = "src_primary_hls",
                  pluginId = "plugin_media3_source_adapter",
                  pluginName = "Media3 Playback Adapter",
                  label = "Primary Adaptive HLS",
                  streamUrl = "https://authorized.example.com/aetheris/master.m3u8",
                  format = StreamFormat.HLS,
                  qualityLabel = "1080p",
                )
              )
          )
      }

    val viewModel =
      PlayerViewModel(
        mediaRepository = mediaRepo,
        playbackProgressRepository = progressRepo,
        playbackSourceResolver = sourceResolver,
        pluginRepositoryStore = pluginStore,
        settingsRepository = settingsRepo,
        playerEngineFactory = object : StremoPlayerEngineFactory {
          override fun create(): StremoPlayerEngine = fakeEngine
        },
      )

    val mobileDevice =
      DeviceAdaptation(
        formFactor = StremoPlatformFormFactor.PHONE,
        widthSizeClass = WindowWidthSizeClass.Compact,
        isHardwareTv = false,
        isLandscape = false,
        hasTouchscreen = true,
        isFireTv = false,
      )

    composeTestRule.setContent {
      Box(modifier = Modifier.requiredSize(400.dp, 800.dp)) {
        StremoTheme(deviceAdaptation = mobileDevice) {
          PlayerScreen(
            mediaId = "sample_aetheris_horizon",
            onNavigateBack = {},
            onOpenPlugins = {},
            viewModel = viewModel,
          )
        }
      }
    }
    composeTestRule.waitForIdle()

    // Initial playback active
    assertEquals("https://authorized.example.com/aetheris/master.m3u8", fakeEngine.preparedSource?.streamUrl)
    composeTestRule.onNodeWithTag("player_play_pause_button").assertIsDisplayed()

    // Play/pause & seek +/-10s
    composeTestRule.onNodeWithTag("player_play_pause_button").performClick()
    assertFalse(fakeEngine.state.value.isPlaying)
    composeTestRule.onNodeWithTag("player_play_pause_button").performClick()
    assertTrue(fakeEngine.state.value.isPlaying)

    composeTestRule.onNodeWithTag("player_forward_button").performClick()
    assertEquals(10_000L, fakeEngine.state.value.currentPositionMs)
    composeTestRule.onNodeWithTag("player_rewind_button").performClick()
    assertEquals(0L, fakeEngine.state.value.currentPositionMs)

    // Audio track selection
    composeTestRule.onNodeWithTag("player_audio_button").performClick()
    composeTestRule.onNodeWithTag("audio_track_audio_es").performClick()
    assertEquals("audio_es", fakeEngine.selectedAudioId)

    // Subtitles drawer + external WebVTT load
    composeTestRule.onNodeWithTag("player_subtitles_button").performClick()
    composeTestRule
      .onNodeWithTag("player_subtitle_url_input")
      .performScrollTo()
      .performTextInput("https://authorized.example.com/subs/es.vtt")
    composeTestRule.onNodeWithTag("player_load_subtitle_button").performClick()
    assertEquals("https://authorized.example.com/subs/es.vtt", fakeEngine.loadedExternalSubtitleUrl)
    composeTestRule.onNodeWithTag("player_drawer_close").performClick()

    // Quality selection
    composeTestRule.onNodeWithTag("player_quality_button").performClick()
    composeTestRule.onNodeWithTag("quality_q_1080").performClick()
    assertEquals("1080p", fakeEngine.state.value.selectedQualityLabel)

    // Resize mode & Fullscreen toggle
    composeTestRule.onNodeWithTag("player_resize_button").performClick()
    assertEquals("Fill", viewModel.uiState.value.resizeMode.label)
    composeTestRule.onNodeWithTag("player_fullscreen_button").performClick()
    assertFalse(viewModel.uiState.value.isFullscreen)

    // Custom Authorized MP4 URL via Sources panel
    composeTestRule.onNodeWithTag("player_sources_button").performClick()
    composeTestRule
      .onNodeWithTag("player_custom_stream_input")
      .performScrollTo()
      .performTextInput("https://authorized.example.com/movie/alt.mp4")
    composeTestRule.onNodeWithTag("player_launch_custom_url_button").performClick()
    assertEquals("https://authorized.example.com/movie/alt.mp4", fakeEngine.preparedSource?.streamUrl)

    // Buffering & Network Error Recovery overlay
    fakeEngine.emitBuffering()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("player_buffering_indicator").assertIsDisplayed()

    fakeEngine.emitNetworkError()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("player_error_overlay").assertIsDisplayed()
    composeTestRule.onNodeWithTag("player_retry_button").performClick()
    assertNull(fakeEngine.state.value.errorMessage)
    assertTrue(fakeEngine.retryCount > 0)
  }

  @Test
  fun tvAndFirestickDpadControlsAndUpNextEpisodeTransitionWork() {
    val mediaRepo = FakePlayerMediaRepository()
    val progressRepo = PlaybackProgressRepositoryImpl(db.playbackDao())
    runBlocking {
      progressRepo.saveProgress(
        mediaId = "sample_protocol_zero",
        seasonNumber = 1,
        episodeNumber = 1,
        episodeTitle = "Cold Boot",
        positionMs = 60_000L,
        durationMs = 600_000L,
        sourcePluginId = "plugin_media3_source_adapter",
        sourcePluginName = "Media3 Playback Adapter",
        lastStreamUrl = "https://authorized.example.com/pz/s1e1.m3u8",
        lastFormat = StreamFormat.HLS,
      )
    }

    val manifestClient = DefaultPluginManifestClient(context, OkHttpClient())
    val pluginStore = PluginRepositoryStoreImpl(db.pluginDao(), manifestClient)
    val settingsRepo = FakePlayerSettingsRepository()
    val fakeEngine = FakeStremoPlayerEngine()

    val sourceResolver =
      object : PlaybackSourceResolver {
        override suspend fun resolveSources(
          media: MediaItem,
          seasonNumber: Int?,
          episodeNumber: Int?,
        ) =
          com.example.domain.model.ResolvedPlaybackSources(
            sources =
              listOf(
                AuthorizedPlaybackSource(
                  id = "src_series_ep_${episodeNumber ?: 1}",
                  pluginId = "plugin_media3_source_adapter",
                  pluginName = "Media3 Playback Adapter",
                  label = "Authorized Episode Stream S${seasonNumber ?: 1}E${episodeNumber ?: 1}",
                  streamUrl = "https://authorized.example.com/pz/s${seasonNumber ?: 1}e${episodeNumber ?: 1}.m3u8",
                  format = StreamFormat.HLS,
                )
              )
          )
      }

    val viewModel =
      PlayerViewModel(
        mediaRepository = mediaRepo,
        playbackProgressRepository = progressRepo,
        playbackSourceResolver = sourceResolver,
        pluginRepositoryStore = pluginStore,
        settingsRepository = settingsRepo,
        playerEngineFactory = object : StremoPlayerEngineFactory {
          override fun create(): StremoPlayerEngine = fakeEngine
        },
      )

    val fireTvDevice =
      DeviceAdaptation(
        formFactor = StremoPlatformFormFactor.TV,
        widthSizeClass = WindowWidthSizeClass.Expanded,
        isHardwareTv = true,
        isLandscape = true,
        hasTouchscreen = false,
        isFireTv = true,
      )

    composeTestRule.setContent {
      Box(modifier = Modifier.requiredSize(1280.dp, 720.dp)) {
        StremoTheme(deviceAdaptation = fireTvDevice) {
          PlayerScreen(
            mediaId = "sample_protocol_zero",
            seasonNumber = 1,
            episodeNumber = 1,
            resumeFromSaved = true,
            onNavigateBack = {},
            onOpenPlugins = {},
            viewModel = viewModel,
          )
        }
      }
    }
    composeTestRule.waitForIdle()

    // Resumed at saved 60,000ms Room position
    assertEquals(60_000L, fakeEngine.state.value.currentPositionMs)

    // Firestick media remote key events on the focused control
    composeTestRule
      .onNodeWithTag("player_play_pause_button")
      .performKeyDown(AndroidKeyEvent.KEYCODE_MEDIA_FAST_FORWARD)
    assertEquals(70_000L, fakeEngine.state.value.currentPositionMs)

    composeTestRule
      .onNodeWithTag("player_play_pause_button")
      .performKeyDown(AndroidKeyEvent.KEYCODE_MEDIA_REWIND)
    assertEquals(60_000L, fakeEngine.state.value.currentPositionMs)

    composeTestRule
      .onNodeWithTag("player_play_pause_button")
      .performKeyDown(AndroidKeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
    assertFalse(fakeEngine.state.value.isPlaying)

    // Up Next Episode overlay triggers near end and advances to S1E2
    fakeEngine.emitNearEnd()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("player_up_next_overlay").assertIsDisplayed()
    composeTestRule.onNodeWithTag("player_up_next_play_button").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()

    assertEquals(2, viewModel.uiState.value.currentEpisodeNumber)
    assertEquals("https://authorized.example.com/pz/s1e2.m3u8", fakeEngine.preparedSource?.streamUrl)
  }

  @Test
  fun homeContinueWatchingShelfDisplaysAndResumesSavedProgress() {
    val mediaRepo = FakePlayerMediaRepository()
    val settingsRepo = FakePlayerSettingsRepository()
    val progressRepo = PlaybackProgressRepositoryImpl(db.playbackDao())

    runBlocking {
      progressRepo.saveProgress(
        mediaId = "sample_protocol_zero",
        seasonNumber = 1,
        episodeNumber = 1,
        episodeTitle = "Cold Boot",
        positionMs = 95_000L,
        durationMs = 600_000L,
        sourcePluginId = "plugin_media3_source_adapter",
        sourcePluginName = "Media3 Playback Adapter",
        lastStreamUrl = "https://authorized.example.com/pz/s1e1.m3u8",
        lastFormat = StreamFormat.HLS,
      )
    }

    val homeViewModel = HomeViewModel(mediaRepo, settingsRepo, progressRepo)
    val tabletDevice =
      DeviceAdaptation(
        formFactor = StremoPlatformFormFactor.TABLET,
        widthSizeClass = WindowWidthSizeClass.Expanded,
        isHardwareTv = false,
        isLandscape = true,
        hasTouchscreen = true,
        isFireTv = false,
      )

    var resumedArgs: Triple<String, Int?, Int?>? = null

    composeTestRule.setContent {
      Box(modifier = Modifier.requiredSize(1024.dp, 768.dp)) {
        StremoTheme(deviceAdaptation = tabletDevice) {
          HomeScreen(
            onOpenSearch = {},
            onOpenMediaDetail = {},
            onOpenMoviesSection = {},
            onOpenSeriesSection = {},
            onResumeMedia = { id, s, e -> resumedArgs = Triple(id, s, e) },
            viewModel = homeViewModel,
          )
        }
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("home_continue_watching_shelf").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("continue_card_sample_protocol_zero_s1_e1").performClick()
    assertEquals(Triple("sample_protocol_zero", 1, 1), resumedArgs)
  }

  @Test
  fun mediaDetailScreenShowsSavedResumeButtonAndStreamingReadiness() {
    val mediaRepo = FakePlayerMediaRepository()
    val settingsRepo = FakePlayerSettingsRepository()
    val progressRepo = PlaybackProgressRepositoryImpl(db.playbackDao())
    val manifestClient = DefaultPluginManifestClient(context, OkHttpClient())
    val pluginStore = PluginRepositoryStoreImpl(db.pluginDao(), manifestClient)

    runBlocking {
      progressRepo.saveProgress(
        mediaId = "sample_protocol_zero",
        seasonNumber = 1,
        episodeNumber = 1,
        episodeTitle = "Cold Boot",
        positionMs = 95_000L,
        durationMs = 600_000L,
        sourcePluginId = "plugin_media3_source_adapter",
        sourcePluginName = "Media3 Playback Adapter",
        lastStreamUrl = "https://authorized.example.com/pz/s1e1.m3u8",
        lastFormat = StreamFormat.HLS,
      )
    }

    val catalogViewModel = CatalogViewModel(mediaRepo, settingsRepo, progressRepo, pluginStore)
    val tabletDevice =
      DeviceAdaptation(
        formFactor = StremoPlatformFormFactor.TABLET,
        widthSizeClass = WindowWidthSizeClass.Expanded,
        isHardwareTv = false,
        isLandscape = true,
        hasTouchscreen = true,
        isFireTv = false,
      )

    var playedArgs: Triple<String, Int?, Int?>? = null

    composeTestRule.setContent {
      Box(modifier = Modifier.requiredSize(1024.dp, 768.dp)) {
        StremoTheme(deviceAdaptation = tabletDevice) {
          MediaDetailScreen(
            mediaId = "sample_protocol_zero",
            onNavigateBack = {},
            onPlayMedia = { id, s, e, _ -> playedArgs = Triple(id, s, e) },
            viewModel = catalogViewModel,
          )
        }
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("detail_play_button").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Resume S1E1 (01:35)").assertIsDisplayed()
    composeTestRule.onNodeWithTag("detail_restart_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("detail_play_button").performClick()
    assertEquals(Triple("sample_protocol_zero", 1, 1), playedArgs)
    composeTestRule.onNodeWithTag("detail_sources_section").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun mediaDetailScreenShowsMovieResumeAndWatchNowWhenCompleted() {
    val mediaRepo = FakePlayerMediaRepository()
    val settingsRepo = FakePlayerSettingsRepository()
    val progressRepo = PlaybackProgressRepositoryImpl(db.playbackDao())
    val manifestClient = DefaultPluginManifestClient(context, OkHttpClient())
    val pluginStore = PluginRepositoryStoreImpl(db.pluginDao(), manifestClient)

    runBlocking {
      progressRepo.saveProgress(
        mediaId = "sample_aetheris_horizon",
        seasonNumber = null,
        episodeNumber = null,
        episodeTitle = null,
        positionMs = 95_000L,
        durationMs = 600_000L,
        sourcePluginId = "plugin_media3_source_adapter",
        sourcePluginName = "Media3 Playback Adapter",
        lastStreamUrl = "https://authorized.example.com/aetheris/master.m3u8",
        lastFormat = StreamFormat.HLS,
      )
    }

    val catalogViewModel = CatalogViewModel(mediaRepo, settingsRepo, progressRepo, pluginStore)
    val tabletDevice =
      DeviceAdaptation(
        formFactor = StremoPlatformFormFactor.TABLET,
        widthSizeClass = WindowWidthSizeClass.Expanded,
        isHardwareTv = false,
        isLandscape = true,
        hasTouchscreen = true,
        isFireTv = false,
      )

    composeTestRule.setContent {
      Box(modifier = Modifier.requiredSize(1024.dp, 768.dp)) {
        StremoTheme(deviceAdaptation = tabletDevice) {
          MediaDetailScreen(
            mediaId = "sample_aetheris_horizon",
            onNavigateBack = {},
            onPlayMedia = { _, _, _, _ -> },
            viewModel = catalogViewModel,
          )
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("detail_play_button").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Resume (01:35)").assertIsDisplayed()
    composeTestRule.onNodeWithTag("detail_resume_progress").assertIsDisplayed()

    runBlocking {
      progressRepo.markCompleted(
        mediaId = "sample_aetheris_horizon",
        seasonNumber = null,
        episodeNumber = null,
        episodeTitle = null,
        durationMs = 600_000L,
      )
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Watch Now").assertIsDisplayed()
  }

  @Test
  @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
  fun media3ExoPlayerEngineHandlesRetryAndSubtitleExceptionsWithRedactionAndRollback() {
    val engine = Media3ExoPlayerEngine(context)
    try {
      var mode = "ok"
      val seenSubtitlesOnRetry = mutableListOf<List<String>>()
      engine.mediaSourceCreator = { _, subtitles ->
        when (mode) {
          "throw_retry" ->
            throw IllegalStateException("Retry failed for https://provider.example/x?api_key=RETRY_SECRET_99")
          "throw_sub" ->
            throw IllegalArgumentException("Subtitle auth rejected Bearer SUB_TOKEN_42")
          else -> {
            seenSubtitlesOnRetry += subtitles.map { it.subtitleUrl }
            SilenceMediaSource(60_000_000L)
          }
        }
      }

      val initialSubtitle =
        AuthorizedSubtitleTrack(
          id = "sub_init",
          label = "English",
          languageCode = "en",
          subtitleUrl = "https://cdn.example.com/en.vtt",
        )
      val source =
        AuthorizedPlaybackSource(
          id = "src_test",
          pluginId = "plugin_media3_source_adapter",
          pluginName = "Media3 Playback Adapter",
          label = "Authorized Test Stream",
          streamUrl = "https://cdn.example.com/master.m3u8",
          format = StreamFormat.HLS,
          subtitleTracks = listOf(initialSubtitle),
        )

      engine.prepare(
        source = source,
        extraSubtitles = emptyList(),
        startPositionMs = 0L,
        preferredQualityProfile = "Auto (Up to 4K HDR)",
        playWhenReady = false,
      )
      assertNull(engine.state.value.errorMessage)

      mode = "throw_retry"
      engine.retry()
      val retryState = engine.state.value
      assertFalse(retryState.isPlaying)
      assertFalse(retryState.isBuffering)
      assertFalse(retryState.isNetworkError)
      assertEquals("Unable to Retry Playback", retryState.errorTitle)
      val retryMsg = requireNotNull(retryState.errorMessage)
      assertFalse(retryMsg.contains("RETRY_SECRET_99"))
      assertTrue(retryMsg.contains("api_key=[REDACTED]"))

      mode = "throw_sub"
      val badSubtitle =
        AuthorizedSubtitleTrack(
          id = "sub_bad",
          label = "Broken",
          languageCode = "fr",
          subtitleUrl = "https://cdn.example.com/broken.vtt",
        )
      engine.addAndSelectSubtitleTrack(badSubtitle)
      val subState = engine.state.value
      assertFalse(subState.isPlaying)
      assertFalse(subState.isBuffering)
      assertFalse(subState.isNetworkError)
      assertEquals("Unable to Load Subtitles", subState.errorTitle)
      val subMsg = requireNotNull(subState.errorMessage)
      assertFalse(subMsg.contains("SUB_TOKEN_42"))
      assertTrue(subMsg.contains("Bearer [REDACTED]"))

      // Confirm broken subtitle was rolled back before subsequent retry
      mode = "ok"
      engine.retry()
      assertNull(engine.state.value.errorMessage)
      assertEquals(listOf("https://cdn.example.com/en.vtt"), seenSubtitlesOnRetry.last())
    } finally {
      engine.release()
    }
  }
}

@OptIn(ExperimentalTestApi::class)
private fun androidx.compose.ui.test.SemanticsNodeInteraction.performKeyDown(androidKeyCode: Int) {
  val key =
    when (androidKeyCode) {
      AndroidKeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> Key.MediaPlayPause
      AndroidKeyEvent.KEYCODE_MEDIA_REWIND -> Key.MediaRewind
      AndroidKeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> Key.MediaFastForward
      AndroidKeyEvent.KEYCODE_DPAD_RIGHT -> Key.DirectionRight
      AndroidKeyEvent.KEYCODE_DPAD_LEFT -> Key.DirectionLeft
      AndroidKeyEvent.KEYCODE_DPAD_CENTER -> Key.DirectionCenter
      else -> Key(androidKeyCode)
    }
  this.requestFocus()
  this.performKeyInput { pressKey(key) }
}

private class FakeStremoPlayerEngine : StremoPlayerEngine {
  override val exoPlayer: ExoPlayer? = null

  private val defaultAudio =
    listOf(
      PlaybackTrackOption("audio_en", 0, 0, "English (Original)", "en", "AAC 2.0", isSelected = true),
      PlaybackTrackOption("audio_es", 0, 1, "Spanish", "es", "AC3 5.1", isSelected = false),
    )
  private val defaultSubs =
    listOf(
      PlaybackTrackOption("sub_en", 1, 0, "English", "en", "WebVTT", isSelected = false),
    )
  private val defaultQualities =
    listOf(
      PlaybackTrackOption("q_1080", 2, 0, "1080p", detail = "1920x1080 • 6.0 Mbps", height = 1080, bitrateBps = 6_000_000),
      PlaybackTrackOption("q_720", 2, 1, "720p", detail = "1280x720 • 3.2 Mbps", height = 720, bitrateBps = 3_200_000),
    )

  private val _state = MutableStateFlow(PlayerSnapshot())
  override val state: StateFlow<PlayerSnapshot> = _state.asStateFlow()

  var preparedSource: AuthorizedPlaybackSource? = null
  var selectedAudioId: String? = null
  var loadedExternalSubtitleUrl: String? = null
  var retryCount: Int = 0

  override fun prepare(
    source: AuthorizedPlaybackSource,
    extraSubtitles: List<AuthorizedSubtitleTrack>,
    startPositionMs: Long,
    preferredQualityProfile: String,
    playWhenReady: Boolean,
  ) {
    preparedSource = source
    val subs =
      defaultSubs +
        extraSubtitles.mapIndexed { idx, s ->
          PlaybackTrackOption("ext_$idx", 1, idx + 1, s.label, s.languageCode, "External")
        }
    _state.value =
      PlayerSnapshot(
        isPlaying = playWhenReady,
        isBuffering = false,
        hasEnded = false,
        playbackState = Player.STATE_READY,
        currentPositionMs = startPositionMs,
        durationMs = 600_000L,
        videoWidth = 1920,
        videoHeight = 1080,
        audioTracks = defaultAudio,
        subtitleTracks = subs,
        videoQualities = defaultQualities,
        selectedQualityLabel = "Auto",
      )
  }

  override fun play() {
    _state.value = _state.value.copy(isPlaying = true)
  }

  override fun pause() {
    _state.value = _state.value.copy(isPlaying = false)
  }

  override fun togglePlayPause() {
    _state.value = _state.value.copy(isPlaying = !_state.value.isPlaying)
  }

  override fun seekTo(positionMs: Long) {
    val clamped = positionMs.coerceIn(0L, _state.value.durationMs)
    _state.value = _state.value.copy(currentPositionMs = clamped)
  }

  override fun seekBy(deltaMs: Long) {
    seekTo(_state.value.currentPositionMs + deltaMs)
  }

  override fun retry() {
    retryCount++
    _state.value =
      _state.value.copy(
        errorTitle = null,
        errorMessage = null,
        isNetworkError = false,
        isBuffering = false,
        isPlaying = true,
      )
  }

  override fun selectAudioTrack(option: PlaybackTrackOption) {
    selectedAudioId = option.id
    _state.value =
      _state.value.copy(
        audioTracks = _state.value.audioTracks.map { it.copy(isSelected = it.id == option.id) }
      )
  }

  override fun selectSubtitleTrack(option: PlaybackTrackOption?) {
    _state.value =
      _state.value.copy(
        subtitlesDisabled = option == null,
        subtitleTracks = _state.value.subtitleTracks.map { it.copy(isSelected = it.id == option?.id) },
      )
  }

  override fun addAndSelectSubtitleTrack(track: AuthorizedSubtitleTrack) {
    loadedExternalSubtitleUrl = track.subtitleUrl
    val newOpt =
      PlaybackTrackOption(
        id = track.id,
        groupIndex = 1,
        trackIndex = _state.value.subtitleTracks.size,
        label = track.label,
        language = track.languageCode,
        detail = "External",
        isSelected = true,
      )
    _state.value =
      _state.value.copy(
        subtitlesDisabled = false,
        subtitleTracks =
          _state.value.subtitleTracks.map { it.copy(isSelected = false) } + newOpt,
      )
  }

  override fun selectVideoQuality(option: PlaybackTrackOption?) {
    _state.value =
      _state.value.copy(
        videoQualities = _state.value.videoQualities.map { it.copy(isSelected = it.id == option?.id) },
        selectedQualityLabel = option?.label ?: "Auto",
      )
  }

  fun emitBuffering() {
    _state.value = _state.value.copy(isBuffering = true, errorMessage = null)
  }

  fun emitNetworkError() {
    _state.value =
      _state.value.copy(
        isBuffering = false,
        isPlaying = false,
        isNetworkError = true,
        errorTitle = "Network Connection Issue",
        errorMessage = "Unable to reach the authorized streaming server.",
      )
  }

  fun emitNearEnd() {
    _state.value =
      _state.value.copy(
        durationMs = 600_000L,
        currentPositionMs = 592_000L,
      )
  }

  override fun release() = Unit
}

private class FakePlayerMediaRepository : MediaRepository {
  private val itemsFlow =
    MutableStateFlow(SampleCatalogData.createSeedMediaEntities().map { it.toDomain() })
  private val historyIdsFlow = MutableStateFlow<List<String>>(emptyList())
  private val seedSeasonsAndEpisodes = SampleCatalogData.createSampleSeasonsAndEpisodes()
  private val _syncState = MutableStateFlow(CatalogSyncState())

  override val syncState: StateFlow<CatalogSyncState> = _syncState.asStateFlow()

  override fun observeAllMedia(): Flow<List<MediaItem>> = itemsFlow
  override fun observeMediaByType(type: MediaType): Flow<List<MediaItem>> =
    itemsFlow.map { list -> list.filter { it.type == type } }
  override fun observeLibraryMedia(): Flow<List<MediaItem>> = observeWatchlistMedia()
  override fun observeWatchlistMedia(): Flow<List<MediaItem>> =
    itemsFlow.map { list -> list.filter { it.isInWatchlist || it.isInLibrary } }
  override fun observeFavoriteMedia(): Flow<List<MediaItem>> =
    itemsFlow.map { list -> list.filter { it.isFavorite } }
  override fun observeRecentlyViewedMedia(): Flow<List<MediaItem>> =
    historyIdsFlow.map { ids ->
      val byId = itemsFlow.value.associateBy { it.id }
      ids.mapNotNull { byId[it] }
    }
  override fun observeMediaById(id: String): Flow<MediaItem?> =
    itemsFlow.map { list -> list.firstOrNull { it.id == id } }
  override fun searchMedia(query: String): Flow<List<MediaItem>> = itemsFlow
  override fun observeSeasons(seriesId: String): Flow<List<SeriesSeason>> =
    MutableStateFlow(
      seedSeasonsAndEpisodes.first.filter { it.seriesId == seriesId }.map { it.toDomain() }
    )
  override fun observeEpisodes(seriesId: String, seasonNumber: Int): Flow<List<SeriesEpisode>> =
    MutableStateFlow(
      seedSeasonsAndEpisodes.second
        .filter { it.seriesId == seriesId && it.seasonNumber == seasonNumber }
        .map { it.toDomain() }
    )
  override suspend fun toggleLibrary(mediaId: String) = toggleWatchlist(mediaId)
  override suspend fun toggleWatchlist(mediaId: String) = Unit
  override suspend fun toggleFavorite(mediaId: String) = Unit
  override suspend fun recordRecentlyViewed(mediaId: String) {
    historyIdsFlow.value = listOf(mediaId) + historyIdsFlow.value.filterNot { it == mediaId }
  }
  override suspend fun removeRecentlyViewed(mediaId: String) = Unit
  override suspend fun clearRecentlyViewed() = Unit
  override suspend fun ensureSeeded() = Unit
  override suspend fun syncHomeCatalog(forceRefresh: Boolean) = Unit
  override suspend fun refreshMediaDetail(mediaId: String) = Unit
  override suspend fun loadSeasonEpisodes(seriesId: String, seasonNumber: Int) = Unit
  override suspend fun searchTmdbRemote(query: String): List<MediaItem> = emptyList()
  override suspend fun discoverRemote(
    type: MediaType?,
    genreName: String?,
    sortBy: CatalogSortOption,
    minRating: Double?,
  ): List<MediaItem> = emptyList()
}

private class FakePlayerSettingsRepository : SettingsRepository {
  private val flow = MutableStateFlow(UserSettings())
  override fun observeSettings(): Flow<UserSettings> = flow
  override suspend fun setPreviewTvMode(enabled: Boolean) = Unit
  override suspend fun setShowSampleBadges(enabled: Boolean) = Unit
  override suspend fun setHighContrastFocusRing(enabled: Boolean) = Unit
  override suspend fun setPreferredMetadataLanguage(language: String) = Unit
  override suspend fun setMedia3PlaceholderQuality(quality: String) = Unit
  override suspend fun ensureInitialized() = Unit
}
