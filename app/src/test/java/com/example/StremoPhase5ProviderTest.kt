package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.remote.tmdb.TmdbApiService
import com.example.data.repository.MediaRepositoryImpl
import com.example.data.repository.PlaybackProgressRepositoryImpl
import com.example.data.repository.PluginRepositoryStoreImpl
import com.example.data.repository.SettingsRepositoryImpl
import com.example.data.seed.SamplePluginData
import com.example.database.StremoDatabase
import com.example.database.entity.PluginEntity
import com.example.database.entity.PluginRepositoryEntity
import com.example.designsystem.theme.StremoTheme
import com.example.domain.model.AuthorizedPlaybackSource
import com.example.domain.model.AuthorizedSubtitleTrack
import com.example.domain.model.MediaItem
import com.example.domain.model.MediaType
import com.example.domain.model.PluginCategory
import com.example.domain.model.PluginConfigField
import com.example.domain.model.PluginConfiguration
import com.example.domain.model.PluginInstallState
import com.example.domain.model.PluginStatus
import com.example.domain.model.ProviderCatalogSyncSummary
import com.example.domain.model.ProviderSourceCandidate
import com.example.domain.model.RepositorySyncStatus
import com.example.domain.model.RepositoryTrustTier
import com.example.domain.model.SourceAvailabilityStatus
import com.example.domain.model.StreamFormat
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import com.example.platform.DeviceAdaptation
import com.example.platform.StremoPlatformFormFactor
import com.example.playback.PlaybackSourceResolver
import com.example.playback.PlayerSnapshot
import com.example.playback.PluginPlaybackSourceResolver
import com.example.playback.StremoPlayerEngine
import com.example.playback.StremoPlayerEngineFactory
import com.example.plugin.DefaultPluginManifestClient
import com.example.plugin.ManifestFetchResult
import com.example.plugin.PluginManifestClient
import com.example.plugin.EndpointAvailabilityCheck
import com.example.provider.DefaultProviderCatalogClient
import com.example.provider.DefaultProviderIntegrationManager
import com.example.provider.ProviderCatalogClient
import com.example.provider.ProviderCatalogFetchResult
import com.example.provider.ProviderIntegrationManager
import com.example.provider.ProviderSourcesSnapshot
import com.example.ui.catalog.CatalogViewModel
import com.example.ui.catalog.MediaDetailScreen
import com.example.ui.player.PlayerScreen
import com.example.ui.player.PlayerViewModel
import com.example.ui.plugins.PluginDetailScreen
import com.example.ui.plugins.PluginsScreen
import com.example.ui.plugins.PluginsViewModel
import java.lang.reflect.Proxy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w1280dp-h800dp")
class StremoPhase5ProviderTest {

  @get:Rule val composeRule = createComposeRule()

