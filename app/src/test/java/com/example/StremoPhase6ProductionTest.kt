package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.designsystem.theme.StremoTheme
import com.example.domain.repository.SettingsRepository
import com.example.domain.repository.UserSettings
import com.example.platform.DeviceAdaptation
import com.example.platform.StremoCrashHandler
import com.example.platform.StremoPlatformFormFactor
import com.example.playback.StreamUrlValidationResult
import com.example.playback.StreamUrlValidator
import com.example.plugin.ManifestValidator
import com.example.plugin.NetworkSecurityUtils
import com.example.plugin.UrlValidationResult
import com.example.provider.DefaultProviderCatalogClient
import com.example.ui.settings.SettingsScreen
import com.example.ui.settings.SettingsViewModel
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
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
class StremoPhase6ProductionTest {

  @get:Rule val composeRule = createComposeRule()

  private lateinit var context: Context

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    StremoCrashHandler.clearLastCrash(context)
  }

  @Test
  fun networkSecurityUtilsBlocksPrivateHostsRedactsSecretsAndBoundsJson() {
    assertTrue(NetworkSecurityUtils.isDisallowedPrivateHost("localhost"))
    assertTrue(NetworkSecurityUtils.isDisallowedPrivateHost("127.0.0.1"))
    assertTrue(NetworkSecurityUtils.isDisallowedPrivateHost("169.254.169.254"))
    assertTrue(NetworkSecurityUtils.isDisallowedPrivateHost("10.0.0.15"))
    assertTrue(NetworkSecurityUtils.isDisallowedPrivateHost("172.16.4.2"))
    assertTrue(NetworkSecurityUtils.isDisallowedPrivateHost("192.168.1.50"))
    assertTrue(NetworkSecurityUtils.isDisallowedPrivateHost("printer.local"))
    assertTrue(NetworkSecurityUtils.isDisallowedPrivateHost("::1"))
    assertFalse(NetworkSecurityUtils.isDisallowedPrivateHost("api.themoviedb.org"))
    assertFalse(NetworkSecurityUtils.isDisallowedPrivateHost("cdn.example.com"))

    val redacted =
      NetworkSecurityUtils.sanitizeSensitiveText(
        "Failed GET https://api.themoviedb.org/3/movie?api_key=SECRET123&lang=en with Bearer abc.def.ghi"
      )
    assertFalse(redacted.contains("SECRET123"))
    assertFalse(redacted.contains("abc.def.ghi"))
    assertTrue(redacted.contains("api_key=[REDACTED]"))
    assertTrue(redacted.contains("Bearer [REDACTED]"))

    val smallBody = """{"ok":true}""".toResponseBody("application/json".toMediaType())
    assertEquals("""{"ok":true}""", NetworkSecurityUtils.readBoundedUtf8(smallBody, maxBytes = 64))

    var threwOversized = false
    val bigBody = ByteArray(128) { 'a'.code.toByte() }.toResponseBody("application/json".toMediaType())
    try {
      NetworkSecurityUtils.readBoundedUtf8(bigBody, maxBytes = 64)
    } catch (_: IOException) {
      threwOversized = true
    }
    assertTrue(threwOversized)
  }

  @Test
  fun validatorsRejectLocalAndPrivateNetworkUrls() {
    assertTrue(ManifestValidator.validateRepositoryUrl("https://192.168.1.10/repo.json") is UrlValidationResult.Invalid)
    assertTrue(ManifestValidator.validateRepositoryUrl("https://127.0.0.1/repo.json") is UrlValidationResult.Invalid)
    assertTrue(ManifestValidator.validateRepositoryUrl("https://169.254.169.254/latest") is UrlValidationResult.Invalid)
    assertTrue(ManifestValidator.validateRepositoryUrl("https://api.stremo.example/repo.json") is UrlValidationResult.Valid)

    assertNotNull(DefaultProviderCatalogClient.validateCatalogEndpointUrl("https://10.0.0.5/catalog.json"))
    assertNotNull(DefaultProviderCatalogClient.validateCatalogEndpointUrl("https://service.internal/catalog.json"))
    assertNull(DefaultProviderCatalogClient.validateCatalogEndpointUrl("https://provider.example/catalog.json"))

    assertTrue(StreamUrlValidator.validateStreamUrl("https://192.168.0.2/movie.m3u8") is StreamUrlValidationResult.Invalid)
    assertTrue(StreamUrlValidator.validateStreamUrl("https://cdn.example/movie.m3u8") is StreamUrlValidationResult.Valid)
    assertNull(StreamUrlValidator.validateSubtitleUrl("https://127.0.0.1/sub.vtt"))
    assertNotNull(StreamUrlValidator.validateSubtitleUrl("https://cdn.example/sub.vtt"))
  }

  @Test
  fun crashHandlerRedactsSecretsAndSettingsDisplaysVersionAndDiagnostics() {
    assertEquals("1.0.0", BuildConfig.VERSION_NAME)
    assertEquals(6, BuildConfig.VERSION_CODE)

    val bannerId = context.resources.getIdentifier("tv_banner_stremo", "drawable", context.packageName)
    assertTrue("Dedicated TV banner drawable must exist", bannerId != 0)

    StremoCrashHandler.recordNonFatalOrCrash(
      context = context,
      threadName = "main",
      throwable = RuntimeException("Timeout calling https://api.themoviedb.org/3/x?api_key=MY_KEY_999"),
    )
    val saved = StremoCrashHandler.readLastCrash(context)
    assertNotNull(saved)
    assertFalse(saved!!.sanitizedMessage.contains("MY_KEY_999"))
    assertTrue(saved.sanitizedMessage.contains("api_key=[REDACTED]"))

    val settingsVm =
      SettingsViewModel(
        object : SettingsRepository {
          private val state = MutableStateFlow(UserSettings())
          override fun observeSettings(): Flow<UserSettings> = state
          override suspend fun setPreviewTvMode(enabled: Boolean) { state.value = state.value.copy(previewTvMode = enabled) }
          override suspend fun setShowSampleBadges(enabled: Boolean) { state.value = state.value.copy(showSampleBadges = enabled) }
          override suspend fun setHighContrastFocusRing(enabled: Boolean) { state.value = state.value.copy(highContrastFocusRing = enabled) }
          override suspend fun setPreferredMetadataLanguage(language: String) { state.value = state.value.copy(preferredMetadataLanguage = language) }
          override suspend fun setMedia3PlaceholderQuality(quality: String) { state.value = state.value.copy(media3PlaceholderQuality = quality) }
          override suspend fun ensureInitialized() = Unit
        }
      )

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
          SettingsScreen(viewModel = settingsVm)
        }
      }
    }
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("settings_version_footer").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithText("HTTPS Enforced").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("settings_last_crash_card").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("settings_clear_crash_button").performScrollTo().performClick()
    assertNull(StremoCrashHandler.readLastCrash(context))
    composeRule.onNodeWithText("Crash Guard: Healthy").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun backupAndDataExtractionRulesConsistentlyExcludeCrashGuardAndCredentials() {
    data class RuleEntry(val section: String, val tag: String, val domain: String?, val path: String?)

    fun parseXmlRules(xmlResId: Int): List<RuleEntry> {
      val parser = context.resources.getXml(xmlResId)
      val entries = mutableListOf<RuleEntry>()
      var currentSection = ""
      var eventType = parser.eventType
      while (eventType != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
        when (eventType) {
          org.xmlpull.v1.XmlPullParser.START_TAG -> {
            when (parser.name) {
              "full-backup-content", "cloud-backup", "device-transfer" -> currentSection = parser.name
              "include", "exclude" ->
                entries +=
                  RuleEntry(
                    section = currentSection,
                    tag = parser.name,
                    domain = parser.getAttributeValue(null, "domain"),
                    path = parser.getAttributeValue(null, "path"),
                  )
            }
          }
          org.xmlpull.v1.XmlPullParser.END_TAG -> {
            if (parser.name == "cloud-backup" || parser.name == "device-transfer") {
              currentSection = ""
            }
          }
        }
        eventType = parser.next()
      }
      parser.close()
      return entries
    }

    val legacyRules = parseXmlRules(R.xml.backup_rules)
    val extractionRules = parseXmlRules(R.xml.data_extraction_rules)

    val sensitivePrefs = listOf("stremo_crash_guard.xml", "stremo_provider_credentials.xml")
    for (pref in sensitivePrefs) {
      assertTrue(
        "backup_rules.xml must exclude $pref",
        legacyRules.any { it.section == "full-backup-content" && it.tag == "exclude" && it.domain == "sharedpref" && it.path == pref },
      )
      assertFalse(
        "backup_rules.xml must not include $pref",
        legacyRules.any { it.tag == "include" && it.path == pref },
      )
      for (section in listOf("cloud-backup", "device-transfer")) {
        assertTrue(
          "data_extraction_rules.xml ($section) must exclude $pref",
          extractionRules.any { it.section == section && it.tag == "exclude" && it.domain == "sharedpref" && it.path == pref },
        )
        assertFalse(
          "data_extraction_rules.xml ($section) must not include $pref",
          extractionRules.any { it.section == section && it.tag == "include" && it.path == pref },
        )
      }
    }
  }
}
