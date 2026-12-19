package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.mapper.EntityMappers
import com.example.data.repository.PluginRepositoryStoreImpl
import com.example.data.seed.SamplePluginData
import com.example.database.StremoDatabase
import com.example.designsystem.theme.StremoTheme
import com.example.domain.model.AuthorizedPlaybackSource
import com.example.domain.model.MediaItem
import com.example.domain.model.MediaType
import com.example.domain.model.PluginConfigField
import com.example.domain.model.PluginConfiguration
import com.example.domain.model.PluginInstallState
import com.example.domain.model.PluginStatus
import com.example.domain.model.ProviderAuthType
import com.example.domain.model.ProviderCredentials
import com.example.domain.model.ProviderPlaybackCapability
import com.example.domain.model.StreamFormat
import com.example.domain.model.classifyPluginCapability
import com.example.platform.DeviceAdaptation
import com.example.platform.StremoPlatformFormFactor
import com.example.playback.PluginPlaybackSourceResolver
import com.example.plugin.DefaultPluginManifestClient
import com.example.plugin.NetworkSecurityUtils
import com.example.provider.DefaultProviderCatalogClient
import com.example.provider.DefaultProviderIntegrationManager
import com.example.provider.InMemoryProviderCredentialStore
import com.example.ui.plugins.PluginDetailScreen
import com.example.ui.plugins.PluginsViewModel
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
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
class StremoProviderConfigTest {

  @get:Rule val composeRule = createComposeRule()

  private lateinit var context: Context
  private lateinit var db: StremoDatabase
  private lateinit var dbExecutor: ExecutorService

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    dbExecutor = Executors.newFixedThreadPool(2)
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

  private fun testMediaItem(): MediaItem =
    MediaItem(
      id = "movie_authorized_test",
      tmdbId = 9901,
      title = "Licensed Horizon",
      tagline = "",
      synopsis = "Authorized test title",
      type = MediaType.MOVIE,
      releaseYear = 2026,
      durationMinutes = 112,
      rating = 8.4,
      maturityRating = "PG-13",
      qualityBadge = "4K",
      genres = listOf("Sci-Fi"),
      cast = emptyList(),
      artworkKey = com.example.domain.model.ArtworkKey.FEATURED_NEBULA,
      accentTintHex = 0xFF38BDF8L,
      sections = emptySet(),
      isInLibrary = false,
      isFavorite = false,
      isInWatchlist = false,
    )

  @Test
  fun credentialsBuildExpectedHeadersAndNeverLeakSecretsInLogsOrJson() {
    assertTrue(ProviderCredentials(ProviderAuthType.NONE, secret = "ignored").toHttpHeaders().isEmpty())

    val bearer = ProviderCredentials(ProviderAuthType.BEARER_TOKEN, secret = "tok_super_secret")
    assertEquals(mapOf("Authorization" to "Bearer tok_super_secret"), bearer.toHttpHeaders())
    assertFalse(bearer.toString().contains("tok_super_secret"))

    val apiKey =
      ProviderCredentials(
        authType = ProviderAuthType.API_KEY_HEADER,
        headerName = "X-Provider-Key",
        secret = "key_987654",
      )
    assertEquals(mapOf("X-Provider-Key" to "key_987654"), apiKey.toHttpHeaders())
    assertFalse(apiKey.toString().contains("key_987654"))

    val basic = ProviderCredentials(ProviderAuthType.BASIC_AUTH, username = "alice", secret = "pw_123")
    val basicHeader = basic.toHttpHeaders()["Authorization"]
    assertNotNull(basicHeader)
    assertTrue(basicHeader!!.startsWith("Basic "))
    assertFalse(basic.toString().contains("pw_123"))

    val sanitized =
      NetworkSecurityUtils.sanitizeSensitiveText(
        "Failed: Authorization: Bearer secret123, Basic YWxpY2U6cHc=, X-API-Key: mykey999"
      )
    assertFalse(sanitized.contains("secret123"))
    assertFalse(sanitized.contains("YWxpY2U6cHc="))
    assertFalse(sanitized.contains("mykey999"))

    val source =
      AuthorizedPlaybackSource(
        id = "s1",
        pluginId = "p1",
        pluginName = "Test Provider",
        label = "4K HLS",
        streamUrl = "https://cdn.example/master.m3u8",
        format = StreamFormat.HLS,
        requestHeaders = bearer.toHttpHeaders(),
      )
    val serialized = EntityMappers.json.encodeToString(source)
    assertFalse("Transient requestHeaders must never be serialized", serialized.contains("tok_super_secret"))
  }

