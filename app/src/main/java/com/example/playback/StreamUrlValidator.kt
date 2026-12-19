package com.example.playback

import androidx.media3.common.MimeTypes
import com.example.domain.model.StreamFormat
import com.example.plugin.NetworkSecurityUtils
import java.net.URI

sealed interface StreamUrlValidationResult {
  data class Valid(
    val normalizedUrl: String,
    val format: StreamFormat,
  ) : StreamUrlValidationResult

  data class Invalid(val reason: String) : StreamUrlValidationResult
}

/**
 * Validates authorized playback and subtitle URIs before passing them to Media3 ExoPlayer.
 * Enforces HTTPS (or user-selected content:// URIs) and blocks insecure/executable payloads.
 */
object StreamUrlValidator {
  private val blockedExtensions = listOf(".dex", ".jar", ".so", ".apk", ".exe", ".sh", ".bat")

  fun validateStreamUrl(rawUrl: String): StreamUrlValidationResult {
    val trimmed = rawUrl.trim()
    if (trimmed.isBlank()) {
      return StreamUrlValidationResult.Invalid("Stream URL cannot be empty.")
    }
    if (trimmed.any { it.isWhitespace() }) {
      return StreamUrlValidationResult.Invalid("Stream URL must not contain whitespace.")
    }

    val uri =
      runCatching { URI(trimmed) }.getOrNull()
        ?: return StreamUrlValidationResult.Invalid("Malformed stream URL.")
    val scheme = uri.scheme?.lowercase()

    if (scheme != "https" && scheme != "content") {
      return StreamUrlValidationResult.Invalid(
        "Only secure HTTPS stream URLs or local content URIs are permitted."
      )
    }
    if (scheme == "https") {
      if (!uri.userInfo.isNullOrBlank()) {
        return StreamUrlValidationResult.Invalid("Embedded credentials in stream URLs are forbidden.")
      }
      val host = uri.host
      if (host.isNullOrBlank() || !host.contains(".")) {
        return StreamUrlValidationResult.Invalid("Stream URL must specify a valid host.")
      }
      if (NetworkSecurityUtils.isDisallowedPrivateHost(host)) {
        return StreamUrlValidationResult.Invalid("Local or private network stream hosts are not permitted.")
      }
    }

    val pathLower = trimmed.substringBefore('?').substringBefore('#').lowercase()
    if (blockedExtensions.any { pathLower.endsWith(it) }) {
      return StreamUrlValidationResult.Invalid("Executable URLs are rejected by STREMO policy.")
    }

    return StreamUrlValidationResult.Valid(
      normalizedUrl = trimmed,
      format = inferStreamFormat(trimmed),
    )
  }

  fun validateSubtitleUrl(rawUrl: String): String? {
    val trimmed = rawUrl.trim()
    if (trimmed.isBlank() || trimmed.any { it.isWhitespace() }) return null
    val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
    val scheme = uri.scheme?.lowercase()
    if (scheme != "https" && scheme != "content") return null
    if (scheme == "https") {
      val host = uri.host
      if (host.isNullOrBlank() || !uri.userInfo.isNullOrBlank() || NetworkSecurityUtils.isDisallowedPrivateHost(host)) {
        return null
      }
    }
    return trimmed
  }

  fun inferStreamFormat(url: String, explicitFormat: String? = null): StreamFormat {
    when (explicitFormat?.trim()?.uppercase()) {
      "HLS", "M3U8" -> return StreamFormat.HLS
      "DASH", "MPD" -> return StreamFormat.DASH
      "MP4", "PROGRESSIVE_MP4" -> return StreamFormat.PROGRESSIVE_MP4
    }
    val path = url.substringBefore('?').substringBefore('#').lowercase()
    return when {
      path.endsWith(".m3u8") || path.contains("format=hls") -> StreamFormat.HLS
      path.endsWith(".mpd") || path.contains("format=dash") -> StreamFormat.DASH
      path.endsWith(".mp4") || path.endsWith(".m4v") -> StreamFormat.PROGRESSIVE_MP4
      else -> StreamFormat.AUTO
    }
  }

  fun inferSubtitleMimeType(url: String): String {
    val path = url.substringBefore('?').substringBefore('#').lowercase()
    return when {
      path.endsWith(".srt") -> MimeTypes.APPLICATION_SUBRIP
      path.endsWith(".ttml") || path.endsWith(".xml") || path.endsWith(".dfxp") ->
        MimeTypes.APPLICATION_TTML
      path.endsWith(".ssa") || path.endsWith(".ass") -> MimeTypes.TEXT_SSA
      else -> MimeTypes.TEXT_VTT
    }
  }

  fun isDirectMediaFile(url: String): Boolean {
    val path = url.substringBefore('?').substringBefore('#').lowercase()
    return path.endsWith(".m3u8") || path.endsWith(".mpd") || path.endsWith(".mp4") || path.endsWith(".m4v")
  }
}
