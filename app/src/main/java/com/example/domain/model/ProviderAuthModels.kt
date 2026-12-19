package com.example.domain.model

import android.util.Base64
import kotlinx.serialization.Serializable

enum class ProviderAuthType(
  val label: String,
  val description: String,
) {
  NONE("None", "Public authorized endpoint requiring no credentials"),
  BEARER_TOKEN("Bearer Token", "Sends Authorization: Bearer <token> over HTTPS"),
  API_KEY_HEADER("API Key Header", "Sends a custom header (e.g. X-API-Key) over HTTPS"),
  BASIC_AUTH("Basic Auth", "Sends Authorization: Basic base64(user:secret) over HTTPS"),
}

@Serializable
data class ProviderCredentials(
  val authType: ProviderAuthType = ProviderAuthType.NONE,
  val headerName: String = DEFAULT_API_KEY_HEADER,
  val username: String = "",
  val secret: String = "",
) {
  val hasSecret: Boolean
    get() = authType != ProviderAuthType.NONE && secret.isNotBlank()

  fun toHttpHeaders(): Map<String, String> =
    when (authType) {
      ProviderAuthType.NONE -> emptyMap()
      ProviderAuthType.BEARER_TOKEN -> {
        val token = secret.trim()
        if (token.isEmpty()) emptyMap()
        else mapOf("Authorization" to "Bearer $token")
      }
      ProviderAuthType.API_KEY_HEADER -> {
        val name = headerName.trim().ifBlank { DEFAULT_API_KEY_HEADER }
        val key = secret.trim()
        if (key.isEmpty() || !HEADER_NAME_REGEX.matches(name)) emptyMap()
        else mapOf(name to key)
      }
      ProviderAuthType.BASIC_AUTH -> {
        val pass = secret
        if (username.isBlank() && pass.isBlank()) emptyMap()
        else {
          val raw = "${username.trim()}:$pass".toByteArray(Charsets.UTF_8)
          val encoded =
            runCatching { java.util.Base64.getEncoder().encodeToString(raw) }
              .getOrElse { Base64.encodeToString(raw, Base64.NO_WRAP) }
          mapOf("Authorization" to "Basic $encoded")
        }
      }
    }

  override fun toString(): String =
    "ProviderCredentials(authType=$authType, headerName=$headerName, hasUsername=${username.isNotBlank()}, hasSecret=$hasSecret)"

  companion object {
    const val DEFAULT_API_KEY_HEADER = "X-API-Key"
    private val HEADER_NAME_REGEX = Regex("^[A-Za-z0-9\\-]+$")
  }
}

/**
 * Non-sensitive metadata safe to expose to UI state and logs.
 * Never holds raw tokens, API keys, or passwords.
 */
data class ProviderCredentialSummary(
  val pluginId: String,
  val authType: ProviderAuthType = ProviderAuthType.NONE,
  val headerName: String = ProviderCredentials.DEFAULT_API_KEY_HEADER,
  val usernameHint: String = "",
  val hasSecret: Boolean = false,
)

enum class ProviderPlaybackCapability(
  val badgeLabel: String,
  val explanation: String,
) {
  METADATA_ONLY(
    badgeLabel = "Metadata Only",
    explanation = "Supplies titles, artwork, or editorial info only. Does not return playable stream URLs.",
  ),
  AVAILABILITY_INDEX(
    badgeLabel = "Availability Index",
    explanation = "Checks watch-availability metadata only. Configure an authorized feed/resolver URL to supply streams.",
  ),
  ENGINE_ADAPTER(
    badgeLabel = "Requires Endpoint",
    explanation = "Media3 playback adapter ready. Configure an authorized HLS/DASH/MP4 or JSON resolver endpoint.",
  ),
  CONFIGURED_PROVIDER(
    badgeLabel = "Endpoint Configured",
    explanation = "Configured with an authorized HTTPS endpoint. Run Validate Connection to verify playable streams.",
  ),
  SUBTITLES_ONLY(
    badgeLabel = "Subtitles Only",
    explanation = "Supplies external WebVTT/SRT/TTML caption tracks for active playback.",
  ),
  UTILITY(
    badgeLabel = "Utility / Diagnostics",
    explanation = "Manages validation, focus diagnostics, or history sync. Does not supply playback URLs.",
  ),
}

fun classifyPluginCapability(plugin: Plugin): ProviderPlaybackCapability {
  val hasConfiguredStreamOrCatalog =
    plugin.configuration.fields
      .filterIsInstance<PluginConfigField.TextField>()
      .any {
        (it.key == "authorized_stream_endpoint" ||
          it.key == "stream_url" ||
          it.key == "resolver_endpoint" ||
          it.key == "catalog_endpoint_url" ||
          it.key == "catalog_feed_url") &&
          it.value.trim().startsWith("https://")
      }

  return when {
    plugin.category == PluginCategory.SUBTITLES -> ProviderPlaybackCapability.SUBTITLES_ONLY
    plugin.category == PluginCategory.METADATA -> ProviderPlaybackCapability.METADATA_ONLY
    plugin.category == PluginCategory.UTILITY -> ProviderPlaybackCapability.UTILITY
    hasConfiguredStreamOrCatalog -> ProviderPlaybackCapability.CONFIGURED_PROVIDER
    plugin.id == "plugin_media3_source_adapter" ||
      plugin.category == PluginCategory.STREAM_SOURCE -> ProviderPlaybackCapability.ENGINE_ADAPTER
    plugin.id == "plugin_authorized_availability_index" ->
      ProviderPlaybackCapability.AVAILABILITY_INDEX
    plugin.id == "plugin_tmdb_official_catalog" ||
      plugin.endpointUrl?.contains("api.themoviedb.org") == true ->
      ProviderPlaybackCapability.METADATA_ONLY
    plugin.id == "plugin_stremo_sample_catalog" ->
      ProviderPlaybackCapability.METADATA_ONLY
    else -> ProviderPlaybackCapability.ENGINE_ADAPTER
  }
}

data class ProviderConnectionValidationResult(
  val pluginId: String,
  val checkedEndpoint: String,
  val httpsValid: Boolean,
  val isReachable: Boolean,
  val httpStatusCode: Int? = null,
  val authStatusLabel: String = "Not tested",
  val isAuthError: Boolean = false,
  val schemaValid: Boolean = false,
  val playableSourceCount: Int = 0,
  val hlsCount: Int = 0,
  val dashCount: Int = 0,
  val mp4Count: Int = 0,
  val latencyMs: Long? = null,
  val summaryMessage: String,
  val isSuccess: Boolean,
  val checkedAtMillis: Long = System.currentTimeMillis(),
) {
  val formatBreakdown: String
    get() =
      buildList {
        if (hlsCount > 0) add("$hlsCount HLS")
        if (dashCount > 0) add("$dashCount DASH")
        if (mp4Count > 0) add("$mp4Count MP4")
      }.joinToString(" • ").ifEmpty { "0 playable streams" }
}