  @Test
  fun defaultSeededPluginsReportZeroFakeStreamsWithAccurateMetadataDiagnostics() = runBlocking {
    val store =
      PluginRepositoryStoreImpl(
        pluginDao = db.pluginDao(),
        manifestClient = DefaultPluginManifestClient(context, OkHttpClient()),
      )
    store.ensureSeeded()

    val resolver =
      PluginPlaybackSourceResolver(
        pluginStore = store,
        okHttpClient = OkHttpClient(),
        providerSourceDao = db.providerSourceDao(),
        credentialStore = InMemoryProviderCredentialStore(),
      )

    val resolved = resolver.resolveSources(testMediaItem())
    assertTrue("No fake streams should be returned for default seeded plugins", resolved.sources.isEmpty())
    assertTrue(resolved.diagnosticMessages.isNotEmpty())
    val combined = resolved.diagnosticMessages.joinToString(" ")
    assertTrue(
      "Expected honest explanation mentioning metadata-only or Media3 adapter: $combined",
      combined.contains("metadata", ignoreCase = true) ||
        combined.contains("Media3 Playback Adapter", ignoreCase = true),
    )

    val allPlugins = store.observePlugins().first()
    val showcase = allPlugins.first { it.id == "plugin_stremo_sample_catalog" }
    val adapter = allPlugins.first { it.id == "plugin_media3_source_adapter" }
    assertEquals(ProviderPlaybackCapability.METADATA_ONLY, classifyPluginCapability(showcase))
    assertEquals(ProviderPlaybackCapability.ENGINE_ADAPTER, classifyPluginCapability(adapter))
  }

  @Test
  fun resolverSendsBearerHeaderHandles401AndBoundsOversizedJson() = runBlocking {
    var observedAuthHeader: String? = null
    val mockHttp =
      OkHttpClient.Builder()
        .addInterceptor(
          Interceptor { chain ->
            val req = chain.request()
            observedAuthHeader = req.header("Authorization")
            val url = req.url.toString()
            val (code, body) =
              when {
                url.contains("protected.example") && observedAuthHeader == "Bearer valid-token" ->
                  200 to
                    """
                    {
                      "authorizedIntegration": true,
                      "sources": [
                        {
                          "id": "src_hls_1",
                          "label": "Licensed 4K HLS",
                          "streamUrl": "https://cdn.example/licensed/master.m3u8",
                          "format": "HLS",
                          "qualityLabel": "4K",
                          "isAuthorized": true
                        }
                      ]
                    }
                    """.trimIndent()
                url.contains("protected.example") -> 401 to """{"error":"unauthorized"}"""
                url.contains("huge.example") -> 200 to "x".repeat(NetworkSecurityUtils.MAX_JSON_RESPONSE_BYTES + 128)
                else -> 404 to "{}"
              }
            Response.Builder()
              .request(req)
              .protocol(Protocol.HTTP_1_1)
              .code(code)
              .message(if (code == 200) "OK" else "Error")
              .body(body.toResponseBody("application/json".toMediaType()))
              .build()
          }
        )
        .build()

    val store =
      PluginRepositoryStoreImpl(
        pluginDao = db.pluginDao(),
        manifestClient = DefaultPluginManifestClient(context, mockHttp),
      )
    store.ensureSeeded()
    store.installPlugin("plugin_media3_source_adapter")
    store.updateTextField(
      "plugin_media3_source_adapter",
      "authorized_stream_endpoint",
      "https://protected.example/resolve.json",
    )

    val credStore = InMemoryProviderCredentialStore()
    val resolver =
      PluginPlaybackSourceResolver(
        pluginStore = store,
        okHttpClient = mockHttp,
        providerSourceDao = db.providerSourceDao(),
        credentialStore = credStore,
      )

    // Without credentials -> clear 401 auth error, 0 sources
    val unauth = resolver.resolveSources(testMediaItem())
    assertTrue(unauth.sources.isEmpty())
    assertTrue(unauth.diagnosticMessages.any { it.contains("401") && it.contains("Authorization", ignoreCase = true) })

    // With Bearer token -> authorized source returned with transient requestHeaders
    credStore.saveCredentials(
      "plugin_media3_source_adapter",
      ProviderCredentials(ProviderAuthType.BEARER_TOKEN, secret = "valid-token"),
    )
    val authed = resolver.resolveSources(testMediaItem())
    assertEquals("Bearer valid-token", observedAuthHeader)
    assertEquals(1, authed.sources.size)
    assertEquals("https://cdn.example/licensed/master.m3u8", authed.sources.first().streamUrl)
    assertEquals(
      mapOf("Authorization" to "Bearer valid-token"),
      authed.sources.first().requestHeaders,
    )

    // Oversized JSON response is safely rejected without crashing
    store.updateTextField(
      "plugin_media3_source_adapter",
      "authorized_stream_endpoint",
      "https://huge.example/resolve.json",
    )
    val huge = resolver.resolveSources(testMediaItem())
    assertTrue(huge.sources.isEmpty())
    assertTrue(huge.diagnosticMessages.any { it.contains("maximum allowed size", ignoreCase = true) })
  }

