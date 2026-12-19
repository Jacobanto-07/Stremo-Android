package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.mapper.EntityMappers
import com.example.data.repository.PluginRepositoryStoreImpl
import com.example.database.StremoDatabase
import com.example.designsystem.theme.StremoTheme
import com.example.domain.model.PluginCategory
import com.example.domain.model.PluginConfigField
import com.example.domain.model.PluginConfiguration
import com.example.domain.model.PluginInstallState
import com.example.domain.model.PluginStatus
import com.example.domain.model.PluginVersion
import com.example.domain.model.StremoPluginManifestEntry
import com.example.domain.model.StremoRepositoryManifest
import com.example.domain.repository.AddRepositoryResult
import com.example.platform.DeviceAdaptation
import com.example.platform.StremoPlatformFormFactor
import com.example.plugin.DefaultPluginManifestClient
import com.example.plugin.EndpointAvailabilityCheck
import com.example.plugin.ManifestFetchResult
import com.example.plugin.ManifestValidationResult
import com.example.plugin.ManifestValidator
import com.example.plugin.PluginManifestClient
import com.example.plugin.UrlValidationResult
import com.example.ui.plugins.PluginDetailScreen
import com.example.ui.plugins.PluginsScreen
import com.example.ui.plugins.PluginsViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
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
class StremoPluginEcosystemTest {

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
  fun manifestValidatorRejectsInsecureAndUnauthorizedPayloads() {
    assertTrue(
      ManifestValidator.validateRepositoryUrl("https://repo.stremo.dev/index.json") is UrlValidationResult.Valid
    )
    assertTrue(
      ManifestValidator.validateRepositoryUrl("asset://stremo_official_manifest.json") is UrlValidationResult.Valid
    )
    assertTrue(
      ManifestValidator.validateRepositoryUrl("http://insecure.example.com/repo.json") is UrlValidationResult.Invalid
    )
    assertTrue(
      ManifestValidator.validateRepositoryUrl("https://bad.example.com/payload.dex") is UrlValidationResult.Invalid
    )

    val unauthorizedManifest =
      StremoRepositoryManifest(
        schemaVersion = "1.1.0",
        repositoryId = "repo_untrusted",
        publisher = "Unknown",
        generatedAtIso = "2026-12-18T00:00:00Z",
        authorizedRepository = false,
        plugins =
          listOf(
            StremoPluginManifestEntry(
              id = "plugin_evil",
              name = "Binary Loader",
              summary = "Attempted executable payload",
              author = "Unknown",
              version = PluginVersion(1, 0, 0),
              category = PluginCategory.STREAM_SOURCE.name,
              capabilities = listOf("Binary"),
              minAppVersionCode = 1,
              defaultConfig = PluginConfiguration("plugin_evil"),
              authorizedIntegration = false,
              executablePayloadUrl = "https://bad.example.com/loader.dex",
            )
          ),
      )

    val result = ManifestValidator.validateManifest(unauthorizedManifest)
    assertTrue(result is ManifestValidationResult.Invalid)
    val invalid = result as ManifestValidationResult.Invalid
    assertTrue(invalid.summary.contains("authorized", ignoreCase = true))
    assertTrue(invalid.summary.contains("executable", ignoreCase = true))
  }

  @Test
  fun bundledManifestDiscoveryAndLifecycleOperationsPersistInRoom() = runBlocking {
    val realClient = DefaultPluginManifestClient(context, OkHttpClient())
    val store = PluginRepositoryStoreImpl(db.pluginDao(), realClient)

    store.ensureSeeded()
    val discoveredCount = store.discoverAndRefreshAll()
    assertTrue("Expected bundled manifests to discover additional plugins", discoveredCount >= 2)

    val plugins = store.observePlugins().first()
    val tmdbPlugin = plugins.firstOrNull { it.id == "plugin_tmdb_official_catalog" }
    assertNotNull("Expected TMDB official catalog plugin from bundled JSON", tmdbPlugin)
    assertEquals(PluginInstallState.NOT_INSTALLED, tmdbPlugin!!.installState)

    // Install & toggle enabled
    store.installPlugin(tmdbPlugin.id)
    var refreshedTmdb = store.observePluginById(tmdbPlugin.id).first()!!
    assertEquals(PluginInstallState.INSTALLED, refreshedTmdb.installState)
    assertEquals(PluginStatus.ACTIVE, refreshedTmdb.status)

    store.toggleEnabledStatus(tmdbPlugin.id)
    refreshedTmdb = store.observePluginById(tmdbPlugin.id).first()!!
    assertEquals(PluginStatus.DISABLED, refreshedTmdb.status)

    // Edit text setting & reset
    store.updateTextField(tmdbPlugin.id, "region_code", "CA")
    refreshedTmdb = store.observePluginById(tmdbPlugin.id).first()!!
    val regionField =
      refreshedTmdb.configuration.fields.filterIsInstance<PluginConfigField.TextField>().first()
    assertEquals("CA", regionField.value)

    store.resetConfiguration(tmdbPlugin.id)
    refreshedTmdb = store.observePluginById(tmdbPlugin.id).first()!!
    val resetField =
      refreshedTmdb.configuration.fields.filterIsInstance<PluginConfigField.TextField>().first()
    assertEquals("US", resetField.value)

    // Update plugin with available SemVer upgrade
    val verifierBefore = store.observePluginById("plugin_manifest_validator").first()!!
    assertTrue(verifierBefore.hasUpdate)
    store.updatePlugin(verifierBefore.id)
    val verifierAfter = store.observePluginById(verifierBefore.id).first()!!
    assertFalse(verifierAfter.hasUpdate)
    assertEquals(PluginVersion(1, 1, 0), verifierAfter.version)

    // Uninstall
    store.uninstallPlugin(tmdbPlugin.id)
    refreshedTmdb = store.observePluginById(tmdbPlugin.id).first()!!
    assertEquals(PluginInstallState.NOT_INSTALLED, refreshedTmdb.installState)
    assertEquals(PluginStatus.AVAILABLE, refreshedTmdb.status)
  }

