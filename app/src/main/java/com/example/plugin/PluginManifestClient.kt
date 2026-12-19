package com.example.plugin

import android.content.Context
import android.os.SystemClock
import com.example.data.di.PluginOkHttpClient
import com.example.data.mapper.EntityMappers
import com.example.domain.model.StremoRepositoryManifest
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

sealed interface ManifestFetchResult {
  data class Success(
    val normalizedUrl: String,
    val manifest: StremoRepositoryManifest,
    val latencyMs: Long,
    val httpStatusCode: Int?,
    val warnings: List<String>,
  ) : ManifestFetchResult

  data class Failure(
    val normalizedUrl: String,
    val reason: String,
    val latencyMs: Long,
    val httpStatusCode: Int? = null,
    val isNetworkError: Boolean = false,
  ) : ManifestFetchResult
}

data class EndpointAvailabilityCheck(
  val isAvailable: Boolean,
  val latencyMs: Long,
  val statusCode: Int?,
  val message: String,
)

interface PluginManifestClient {
  suspend fun fetchAndValidateManifest(rawUrl: String): ManifestFetchResult
  suspend fun checkEndpointAvailability(endpointUrl: String?): EndpointAvailabilityCheck
}

@Singleton
class DefaultPluginManifestClient @Inject constructor(
  @ApplicationContext private val context: Context,
  @PluginOkHttpClient private val okHttpClient: OkHttpClient,
) : PluginManifestClient {

  override suspend fun fetchAndValidateManifest(rawUrl: String): ManifestFetchResult =
    withContext(Dispatchers.IO) {
      val startedAt = SystemClock.elapsedRealtime()
      val urlCheck = ManifestValidator.validateRepositoryUrl(rawUrl)
      if (urlCheck is UrlValidationResult.Invalid) {
        return@withContext ManifestFetchResult.Failure(
          normalizedUrl = rawUrl.trim(),
          reason = urlCheck.reason,
          latencyMs = (SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(1L),
        )
      }
      val validUrl = urlCheck as UrlValidationResult.Valid

      val rawJson: String
      val statusCode: Int?
      if (validUrl.isBundledAsset) {
        val assetPath = validUrl.normalizedUrl.removePrefix("asset://")
        rawJson =
          try {
            context.assets.open(assetPath).bufferedReader().use { it.readText() }
          } catch (e: IOException) {
            return@withContext ManifestFetchResult.Failure(
              normalizedUrl = validUrl.normalizedUrl,
              reason = "Bundled manifest '$assetPath' could not be read: ${e.message}",
              latencyMs = (SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(1L),
            )
          }
        statusCode = 200
      } else {
        val request = Request.Builder().url(validUrl.normalizedUrl).get().build()
        val responseTuple =
          try {
            okHttpClient.newCall(request).execute().use { response ->
              val bodyString =
                if (response.isSuccessful) NetworkSecurityUtils.readBoundedUtf8(response.body) else ""
              Triple(response.isSuccessful, response.code, bodyString)
            }
          } catch (e: Exception) {
            return@withContext ManifestFetchResult.Failure(
              normalizedUrl = validUrl.normalizedUrl,
              reason =
                "Connection failed: ${NetworkSecurityUtils.sanitizeSensitiveText(e.localizedMessage ?: e.javaClass.simpleName)}",
              latencyMs = (SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(1L),
              isNetworkError = true,
            )
          }

        statusCode = responseTuple.second
        if (!responseTuple.first) {
          return@withContext ManifestFetchResult.Failure(
            normalizedUrl = validUrl.normalizedUrl,
            reason = "HTTP $statusCode returned by repository host.",
            latencyMs = (SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(1L),
            httpStatusCode = statusCode,
            isNetworkError = true,
          )
        }
        rawJson = responseTuple.third
      }

      val parsedManifest =
        runCatching { EntityMappers.json.decodeFromString<StremoRepositoryManifest>(rawJson) }
          .getOrElse { parseError ->
            return@withContext ManifestFetchResult.Failure(
              normalizedUrl = validUrl.normalizedUrl,
              reason = "Invalid STREMO JSON manifest: ${parseError.localizedMessage}",
              latencyMs = (SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(1L),
              httpStatusCode = statusCode,
            )
          }

      when (val validation = ManifestValidator.validateManifest(parsedManifest)) {
        is ManifestValidationResult.Valid ->
          ManifestFetchResult.Success(
            normalizedUrl = validUrl.normalizedUrl,
            manifest = validation.manifest,
            latencyMs = (SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(1L),
            httpStatusCode = statusCode,
            warnings = validation.warnings,
          )
        is ManifestValidationResult.Invalid ->
          ManifestFetchResult.Failure(
            normalizedUrl = validUrl.normalizedUrl,
            reason = validation.summary,
            latencyMs = (SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(1L),
            httpStatusCode = statusCode,
          )
      }
    }

  override suspend fun checkEndpointAvailability(endpointUrl: String?): EndpointAvailabilityCheck =
    withContext(Dispatchers.IO) {
      val startedAt = SystemClock.elapsedRealtime()
      val trimmed = endpointUrl?.trim().orEmpty()
      if (trimmed.isEmpty()) {
        return@withContext EndpointAvailabilityCheck(
          isAvailable = true,
          latencyMs = 1L,
          statusCode = null,
          message = "Local declarative plugin schema ready.",
        )
      }

      if (trimmed.startsWith("asset://")) {
        val assetPath = trimmed.removePrefix("asset://")
        return@withContext try {
          context.assets.open(assetPath).close()
          EndpointAvailabilityCheck(
            isAvailable = true,
            latencyMs = (SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(1L),
            statusCode = 200,
            message = "Bundled STREMO manifest asset reachable and verified.",
          )
        } catch (e: IOException) {
          EndpointAvailabilityCheck(
            isAvailable = false,
            latencyMs = (SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(1L),
            statusCode = null,
            message = "Asset missing: ${e.message}",
          )
        }
      }

      val urlValidation = ManifestValidator.validateRepositoryUrl(trimmed)
      if (urlValidation is UrlValidationResult.Invalid) {
        return@withContext EndpointAvailabilityCheck(
          isAvailable = false,
          latencyMs = (SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(1L),
          statusCode = null,
          message = urlValidation.reason,
        )
      }

      return@withContext try {
        val request = Request.Builder().url(trimmed).head().build()
        okHttpClient.newCall(request).execute().use { response ->
          val elapsed = (SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(1L)
          val code = response.code
          // Treat 2xx/3xx or 401/403 API-key-protected endpoints (like TMDB/Trakt) as reachable host endpoints
          val reachable = response.isSuccessful || code == 401 || code == 403 || code == 405
          EndpointAvailabilityCheck(
            isAvailable = reachable,
            latencyMs = elapsed,
            statusCode = code,
            message =
              if (reachable) "HTTPS endpoint reachable (HTTP $code in ${elapsed}ms)."
              else "Endpoint returned HTTP $code.",
          )
        }
      } catch (e: Exception) {
        EndpointAvailabilityCheck(
          isAvailable = false,
          latencyMs = (SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(1L),
          statusCode = null,
          message =
            "Endpoint unreachable: ${NetworkSecurityUtils.sanitizeSensitiveText(e.localizedMessage ?: e.javaClass.simpleName)}",
        )
      }
    }
}
