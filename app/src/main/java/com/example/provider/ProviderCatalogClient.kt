package com.example.provider

import com.example.data.di.PluginOkHttpClient
import com.example.data.mapper.EntityMappers
import com.example.domain.model.AuthorizedPlaybackSource
import com.example.domain.model.SourceAvailabilityStatus
import com.example.domain.model.SourceProbeResult
import com.example.domain.model.StremoProviderCatalogResponse
import com.example.playback.StreamUrlValidationResult
import com.example.playback.StreamUrlValidator
import com.example.plugin.NetworkSecurityUtils
import java.net.URI
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

sealed interface ProviderCatalogFetchResult {
  data class Success(
    val normalizedUrl: String,
    val catalog: StremoProviderCatalogResponse,
    val latencyMs: Long,
    val httpStatusCode: Int,
  ) : ProviderCatalogFetchResult

  data class Failure(
    val normalizedUrl: String,
    val reason: String,
    val isNetworkError: Boolean,
    val httpStatusCode: Int? = null,
    val latencyMs: Long = 0L,
  ) : ProviderCatalogFetchResult
}

interface ProviderCatalogClient {
  suspend fun fetchAndValidateCatalog(endpointUrl: String): ProviderCatalogFetchResult
  suspend fun fetchAndValidateCatalog(
    endpointUrl: String,
    authHeaders: Map<String, String>,
  ): ProviderCatalogFetchResult = fetchAndValidateCatalog(endpointUrl)
  suspend fun probeSourceAvailability(source: AuthorizedPlaybackSource): SourceProbeResult
}