  @Test
  fun validateAndTestProviderReportsFormatCountsBlocksTmdbAndAuthErrors() = runBlocking {
    val mockHttp =
      OkHttpClient.Builder()
        .addInterceptor(
          Interceptor { chain ->
            val req = chain.request()
            val url = req.url.toString()
            val auth = req.header("X-API-Key")
            val (code, body) =
              when {
                url.contains("catalog.example/feed.json") && auth == "good-key" ->
                  200 to
                    """
                    {
                      "authorizedIntegration": true,
                      "providerName": "Licensed Studio Feed",
                      "items": [
                        {
                          "id": "mv_1",
                          "title": "Sample Authorized",
                          "type": "MOVIE",
                          "sources": [
                            { "id": "s_hls", "label": "HLS 4K", "streamUrl": "https://cdn.example/a.m3u8", "format": "HLS", "isAuthorized": true },
                            { "id": "s_dash", "label": "DASH HD", "streamUrl": "https://cdn.example/b.mpd", "format": "DASH", "isAuthorized": true },
                            { "id": "s_mp4", "label": "MP4 SD", "streamUrl": "https://cdn.example/c.mp4", "format": "MP4", "isAuthorized": true }
                          ]
                        }
                      ]
                    }
                    """.trimIndent()
                url.contains("catalog.example/feed.json") -> 403 to """{"error":"forbidden"}"""
                else -> 404 to "{}"
              }
            Response.Builder()
              .request(req)
              .protocol(Protocol.HTTP_1_1)
              .code(code)
              .message(if (code == 200) "OK" else "Error")
              .body(body.toResponseBody("application/json".toMediaType()))
              .build()
          }
        )
        .build()

    val store =
      PluginRepositoryStoreImpl(
        pluginDao = db.pluginDao(),
        manifestClient = DefaultPluginManifestClient(context, mockHttp),
      )
    store.ensureSeeded()
    val credStore = InMemoryProviderCredentialStore()
    val manager =
      DefaultProviderIntegrationManager(
        pluginStore = store,
        mediaDao = db.mediaDao(),
        providerSourceDao = db.providerSourceDao(),
        catalogClient = DefaultProviderCatalogClient(mockHttp),
        playbackSourceResolver =
          PluginPlaybackSourceResolver(store, mockHttp, db.providerSourceDao(), credStore),
        credentialStore = credStore,
      )

    // TMDB metadata URL is explicitly rejected as a stream provider
    val tmdbRes =
      manager.validateAndTestProvider(
        pluginId = "plugin_media3_source_adapter",
        streamEndpointUrl = "https://api.themoviedb.org/3/movie/popular",
      )
    assertFalse(tmdbRes.isSuccess)
    assertTrue(tmdbRes.summaryMessage.contains("metadata only", ignoreCase = true))

    // Bad key -> 403 auth failure
    val deniedRes =
      manager.validateAndTestProvider(
        pluginId = "plugin_media3_source_adapter",
        catalogEndpointUrl = "https://catalog.example/feed.json",
        overrideCredentials = ProviderCredentials(ProviderAuthType.API_KEY_HEADER, "X-API-Key", secret = "bad"),
      )
    assertFalse(deniedRes.isSuccess)
    assertTrue(deniedRes.isAuthError)
    assertEquals(403, deniedRes.httpStatusCode)

    // Good key -> reports 3 playable sources (1 HLS, 1 DASH, 1 MP4)
    val okRes =
      manager.validateAndTestProvider(
        pluginId = "plugin_media3_source_adapter",
        catalogEndpointUrl = "https://catalog.example/feed.json",
        overrideCredentials = ProviderCredentials(ProviderAuthType.API_KEY_HEADER, "X-API-Key", secret = "good-key"),
      )
    assertTrue(okRes.isSuccess)
    assertTrue(okRes.httpsValid)
    assertTrue(okRes.isReachable)
    assertEquals(3, okRes.playableSourceCount)
    assertEquals(1, okRes.hlsCount)
    assertEquals(1, okRes.dashCount)
    assertEquals(1, okRes.mp4Count)
  }

