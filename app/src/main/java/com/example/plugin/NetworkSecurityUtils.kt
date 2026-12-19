package com.example.plugin

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetAddress
import okhttp3.ResponseBody

/**
 * Shared security helpers for outbound HTTP requests: blocks private/loopback hosts,
 * bounds untrusted JSON response sizes to prevent OOM, and redacts sensitive URL parameters.
 */
object NetworkSecurityUtils {
  const val MAX_JSON_RESPONSE_BYTES: Int = 5 * 1024 * 1024 // 5 MB safety limit

  private val SENSITIVE_QUERY_REGEX =
    Regex(
      """(?i)([?&](?:api_key|apikey|token|access_token|auth|key|secret|password|sig|signature)=)[^&\s]*"""
    )

  private val BEARER_REGEX =
    Regex("""(?i)(Bearer\s+)[A-Za-z0-9\-._~+/]+=*""")

  private val BASIC_REGEX =
    Regex("""(?i)(Basic\s+)[A-Za-z0-9+/=]+""")

  private val API_KEY_HEADER_REGEX =
    Regex("""(?i)((?:x-api-key|api-key|x-auth-token)\s*[:=]\s*)[^\s,;]+""")

  private val PRIVATE_HOST_SUFFIXES = listOf(".local", ".localhost", ".internal", ".home.arpa")

  fun sanitizeSensitiveText(raw: String): String {
    return raw
      .replace(SENSITIVE_QUERY_REGEX, "$1[REDACTED]")
      .replace(BEARER_REGEX, "$1[REDACTED]")
      .replace(BASIC_REGEX, "$1[REDACTED]")
      .replace(API_KEY_HEADER_REGEX, "$1[REDACTED]")
  }

  fun isDisallowedPrivateHost(rawHost: String): Boolean {
    val host = rawHost.trim().lowercase().removeSurrounding("[", "]")
    if (host.isBlank()) return true
    if (host == "localhost" || host == "0.0.0.0" || host == "::" || host == "::1") return true
    if (PRIVATE_HOST_SUFFIXES.any { host.endsWith(it) }) return true

    // Check literal IPv4 addresses without forcing DNS lookup on the caller thread
    if (isIpv4Literal(host)) {
      val parts = host.split(".").mapNotNull { it.toIntOrNull() }
      if (parts.size != 4 || parts.any { it !in 0..255 }) return true
      val (a, b) = parts[0] to parts[1]
      return a == 0 ||
        a == 10 ||
        a == 127 ||
        (a == 169 && b == 254) ||
        (a == 172 && b in 16..31) ||
        (a == 192 && b == 168) ||
        (a == 100 && b in 64..127)
    }

    // Check literal IPv6 loopback / link-local / unique local addresses
    if (host.contains(":")) {
      val parsed = runCatching { InetAddress.getByName(host) }.getOrNull() ?: return true
      return parsed.isLoopbackAddress ||
        parsed.isLinkLocalAddress ||
        parsed.isSiteLocalAddress ||
        parsed.isAnyLocalAddress ||
        host.startsWith("fc") ||
        host.startsWith("fd")
    }

    return false
  }

  private fun isIpv4Literal(host: String): Boolean {
    val parts = host.split(".")
    return parts.size == 4 && parts.all { part -> part.isNotEmpty() && part.all(Char::isDigit) }
  }

  /**
   * Reads an OkHttp response body up to [maxBytes] to guard against oversized/malicious payloads.
   */
  fun readBoundedUtf8(body: ResponseBody?, maxBytes: Int = MAX_JSON_RESPONSE_BYTES): String {
    if (body == null) return ""
    val declaredLength = body.contentLength()
    if (declaredLength > maxBytes) {
      throw IOException("Response exceeds maximum allowed size (${maxBytes / (1024 * 1024)} MB).")
    }
    body.byteStream().use { input ->
      val buffer = ByteArray(8 * 1024)
      val out = ByteArrayOutputStream()
      var total = 0
      while (true) {
        val read = input.read(buffer)
        if (read == -1) break
        total += read
        if (total > maxBytes) {
          throw IOException("Response exceeds maximum allowed size (${maxBytes / (1024 * 1024)} MB).")
        }
        out.write(buffer, 0, read)
      }
      return out.toString(Charsets.UTF_8.name())
    }
  }
}