@Singleton
class DefaultProviderCatalogClient @Inject constructor(
  @PluginOkHttpClient private val okHttpClient: OkHttpClient,
) : ProviderCatalogClient {

  override suspend fun fetchAndValidateCatalog(endpointUrl: String): ProviderCatalogFetchResult =
    fetchAndValidateCatalog(endpointUrl, emptyMap())

  override suspend fun fetchAndValidateCatalog(
    endpointUrl: String,
    authHeaders: Map<String, String>,
  ): ProviderCatalogFetchResult =
    withContext(Dispatchers.IO) {
      val trimmed = endpointUrl.trim()
      val validationError = validateCatalogEndpointUrl(trimmed)
      if (validationError != null) {
        return@withContext ProviderCatalogFetchResult.Failure(
          normalizedUrl = trimmed,
          reason = validationError,
          isNetworkError = false,
        )
      }

      val startNs = System.nanoTime()
      try {
        val requestBuilder =
          Request.Builder()
            .url(trimmed)
            .header("Accept", "application/json")
            .get()
        authHeaders.forEach { (name, value) ->
          if (name.isNotBlank() && value.isNotBlank()) {
            requestBuilder.header(name, value)
          }
        }
        val request = requestBuilder.build()
        okHttpClient.newCall(request).execute().use { response ->
          val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
          if (!response.isSuccessful) {
            val statusMessage =
              when (response.code) {
                401 -> "Authorization required (HTTP 401). Add or update provider credentials."
                403 -> "Access denied (HTTP 403). Verify provider token, API key, or license."
                404 -> "Catalog feed not found (HTTP 404). Verify the HTTPS endpoint URL."
                else -> "Catalog endpoint returned HTTP ${response.code}."
              }
            return@withContext ProviderCatalogFetchResult.Failure(
              normalizedUrl = trimmed,
              reason = statusMessage,
              isNetworkError = response.code >= 500,
              httpStatusCode = response.code,
              latencyMs = latencyMs,
            )
          }

          val body = NetworkSecurityUtils.readBoundedUtf8(response.body)
          if (body.isBlank()) {
            return@withContext ProviderCatalogFetchResult.Failure(
              normalizedUrl = trimmed,
              reason = "Catalog endpoint returned an empty JSON response.",
              isNetworkError = false,
              httpStatusCode = response.code,
              latencyMs = latencyMs,
            )
          }

          val parsed =
            runCatching {
              EntityMappers.json.decodeFromString<StremoProviderCatalogResponse>(body)
            }.getOrElse { parseError ->
              return@withContext ProviderCatalogFetchResult.Failure(
                normalizedUrl = trimmed,
                reason = "Invalid catalog JSON: ${parseError.localizedMessage ?: "schema mismatch"}.",
                isNetworkError = false,
                httpStatusCode = response.code,
                latencyMs = latencyMs,
              )
            }

          if (!parsed.authorizedIntegration) {
            return@withContext ProviderCatalogFetchResult.Failure(
              normalizedUrl = trimmed,
              reason = "Blocked: provider catalog must declare authorizedIntegration = true.",
              isNetworkError = false,
              httpStatusCode = response.code,
              latencyMs = latencyMs,
            )
          }

          ProviderCatalogFetchResult.Success(
            normalizedUrl = trimmed,
            catalog = parsed,
            latencyMs = latencyMs,
            httpStatusCode = response.code,
          )
        }
      } catch (e: Exception) {
        val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L)
        ProviderCatalogFetchResult.Failure(
          normalizedUrl = trimmed,
          reason =
            "Unable to reach catalog feed: ${NetworkSecurityUtils.sanitizeSensitiveText(e.localizedMessage ?: e.javaClass.simpleName)}.",
          isNetworkError = true,
          latencyMs = latencyMs,
        )
      }
    }

  override suspend fun probeSourceAvailability(source: AuthorizedPlaybackSource): SourceProbeResult =
    withContext(Dispatchers.IO) {
      val check = StreamUrlValidator.validateStreamUrl(source.streamUrl)
      if (check is StreamUrlValidationResult.Invalid) {
        return@withContext SourceProbeResult(
          isAvailable = false,
          status = SourceAvailabilityStatus.ERROR,
          message = check.reason,
        )
      }
      val normalizedUrl = (check as StreamUrlValidationResult.Valid).normalizedUrl
      val startNs = System.nanoTime()
      try {
        val requestBuilder = Request.Builder().url(normalizedUrl).head()
        if (normalizedUrl.startsWith("https://")) {
          source.requestHeaders.forEach { (name, value) ->
            if (name.isNotBlank() && value.isNotBlank()) {
              requestBuilder.header(name, value)
            }
          }
        }
        val request = requestBuilder.build()
        okHttpClient.newCall(request).execute().use { response ->
          val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
          when {
            response.isSuccessful || response.code == 206 ->
              SourceProbeResult(
                isAvailable = true,
                status = SourceAvailabilityStatus.AVAILABLE,
                latencyMs = latencyMs,
                httpStatusCode = response.code,
                message = "Ready • ${latencyMs}ms",
              )
            response.code == 405 ->
              SourceProbeResult(
                isAvailable = true,
                status = SourceAvailabilityStatus.AVAILABLE,
                latencyMs = latencyMs,
                httpStatusCode = response.code,
                message = "Ready (HEAD restricted) • ${latencyMs}ms",
              )
            response.code == 401 || response.code == 403 ->
              SourceProbeResult(
                isAvailable = false,
                status = SourceAvailabilityStatus.ERROR,
                latencyMs = latencyMs,
                httpStatusCode = response.code,
                message = "Authorization required (HTTP ${response.code})",
              )
            else ->
              SourceProbeResult(
                isAvailable = false,
                status = SourceAvailabilityStatus.UNAVAILABLE,
                latencyMs = latencyMs,
                httpStatusCode = response.code,
                message = "Unavailable (HTTP ${response.code})",
              )
          }
        }
      } catch (e: Exception) {
        val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L)
        SourceProbeResult(
          isAvailable = false,
          status = SourceAvailabilityStatus.UNAVAILABLE,
          latencyMs = latencyMs,
          message =
            "Unreachable: ${NetworkSecurityUtils.sanitizeSensitiveText(e.localizedMessage ?: e.javaClass.simpleName)}",
        )
      }
    }

  companion object {
    private val BLOCKED_EXTENSIONS =
      setOf(".apk", ".dex", ".jar", ".so", ".exe", ".sh", ".bat", ".js", ".bin")

    fun validateCatalogEndpointUrl(rawUrl: String): String? {
      if (rawUrl.isBlank()) return "Catalog endpoint URL cannot be empty."
      val uri =
        runCatching { URI(rawUrl) }.getOrNull()
          ?: return "Invalid catalog endpoint URL syntax."
      if (!uri.scheme.equals("https", ignoreCase = true)) {
        return "Catalog feed URL must use HTTPS."
      }
      val host = uri.host
      if (host.isNullOrBlank()) {
        return "Catalog feed URL must include a valid host."
      }
      if (NetworkSecurityUtils.isDisallowedPrivateHost(host)) {
        return "Local or private network catalog hosts are not permitted."
      }
      if (!uri.userInfo.isNullOrBlank()) {
        return "Embedded credentials are not permitted in catalog URLs."
      }
      val pathLower = uri.path.orEmpty().lowercase()
      if (BLOCKED_EXTENSIONS.any { pathLower.endsWith(it) }) {
        return "Blocked executable URL extension in catalog feed."
      }
      return null
    }
  }
}