  @Test
  fun pluginDetailGuidedSetupSavesEncryptedCredentialsAndValidatesConnection() {
    val mockHttp =
      OkHttpClient.Builder()
        .addInterceptor(
          Interceptor { chain ->
            val req = chain.request()
            val ok = req.header("Authorization") == "Bearer studio-token"
            val body =
              if (ok) {
                """
                {
                  "authorizedIntegration": true,
                  "providerName": "Verified Studio",
                  "items": [
                    {
                      "id": "v1",
                      "title": "Authorized Film",
                      "type": "MOVIE",
                      "sources": [
                        { "id": "src1", "label": "4K HLS", "streamUrl": "https://cdn.example/film.m3u8", "format": "HLS", "isAuthorized": true }
                      ]
                    }
                  ]
                }
                """.trimIndent()
              } else {
                """{"error":"unauthorized"}"""
              }
            Response.Builder()
              .request(req)
              .protocol(Protocol.HTTP_1_1)
              .code(if (ok) 200 else 401)
              .message(if (ok) "OK" else "Unauthorized")
              .body(body.toResponseBody("application/json".toMediaType()))
              .build()
          }
        )
        .build()

    val store =
      PluginRepositoryStoreImpl(
        pluginDao = db.pluginDao(),
        manifestClient = DefaultPluginManifestClient(context, mockHttp),
      )
    val credStore = InMemoryProviderCredentialStore()
    val manager =
      DefaultProviderIntegrationManager(
        pluginStore = store,
        mediaDao = db.mediaDao(),
        providerSourceDao = db.providerSourceDao(),
        catalogClient = DefaultProviderCatalogClient(mockHttp),
        playbackSourceResolver =
          PluginPlaybackSourceResolver(store, mockHttp, db.providerSourceDao(), credStore),
        credentialStore = credStore,
      )
    runBlocking { store.ensureSeeded() }
    val vm = PluginsViewModel(store, manager, credStore)

    val tvDevice =
      DeviceAdaptation(
        formFactor = StremoPlatformFormFactor.TV,
        widthSizeClass = WindowWidthSizeClass.Expanded,
        isHardwareTv = true,
        isLandscape = true,
        hasTouchscreen = false,
        isFireTv = false,
      )

    composeRule.setContent {
      StremoTheme(deviceAdaptation = tvDevice) {
        Box(modifier = Modifier.requiredSize(1280.dp, 800.dp)) {
          PluginDetailScreen(
            pluginId = "plugin_media3_source_adapter",
            onNavigateBack = {},
            viewModel = vm,
          )
        }
      }
    }

    composeRule.waitUntil(timeoutMillis = 5_000L) {
      composeRule.onAllNodesWithTag("provider_setup_card").fetchSemanticsNodes().isNotEmpty()
    }

    composeRule.onNodeWithTag("provider_catalog_url_input").performScrollTo().performTextReplacement("https://studio.example/catalog.json")
    composeRule.onNodeWithTag("provider_auth_chip_bearer_token").performScrollTo().performClick()
    composeRule.onNodeWithTag("provider_auth_secret_input").performScrollTo().performTextReplacement("studio-token")
    composeRule.onNodeWithTag("provider_validate_button").performScrollTo().performClick()

    composeRule.waitUntil(timeoutMillis = 5_000L) {
      composeRule.onAllNodesWithTag("provider_validation_result").fetchSemanticsNodes().isNotEmpty()
    }

    composeRule.onNodeWithTag("provider_validation_result").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithText("Connection Verified • 1 HLS", substring = true).assertIsDisplayed()
    assertEquals(
      mapOf("Authorization" to "Bearer studio-token"),
      credStore.getAuthHeaders("plugin_media3_source_adapter"),
    )
  }
}