  @Test
  fun customRepositoryAdditionConnectivityTestAndErrorReportingWorkEndToEnd() = runBlocking {
    val fakeClient = FakePluginManifestClient(context)
    val store = PluginRepositoryStoreImpl(db.pluginDao(), fakeClient)
    store.ensureSeeded()

    // Reject insecure URL and log error
    val rejected = store.addRepositoryByUrl("http://not-https.example.com/manifest.json")
    assertTrue(rejected is AddRepositoryResult.Rejected)
    val errorsAfterReject = store.observeErrorLogs().first()
    assertTrue(errorsAfterReject.isNotEmpty())

    // Add valid HTTPS repository
    val added = store.addRepositoryByUrl("https://partners.stremo.dev/v1/custom-authorized.json")
    assertTrue(added is AddRepositoryResult.Added)
    val addedResult = added as AddRepositoryResult.Added
    assertEquals("repo_custom_partner", addedResult.repository.id)
    assertEquals(1, addedResult.discoveredPlugins)

    val connectivity = store.testRepositoryConnectivity("repo_custom_partner")
    assertTrue(connectivity.isReachable)
    assertTrue(connectivity.isManifestValid)

    // Test plugin availability
    val availability = store.testPluginAvailability("plugin_custom_curated")
    assertTrue(availability.isAvailable)

    // Remove custom repository
    store.removeRepository("repo_custom_partner")
    assertNull(store.observePluginById("plugin_custom_curated").first())

    store.clearPluginErrors(null)
    assertTrue(store.observeErrorLogs().first().isEmpty())
  }

  @Test
  fun pluginsScreenSupportsSearchAddRepositoryUrlAndFilterTabs() {
    val fakeClient = FakePluginManifestClient(context)
    val store = PluginRepositoryStoreImpl(db.pluginDao(), fakeClient)
    val viewModel = PluginsViewModel(store)
    val device =
      DeviceAdaptation(
        formFactor = StremoPlatformFormFactor.TV,
        widthSizeClass = WindowWidthSizeClass.Expanded,
        isHardwareTv = true,
        isLandscape = true,
        hasTouchscreen = false,
        isFireTv = true,
      )

    composeTestRule.setContent {
      Box(modifier = Modifier.requiredSize(1280.dp, 800.dp)) {
        StremoTheme(deviceAdaptation = device) {
          PluginsScreen(
            onOpenPluginDetail = {},
            viewModel = viewModel,
          )
        }
      }
    }
    composeTestRule.waitForIdle()

    // Trigger Add Repository URL dialog and add valid repository
    composeTestRule.onNodeWithTag("add_repository_button").performClick()
    composeTestRule.onNodeWithTag("add_repository_dialog").assertIsDisplayed()
    composeTestRule
      .onNodeWithTag("add_repository_url_input")
      .performTextInput("https://partners.stremo.dev/v1/custom-authorized.json")
    composeTestRule.onNodeWithTag("confirm_add_repository_button").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule.onAllNodesWithTag("plugins_action_banner").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("plugins_action_banner").assertIsDisplayed()

    // Scroll to search & filters inside LazyColumn
    composeTestRule
      .onNodeWithTag("plugins_screen_list")
      .performScrollToNode(hasTestTag("plugin_search_input"))

    // Search for newly discovered plugin
    composeTestRule.onNodeWithTag("plugin_search_input").performTextInput("Curated Partner")
    composeTestRule.waitForIdle()
    composeTestRule
      .onNodeWithTag("plugins_screen_list")
      .performScrollToNode(hasTestTag("plugin_card_plugin_custom_curated"))
    composeTestRule.onNodeWithText("Curated Partner Index").assertIsDisplayed()

    // Clear search and test Updates tab
    composeTestRule
      .onNodeWithTag("plugins_screen_list")
      .performScrollToNode(hasTestTag("plugin_search_input"))
    composeTestRule.onNodeWithTag("clear_plugin_search").performClick()
    composeTestRule.onNodeWithTag("plugin_filter_updates").performClick()
    composeTestRule.waitForIdle()
    composeTestRule
      .onNodeWithTag("plugins_screen_list")
      .performScrollToNode(hasTestTag("plugin_card_plugin_manifest_validator"))
    composeTestRule.onNodeWithTag("plugin_card_plugin_manifest_validator").assertIsDisplayed()
  }