  private lateinit var context: Context
  private lateinit var db: StremoDatabase
  private lateinit var dbExecutor: java.util.concurrent.ExecutorService
  private val json = Json { encodeDefaults = true }

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    dbExecutor = java.util.concurrent.Executors.newFixedThreadPool(4)
    db =
      Room.inMemoryDatabaseBuilder(context, StremoDatabase::class.java)
        .allowMainThreadQueries()
        .setQueryExecutor(dbExecutor)
        .setTransactionExecutor(dbExecutor)
        .build()
  }

  @After
  fun tearDown() {
    db.close()
    dbExecutor.shutdownNow()
  }

  private fun fakeTmdbApi(): TmdbApiService =
    Proxy.newProxyInstance(
      TmdbApiService::class.java.classLoader,
      arrayOf(TmdbApiService::class.java),
    ) { _, _, _ -> throw UnsupportedOperationException("No TMDB calls in Phase 5 unit tests") }
      as TmdbApiService

  private fun buildMockHttp(handler: (okhttp3.Request) -> Response): OkHttpClient =
    OkHttpClient.Builder()
      .addInterceptor(Interceptor { chain -> handler(chain.request()) })
      .build()

  private fun jsonResponse(request: okhttp3.Request, body: String, code: Int = 200): Response =
    Response.Builder()
      .request(request)
      .protocol(Protocol.HTTP_1_1)
      .code(code)
      .message(if (code in 200..299) "OK" else "Error")
      .body(body.toResponseBody("application/json".toMediaType()))
      .build()

  private fun emptyResponse(request: okhttp3.Request, code: Int): Response =
    Response.Builder()
      .request(request)
      .protocol(Protocol.HTTP_1_1)
      .code(code)
      .message("Status $code")
      .body("".toResponseBody("text/plain".toMediaType()))
      .build()

  private fun fakeEngineFactory(): StremoPlayerEngineFactory =
    object : StremoPlayerEngineFactory {
      override fun create(): StremoPlayerEngine =
        object : StremoPlayerEngine {
          private val _state = MutableStateFlow(PlayerSnapshot())
          override val state: StateFlow<PlayerSnapshot> = _state.asStateFlow()
          override val exoPlayer = null
          override fun prepare(
            source: AuthorizedPlaybackSource,
            extraSubtitles: List<AuthorizedSubtitleTrack>,
            startPositionMs: Long,
            preferredQualityProfile: String,
            playWhenReady: Boolean,
          ) {
            _state.value =
              _state.value.copy(
                isPlaying = playWhenReady,
                currentPositionMs = startPositionMs,
                durationMs = 120_000L,
              )
          }
          override fun play() { _state.value = _state.value.copy(isPlaying = true) }
          override fun pause() { _state.value = _state.value.copy(isPlaying = false) }
          override fun togglePlayPause() {
            _state.value = _state.value.copy(isPlaying = !_state.value.isPlaying)
          }
          override fun seekTo(positionMs: Long) {
            _state.value = _state.value.copy(currentPositionMs = positionMs)
          }
          override fun seekBy(deltaMs: Long) {
            _state.value = _state.value.copy(currentPositionMs = (_state.value.currentPositionMs + deltaMs).coerceAtLeast(0L))
          }
          override fun retry() = Unit
          override fun selectAudioTrack(option: com.example.domain.model.PlaybackTrackOption) = Unit
          override fun selectSubtitleTrack(option: com.example.domain.model.PlaybackTrackOption?) = Unit
          override fun addAndSelectSubtitleTrack(track: AuthorizedSubtitleTrack) = Unit
          override fun selectVideoQuality(option: com.example.domain.model.PlaybackTrackOption?) = Unit
          override fun release() = Unit
        }
    }

  @Test
  fun providerCatalogClientValidatesSecurityAndProbesAvailability() = runBlocking {
    val mockHttp = buildMockHttp { req ->
      when (req.url.toString()) {
        "https://provider.example/unauthorized.json" ->
          jsonResponse(req, """{"authorizedIntegration":false,"providerName":"Rogue","items":[]}""")
        "https://provider.example/valid.json" ->
          jsonResponse(
            req,
            """
            {
              "authorizedIntegration": true,
              "providerName": "Licensed Cinema Feed",
              "items": [
                {
                  "id": "prov_movie_1",
                  "title": "Orbital Dawn",
                  "type": "MOVIE",
                  "releaseDate": "2026-04-10",
                  "durationMinutes": 114,
                  "rating": 8.4,
                  "genres": ["Sci-Fi", "Drama"],
                  "cast": [{"id": 10, "name": "Elena Vance", "character": "Cmdr. Reyes"}],
                  "sources": [
                    {
                      "id": "src_4k",
                      "label": "4K Adaptive DASH",
                      "streamUrl": "https://cdn.example/orbital/manifest.mpd",
                      "format": "DASH",
                      "qualityLabel": "2160p HDR",
                      "isAuthorized": true
                    }
                  ]
                }
              ]
            }
            """.trimIndent(),
          )
        "https://cdn.example/ready.m3u8" -> emptyResponse(req, 200)
        "https://cdn.example/head_blocked.m3u8" -> emptyResponse(req, 405)
        "https://cdn.example/auth_required.mp4" -> emptyResponse(req, 403)
        "https://cdn.example/missing.mpd" -> emptyResponse(req, 404)
        else -> emptyResponse(req, 404)
      }
    }

    val client = DefaultProviderCatalogClient(mockHttp)

    // Blocks insecure HTTP and executables
    assertTrue(client.fetchAndValidateCatalog("http://provider.example/valid.json") is ProviderCatalogFetchResult.Failure)
    assertTrue(client.fetchAndValidateCatalog("https://provider.example/plugin.apk") is ProviderCatalogFetchResult.Failure)
    assertTrue(client.fetchAndValidateCatalog("https://user:pass@provider.example/valid.json") is ProviderCatalogFetchResult.Failure)

    // Blocks unauthorizedIntegration == false
    val unauth = client.fetchAndValidateCatalog("https://provider.example/unauthorized.json")
    assertTrue(unauth is ProviderCatalogFetchResult.Failure)
    assertTrue((unauth as ProviderCatalogFetchResult.Failure).reason.contains("authorizedIntegration"))

    // Accepts valid HTTPS JSON feed
    val valid = client.fetchAndValidateCatalog("https://provider.example/valid.json")
    assertTrue(valid is ProviderCatalogFetchResult.Success)
    assertEquals(1, (valid as ProviderCatalogFetchResult.Success).catalog.items.size)

    // Probes availability accurately
    fun sampleSource(url: String) =
      AuthorizedPlaybackSource("s", "p", "Provider", "Label", url, StreamFormat.AUTO)

    assertEquals(SourceAvailabilityStatus.AVAILABLE, client.probeSourceAvailability(sampleSource("https://cdn.example/ready.m3u8")).status)
    assertEquals(SourceAvailabilityStatus.AVAILABLE, client.probeSourceAvailability(sampleSource("https://cdn.example/head_blocked.m3u8")).status)
    assertEquals(SourceAvailabilityStatus.ERROR, client.probeSourceAvailability(sampleSource("https://cdn.example/auth_required.mp4")).status)
    assertEquals(SourceAvailabilityStatus.UNAVAILABLE, client.probeSourceAvailability(sampleSource("https://cdn.example/missing.mpd")).status)
  }

  @Test
  fun providerIntegrationManagerSyncsMultipleProvidersPreservesUserStateAndRespectsAutoUpdateToggle() = runBlocking {
    val mockHttp = buildMockHttp { req ->
      when (req.url.toString()) {
        "https://alpha.example/catalog.json" ->
          jsonResponse(
            req,
            """
            {
              "authorizedIntegration": true,
              "providerName": "Alpha Licensed Studio",
              "items": [
                {
                  "id": "shared_series_1",
                  "title": "Deep Horizon",
                  "synopsis": "Authorized sci-fi anthology.",
                  "type": "SERIES",
                  "releaseDate": "2026-01-15",
                  "rating": 8.9,
                  "genres": ["Sci-Fi"],
                  "seasons": [
                    {
                      "seasonNumber": 1,
                      "name": "Season 1",
                      "episodes": [
                        {
                          "episodeNumber": 1,
                          "name": "Signal Zero",
                          "runtimeMinutes": 52,
                          "rating": 8.8,
                          "sources": [
                            {
                              "id": "alpha_s1e1",
                              "label": "Alpha 4K HLS",
                              "streamUrl": "https://cdn-alpha.example/horizon_s1e1.m3u8",
                              "format": "HLS",
                              "qualityLabel": "2160p",
                              "isAuthorized": true
                            }
                          ]
                        }
                      ]
                    }
                  ]
                }
              ]
            }
            """.trimIndent(),
          )
        "https://beta.example/catalog.json" ->
          jsonResponse(
            req,
            """
            {
              "authorizedIntegration": true,
              "providerName": "Beta Broadcast Hub",
              "items": [
                {
                  "id": "shared_series_1",
                  "title": "Deep Horizon",
                  "type": "SERIES",
                  "releaseDate": "2026-01-15",
                  "rating": 8.9,
                  "seasons": [
                    {
                      "seasonNumber": 1,
                      "name": "Season 1",
                      "episodes": [
                        {
                          "episodeNumber": 1,
                          "name": "Signal Zero",
                          "sources": [
                            {
                              "id": "beta_s1e1",
                              "label": "Beta 1080p DASH",
                              "streamUrl": "https://cdn-beta.example/horizon_s1e1.mpd",
                              "format": "DASH",
                              "qualityLabel": "1080p",
                              "isAuthorized": true
                            }
                          ]
                        }
                      ]
                    }
                  ]
                }
              ]
            }
            """.trimIndent(),
          )
        "https://broken.example/catalog.json" -> emptyResponse(req, 500)
        "https://cdn-alpha.example/horizon_s1e1.m3u8" -> emptyResponse(req, 200)
        "https://cdn-beta.example/horizon_s1e1.mpd" -> emptyResponse(req, 404)
        else -> emptyResponse(req, 404)
      }
    }

    val refreshCalls = mutableListOf<String>()
    val fakeManifestClient =
      object : PluginManifestClient {
        override suspend fun fetchAndValidateManifest(rawUrl: String): ManifestFetchResult {
          refreshCalls += rawUrl
          return ManifestFetchResult.Failure(rawUrl, "Offline", latencyMs = 5L, isNetworkError = true)
        }
        override suspend fun checkEndpointAvailability(endpointUrl: String?) =
          EndpointAvailabilityCheck(true, 10L, 200, "OK")
      }

    val pluginStore = PluginRepositoryStoreImpl(db.pluginDao(), fakeManifestClient)
    val repoA =
      PluginRepositoryEntity(
        id = "repo_auto_on",
        name = "Auto Repo",
        owner = "Test",
        manifestUrl = "https://auto.example/repo.json",
        trustTier = RepositoryTrustTier.VERIFIED_PARTNER.name,
        syncStatus = RepositorySyncStatus.SCHEMA_READY.name,
        schemaVersion = "1.1.0",
        description = "Auto refresh enabled",
        pluginCount = 2,
        isOfficialStremo = false,
        isAutoDiscoveryEnabled = true,
        isCustomAdded = true,
      )
    val repoB =
      repoA.copy(
        id = "repo_auto_off",
        name = "Manual Repo",
        manifestUrl = "https://manual.example/repo.json",
        isAutoDiscoveryEnabled = false,
      )
    db.pluginDao().insertRepositories(listOf(repoA, repoB))

    fun providerConfig(pluginId: String, feedUrl: String): String =
      json.encodeToString(
        PluginConfiguration(
          pluginId = pluginId,
          fields =
            listOf(
              PluginConfigField.TextField(
                key = "catalog_endpoint_url",
                label = "Authorized Catalog Feed URL",
                description = "",
                value = feedUrl,
              )
            ),
        )
      )

    db.pluginDao().insertPlugins(
      listOf(
        PluginEntity(
          id = "prov_alpha",
          name = "Alpha Provider",
          summary = "First authorized provider",
          author = "Alpha",
          versionMajor = 1, versionMinor = 0, versionPatch = 0, preReleaseTag = null,
          category = PluginCategory.CATALOG_PROVIDER.name,
          status = PluginStatus.ACTIVE.name,
          installState = PluginInstallState.INSTALLED.name,
          repositoryId = repoA.id,
          manifestSchemaVersion = "1.1.0",
          capabilitiesCsv = "Catalog|Streams",
          configurationJson = providerConfig("prov_alpha", "https://alpha.example/catalog.json"),
          defaultConfigJson = providerConfig("prov_alpha", ""),
          isPhase1Executable = false,
          authorizedIntegration = true,
        ),
        PluginEntity(
          id = "prov_beta",
          name = "Beta Provider",
          summary = "Second authorized provider",
          author = "Beta",
          versionMajor = 1, versionMinor = 0, versionPatch = 0, preReleaseTag = null,
          category = PluginCategory.STREAM_SOURCE.name,
          status = PluginStatus.ACTIVE.name,
          installState = PluginInstallState.INSTALLED.name,
          repositoryId = repoA.id,
          manifestSchemaVersion = "1.1.0",
          capabilitiesCsv = "Streams",
          configurationJson = providerConfig("prov_beta", "https://beta.example/catalog.json"),
          defaultConfigJson = providerConfig("prov_beta", ""),
          isPhase1Executable = false,
          authorizedIntegration = true,
        ),
        PluginEntity(
          id = "prov_broken",
          name = "Broken Provider",
          summary = "Failing endpoint",
          author = "Test",
          versionMajor = 1, versionMinor = 0, versionPatch = 0, preReleaseTag = null,
          category = PluginCategory.CATALOG_PROVIDER.name,
          status = PluginStatus.ACTIVE.name,
          installState = PluginInstallState.INSTALLED.name,
          repositoryId = repoA.id,
          manifestSchemaVersion = "1.1.0",
          capabilitiesCsv = "Catalog",
          configurationJson = providerConfig("prov_broken", "https://broken.example/catalog.json"),
          defaultConfigJson = providerConfig("prov_broken", ""),
          isPhase1Executable = false,
          authorizedIntegration = true,
        ),
        PluginEntity(
          id = "prov_disabled",
          name = "Disabled Provider",
          summary = "Should be skipped",
          author = "Test",
          versionMajor = 1, versionMinor = 0, versionPatch = 0, preReleaseTag = null,
          category = PluginCategory.CATALOG_PROVIDER.name,
          status = PluginStatus.DISABLED.name,
          installState = PluginInstallState.INSTALLED.name,
          repositoryId = repoA.id,
          manifestSchemaVersion = "1.1.0",
          capabilitiesCsv = "Catalog",
          configurationJson = providerConfig("prov_disabled", "https://alpha.example/catalog.json"),
          defaultConfigJson = providerConfig("prov_disabled", ""),
          isPhase1Executable = false,
          authorizedIntegration = true,
        ),
      )
    )

    val catalogClient = DefaultProviderCatalogClient(mockHttp)
    val resolver = PluginPlaybackSourceResolver(pluginStore, mockHttp, db.providerSourceDao())
    val manager =
      DefaultProviderIntegrationManager(
        pluginStore = pluginStore,
        mediaDao = db.mediaDao(),
        providerSourceDao = db.providerSourceDao(),
        catalogClient = catalogClient,
        playbackSourceResolver = resolver,
      )

    // Automatic updates only refresh repo_auto_on (not repo_auto_off)
    manager.runAutomaticUpdatesIfNeeded(minIntervalMs = 1_000L)
    assertTrue(refreshCalls.contains("https://auto.example/repo.json"))
    assertFalse(refreshCalls.contains("https://manual.example/repo.json"))

    // Verify imported series & episode exist
    val importedSeries = db.mediaDao().getMediaByIdOnce("shared_series_1")
    assertNotNull(importedSeries)
    assertEquals("Deep Horizon", importedSeries?.title)

    // Mark Favorite & Watchlist and re-sync to confirm user state preserved
    db.mediaDao().updateFavoriteStatus("shared_series_1", true)
    db.mediaDao().updateWatchlistStatus("shared_series_1", true)
    manager.syncSingleProvider("prov_alpha")
    val afterResync = db.mediaDao().getMediaByIdOnce("shared_series_1")!!
    assertTrue(afterResync.isFavorite)
    assertTrue(afterResync.isInWatchlist)

    // Broken provider logged error
    val logs = db.pluginDao().observeErrorLogs().first()
    assertTrue(logs.any { it.pluginId == "prov_broken" && it.message.contains("HTTP 500") })

    // Resolve & probe multi-provider sources for S1E1; Alpha (AVAILABLE) must sort before Beta (UNAVAILABLE)
    val mediaRepo = MediaRepositoryImpl(db.mediaDao(), fakeTmdbApi(), "")
    val domainSeries = mediaRepo.observeMediaById("shared_series_1").first()!!
    val snapshot = manager.resolveAndCheckSources(domainSeries, seasonNumber = 1, episodeNumber = 1)
    assertEquals(2, snapshot.candidates.size)
    assertEquals("Alpha Licensed Studio", snapshot.candidates[0].providerName)
    assertEquals(SourceAvailabilityStatus.AVAILABLE, snapshot.candidates[0].availabilityStatus)
    assertEquals("Beta Broadcast Hub", snapshot.candidates[1].providerName)
    assertEquals(SourceAvailabilityStatus.UNAVAILABLE, snapshot.candidates[1].availabilityStatus)
  }

  @Test
  fun mediaDetailScreenShowsMultiProviderSourcesAndLaunchesSelectedSource() {
    val mediaRepo = MediaRepositoryImpl(db.mediaDao(), fakeTmdbApi(), "")
    val settingsRepo = SettingsRepositoryImpl(db.preferencesDao())
    val progressRepo = PlaybackProgressRepositoryImpl(db.playbackDao())
    val manifestClient = DefaultPluginManifestClient(context, OkHttpClient())
    val pluginStore = PluginRepositoryStoreImpl(db.pluginDao(), manifestClient)

    val srcAlpha =
      AuthorizedPlaybackSource(
        id = "alpha_src",
        pluginId = "prov_alpha",
        pluginName = "Alpha Licensed Studio",
        label = "4K Master HLS",
        streamUrl = "https://cdn-alpha.example/movie.m3u8",
        format = StreamFormat.HLS,
        qualityLabel = "2160p HDR",
        subtitleTracks = listOf(AuthorizedSubtitleTrack("sub1", "English", "en", "https://cdn-alpha.example/en.vtt")),
      )
    val srcBeta =
      AuthorizedPlaybackSource(
        id = "beta_src",
        pluginId = "prov_beta",
        pluginName = "Beta Broadcast Hub",
        label = "1080p DASH Backup",
        streamUrl = "https://cdn-beta.example/movie.mpd",
        format = StreamFormat.DASH,
        qualityLabel = "1080p",
      )

    val fakeManager =
      object : ProviderIntegrationManager {
        override suspend fun syncAllEnabledProviders() = emptyList<ProviderCatalogSyncSummary>()
        override suspend fun syncSingleProvider(pluginId: String) =
          ProviderCatalogSyncSummary(pluginId, pluginId)
        override suspend fun resolveAndCheckSources(
          media: MediaItem,
          seasonNumber: Int?,
          episodeNumber: Int?,
        ) = ProviderSourcesSnapshot(
          candidates =
            listOf(
              ProviderSourceCandidate(srcAlpha, SourceAvailabilityStatus.AVAILABLE, latencyMs = 24L),
              ProviderSourceCandidate(srcBeta, SourceAvailabilityStatus.UNAVAILABLE, latencyMs = 190L),
            ),
          activeProviderCount = 2,
        )
        override suspend fun runAutomaticUpdatesIfNeeded(minIntervalMs: Long) = 0
      }

    var targetMediaId = ""
    runBlocking {
      mediaRepo.ensureSeeded()
      pluginStore.ensureSeeded()
      targetMediaId = mediaRepo.observeAllMedia().first().first { it.type == MediaType.MOVIE }.id
    }

    val catalogVm = CatalogViewModel(mediaRepo, settingsRepo, progressRepo, pluginStore, fakeManager)
    var launchedStreamUrl: String? = null
    var launchedSubUrl: String? = null

    composeRule.setContent {
      StremoTheme(
        deviceAdaptation = DeviceAdaptation(
          formFactor = StremoPlatformFormFactor.PHONE,
          widthSizeClass = WindowWidthSizeClass.Compact,
          isHardwareTv = false,
          isLandscape = false,
          hasTouchscreen = true,
          isFireTv = false,
        )
      ) {
        MediaDetailScreen(
          mediaId = targetMediaId,
          onNavigateBack = {},
          onPlaySource = { _, _, _, streamUrl, subtitleUrl, _ ->
            launchedStreamUrl = streamUrl
            launchedSubUrl = subtitleUrl
          },
          viewModel = catalogVm,
        )
      }
    }

    composeRule.waitUntil(5_000) {
      composeRule.onAllNodesWithTag("detail_source_card_alpha_src").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("detail_sources_section").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithText("Alpha Licensed Studio").assertIsDisplayed()
    composeRule.onNodeWithText("2160p HDR • HLS").assertIsDisplayed()
    composeRule.onNodeWithText("Available • 24ms").assertIsDisplayed()
    composeRule.onNodeWithText("Beta Broadcast Hub").assertIsDisplayed()
    composeRule.onNodeWithText("Unavailable • 190ms").assertIsDisplayed()

    composeRule.onNodeWithTag("detail_source_card_alpha_src").performScrollTo().performClick()
    assertEquals("https://cdn-alpha.example/movie.m3u8", launchedStreamUrl)
    assertEquals("https://cdn-alpha.example/en.vtt", launchedSubUrl)
  }

  @Test
  fun pluginsScreenTogglesAutoUpdateAndPluginDetailSyncsCatalog() {
    val manifestClient = DefaultPluginManifestClient(context, OkHttpClient())
    val pluginStore = PluginRepositoryStoreImpl(db.pluginDao(), manifestClient)
    val fakeManager =
      object : ProviderIntegrationManager {
        override suspend fun syncAllEnabledProviders() = emptyList<ProviderCatalogSyncSummary>()
        override suspend fun syncSingleProvider(pluginId: String) =
          ProviderCatalogSyncSummary(
            providerId = pluginId,
            providerName = "STREMO Showcase Catalog",
            moviesImported = 3,
            seriesImported = 2,
            episodesImported = 10,
            sourcesImported = 15,
          )
        override suspend fun resolveAndCheckSources(media: MediaItem, seasonNumber: Int?, episodeNumber: Int?) =
          ProviderSourcesSnapshot()
        override suspend fun runAutomaticUpdatesIfNeeded(minIntervalMs: Long) = 0
      }

    runBlocking { pluginStore.ensureSeeded() }
    val vm = PluginsViewModel(pluginStore, fakeManager)

    composeRule.setContent {
      Box(modifier = Modifier.requiredSize(1280.dp, 800.dp)) {
        StremoTheme(
          deviceAdaptation = DeviceAdaptation(
            formFactor = StremoPlatformFormFactor.TV,
            widthSizeClass = WindowWidthSizeClass.Expanded,
            isHardwareTv = true,
            isLandscape = true,
            hasTouchscreen = false,
            isFireTv = true,
          )
        ) {
          PluginDetailScreen(
            pluginId = "plugin_stremo_sample_catalog",
            onNavigateBack = {},
            viewModel = vm,
          )
        }
      }
    }
    composeRule.waitForIdle()

    composeRule.waitUntil(5_000) {
      composeRule.onAllNodesWithTag("detail_sync_catalog_button").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("detail_sync_catalog_button").performScrollTo().performClick()
    composeRule.waitUntil(5_000) {
      composeRule.onAllNodesWithTag("detail_sync_catalog_result").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("detail_sync_catalog_result").performScrollTo().assertIsDisplayed()
    composeRule
      .onNodeWithText("Imported 3 movies, 2 series, 10 episodes, 15 sources.")
      .performScrollTo()
      .assertIsDisplayed()

    // Verify auto-update toggle persists in Room
    vm.toggleRepositoryAutoDiscovery("repo_stremo_official", false)
    composeRule.waitUntil(5_000) {
      runBlocking {
        db.pluginDao().getRepositoryByIdOnce("repo_stremo_official")?.isAutoDiscoveryEnabled == false
      }
    }
    runBlocking {
      val updated = db.pluginDao().getRepositoryByIdOnce("repo_stremo_official")!!
      assertFalse(updated.isAutoDiscoveryEnabled)
    }
  }

  @Test
  fun playerSourcesDrawerShowsMultiProviderStatusAndSwitchesCleanly() {
    val mediaRepo = MediaRepositoryImpl(db.mediaDao(), fakeTmdbApi(), "")
    val settingsRepo = SettingsRepositoryImpl(db.preferencesDao())
    val progressRepo = PlaybackProgressRepositoryImpl(db.playbackDao())
    val manifestClient = DefaultPluginManifestClient(context, OkHttpClient())
    val pluginStore = PluginRepositoryStoreImpl(db.pluginDao(), manifestClient)

    val srcOne =
      AuthorizedPlaybackSource(
        id = "p1_hls",
        pluginId = "prov_1",
        pluginName = "Provider One",
        label = "4K HDR Stream",
        streamUrl = "https://cdn1.example/movie.m3u8",
        format = StreamFormat.HLS,
        qualityLabel = "2160p",
      )
    val srcTwo =
      AuthorizedPlaybackSource(
        id = "p2_mpd",
        pluginId = "prov_2",
        pluginName = "Provider Two",
        label = "1080p Backup",
        streamUrl = "https://cdn2.example/movie.mpd",
        format = StreamFormat.DASH,
        qualityLabel = "1080p",
      )

    var targetMediaId = ""
    runBlocking {
      settingsRepo.ensureInitialized()
      mediaRepo.ensureSeeded()
      pluginStore.ensureSeeded()
      targetMediaId = mediaRepo.observeAllMedia().first().first { it.type == MediaType.MOVIE }.id
      assertNotNull(mediaRepo.observeMediaById(targetMediaId).first())
    }

    val fakeResolver =
      object : PlaybackSourceResolver {
        override suspend fun resolveSources(
          media: MediaItem,
          seasonNumber: Int?,
          episodeNumber: Int?,
        ) = com.example.domain.model.ResolvedPlaybackSources(
          sources = listOf(srcOne, srcTwo),
        )
      }

    val fakeManager =
      object : ProviderIntegrationManager {
        override suspend fun syncAllEnabledProviders() = emptyList<ProviderCatalogSyncSummary>()
        override suspend fun syncSingleProvider(pluginId: String) = ProviderCatalogSyncSummary(pluginId, pluginId)
        override suspend fun resolveAndCheckSources(media: MediaItem, seasonNumber: Int?, episodeNumber: Int?) =
          ProviderSourcesSnapshot(
            candidates =
              listOf(
                ProviderSourceCandidate(srcOne, SourceAvailabilityStatus.AVAILABLE, latencyMs = 18L),
                ProviderSourceCandidate(srcTwo, SourceAvailabilityStatus.AVAILABLE, latencyMs = 42L),
              ),
            activeProviderCount = 2,
          )
        override suspend fun runAutomaticUpdatesIfNeeded(minIntervalMs: Long) = 0
      }

    val playerVm =
      PlayerViewModel(
        mediaRepository = mediaRepo,
        playbackProgressRepository = progressRepo,
        playbackSourceResolver = fakeResolver,
        pluginRepositoryStore = pluginStore,
        settingsRepository = settingsRepo,
        playerEngineFactory = fakeEngineFactory(),
        providerIntegrationManager = fakeManager,
      )

    composeRule.setContent {
      Box(modifier = Modifier.requiredSize(1280.dp, 720.dp)) {
        StremoTheme(
          deviceAdaptation = DeviceAdaptation(
            formFactor = StremoPlatformFormFactor.TV,
            widthSizeClass = WindowWidthSizeClass.Expanded,
            isHardwareTv = true,
            isLandscape = true,
            hasTouchscreen = false,
            isFireTv = true,
          )
        ) {
          PlayerScreen(
            mediaId = targetMediaId,
            onNavigateBack = {},
            onOpenPlugins = {},
            viewModel = playerVm,
          )
        }
      }
    }
    composeRule.waitForIdle()

    try {
      composeRule.waitUntil(10_000) {
        playerVm.uiState.value.sourceStatusByUrl.size == 2
      }
    } catch (e: Throwable) {
      val s = playerVm.uiState.value
      throw AssertionError(
        "Timed out waiting for sourceStatusByUrl.size==2; " +
          "media=${s.media?.id}, isResolving=${s.isResolvingSources}, " +
          "available=${s.availableSources.size}, active=${s.activeSource?.streamUrl}, " +
          "statuses=${s.sourceStatusByUrl.keys}, diagnostics=${s.resolverDiagnostics}",
        e,
      )
    }
    composeRule.onNodeWithTag("player_sources_button").performClick()
    composeRule.onNodeWithTag("player_refresh_sources_button").assertIsDisplayed()
    composeRule.onNodeWithText("Provider One • HLS • 2160p • Available 18ms").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithText("Provider Two • DASH • 1080p • Available 42ms").performScrollTo().assertIsDisplayed()

    composeRule.onNodeWithTag("source_option_p2_mpd").performScrollTo().performClick()
    assertEquals("https://cdn2.example/movie.mpd", playerVm.uiState.value.activeSource?.streamUrl)
  }
}