  @Test
  fun pluginDetailScreenSupportsTextSettingsAvailabilityTestAndErrorReporting() {
    val fakeClient = FakePluginManifestClient(context)
    val store = PluginRepositoryStoreImpl(db.pluginDao(), fakeClient)
    runBlocking {
      store.ensureSeeded()
      store.discoverAndRefreshAll()
    }
    val viewModel = PluginsViewModel(store)
    val device =
      DeviceAdaptation(
        formFactor = StremoPlatformFormFactor.PHONE,
        widthSizeClass = WindowWidthSizeClass.Compact,
        isHardwareTv = false,
        isLandscape = false,
        hasTouchscreen = true,
        isFireTv = false,
      )

    composeTestRule.setContent {
      Box(modifier = Modifier.requiredSize(400.dp, 820.dp)) {
        StremoTheme(deviceAdaptation = device) {
          PluginDetailScreen(
            pluginId = "plugin_tmdb_official_catalog",
            onNavigateBack = {},
            viewModel = viewModel,
          )
        }
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("detail_test_availability").performScrollTo().performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule.onAllNodesWithTag("detail_availability_result").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("detail_availability_result").assertIsDisplayed()

    composeTestRule.onNodeWithTag("plugin_text_input_region_code").performScrollTo().performTextClearance()
    composeTestRule.onNodeWithTag("plugin_text_input_region_code").performTextInput("GB")
    composeTestRule.onNodeWithTag("plugin_text_save_region_code").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("plugin_error_report_input").performScrollTo().performTextInput("Slow metadata response")
    composeTestRule.onNodeWithTag("plugin_report_error_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Slow metadata response").performScrollTo().assertIsDisplayed()
  }
}

private class FakePluginManifestClient(context: Context) : PluginManifestClient {
  private val assetDelegate = DefaultPluginManifestClient(context, OkHttpClient())

  override suspend fun fetchAndValidateManifest(rawUrl: String): ManifestFetchResult {
    if (rawUrl.trim() == "https://partners.stremo.dev/v1/custom-authorized.json") {
      val manifest =
        StremoRepositoryManifest(
          schemaVersion = "1.1.0",
          repositoryId = "repo_custom_partner",
          name = "Custom Authorized Partner",
          publisher = "STREMO Partner QA",
          description = "Verified partner catalog manifest loaded via HTTPS.",
          authorizedRepository = true,
          generatedAtIso = "2026-12-18T12:00:00Z",
          plugins =
            listOf(
              StremoPluginManifestEntry(
                id = "plugin_custom_curated",
                name = "Curated Partner Index",
                summary = "Authorized indie cinema festival metadata feed.",
                author = "Partner QA",
                version = PluginVersion(1, 0, 0),
                category = PluginCategory.CATALOG_PROVIDER.name,
                capabilities = listOf("Festival Feed", "Curated Lists"),
                minAppVersionCode = 1,
                endpointUrl = "https://partners.stremo.dev/v1/curated",
                authorizedIntegration = true,
                defaultConfig = PluginConfiguration(pluginId = "plugin_custom_curated"),
              )
            ),
        )
      return ManifestFetchResult.Success(
        normalizedUrl = rawUrl.trim(),
        manifest = manifest,
        latencyMs = 12L,
        httpStatusCode = 200,
        warnings = emptyList(),
      )
    }
    return assetDelegate.fetchAndValidateManifest(rawUrl)
  }

  override suspend fun checkEndpointAvailability(endpointUrl: String?): EndpointAvailabilityCheck {
    if (endpointUrl?.startsWith("https://") == true) {
      return EndpointAvailabilityCheck(
        isAvailable = true,
        latencyMs = 18L,
        statusCode = 200,
        message = "HTTPS endpoint reachable (HTTP 200 in 18ms).",
      )
    }
    return assetDelegate.checkEndpointAvailability(endpointUrl)
  }
}
