package com.example.plugin

import com.example.domain.model.PluginCategory
import com.example.domain.model.StremoPluginManifestEntry
import com.example.domain.model.StremoRepositoryManifest
import java.net.URI

sealed interface ManifestValidationResult {
  data class Valid(
    val manifest: StremoRepositoryManifest,
    val warnings: List<String> = emptyList(),
  ) : ManifestValidationResult

  data class Invalid(
    val reasons: List<String>,
  ) : ManifestValidationResult {
    val summary: String
      get() = reasons.joinToString(separator = " • ")
  }
}

sealed interface UrlValidationResult {
  data class Valid(val normalizedUrl: String, val isBundledAsset: Boolean) : UrlValidationResult
  data class Invalid(val reason: String) : UrlValidationResult
}

/**
 * Validates STREMO JSON repository URLs and manifest payloads.
 * Strictly enforces declarative-only contracts and authorized integrations—never untrusted binaries.
 */
object ManifestValidator {
  private val forbiddenExecutableExtensions =
    listOf(".dex", ".jar", ".so", ".apk", ".exe", ".dll", ".sh", ".bat", ".js")

  private val supportedSchemaPrefix = Regex("^1\\.\\d+(\\.\\d+)?(-[a-zA-Z0-9._-]+)?$")

  fun validateRepositoryUrl(rawUrl: String): UrlValidationResult {
    val trimmed = rawUrl.trim()
    if (trimmed.isBlank()) {
      return UrlValidationResult.Invalid("Repository URL cannot be empty.")
    }
    if (trimmed.any { it.isWhitespace() }) {
      return UrlValidationResult.Invalid("Repository URL must not contain whitespace.")
    }
    if (trimmed.startsWith("asset://")) {
      val assetName = trimmed.removePrefix("asset://")
      if (assetName.isBlank() || assetName.contains("..") || !assetName.endsWith(".json")) {
        return UrlValidationResult.Invalid("Bundled asset repository must reference a valid .json file.")
      }
      return UrlValidationResult.Valid(normalizedUrl = trimmed, isBundledAsset = true)
    }

    val uri =
      runCatching { URI(trimmed) }.getOrNull()
        ?: return UrlValidationResult.Invalid("Malformed repository URL.")
    val scheme = uri.scheme?.lowercase()
    if (scheme != "https") {
      return UrlValidationResult.Invalid("Only secure HTTPS repository URLs are permitted.")
    }
    if (!uri.userInfo.isNullOrBlank()) {
      return UrlValidationResult.Invalid("Embedded credentials in repository URLs are forbidden.")
    }
    val host = uri.host
    if (host.isNullOrBlank() || !host.contains(".")) {
      return UrlValidationResult.Invalid("Repository URL must include a valid domain host.")
    }
    if (NetworkSecurityUtils.isDisallowedPrivateHost(host)) {
      return UrlValidationResult.Invalid("Local or private network repository hosts are not permitted.")
    }
    val lowerPath = (uri.path ?: "").lowercase()
    if (forbiddenExecutableExtensions.any { lowerPath.endsWith(it) }) {
      return UrlValidationResult.Invalid("Executable or binary repository URLs are blocked by policy.")
    }
    return UrlValidationResult.Valid(normalizedUrl = trimmed, isBundledAsset = false)
  }

  fun validateManifest(manifest: StremoRepositoryManifest): ManifestValidationResult {
    val errors = mutableListOf<String>()
    val warnings = mutableListOf<String>()

    if (!supportedSchemaPrefix.matches(manifest.schemaVersion.trim())) {
      errors += "Unsupported manifest schemaVersion '${manifest.schemaVersion}'. Expected 1.x."
    }
    if (manifest.repositoryId.isBlank() || manifest.repositoryId.contains(" ")) {
      errors += "Manifest repositoryId must be a non-empty identifier without spaces."
    }
    if (manifest.publisher.isBlank()) {
      errors += "Manifest publisher is required."
    }
    if (!manifest.authorizedRepository) {
      errors += "Repository '${manifest.repositoryId}' is not marked as an authorized STREMO integration source."
    }
    if (manifest.plugins.isEmpty()) {
      errors += "Manifest contains zero plugins."
    }

    val seenIds = mutableSetOf<String>()
    manifest.plugins.forEach { entry ->
      validatePluginEntry(entry, seenIds, errors, warnings)
    }

    return if (errors.isEmpty()) {
      ManifestValidationResult.Valid(manifest = manifest, warnings = warnings)
    } else {
      ManifestValidationResult.Invalid(reasons = errors)
    }
  }

  private fun validatePluginEntry(
    entry: StremoPluginManifestEntry,
    seenIds: MutableSet<String>,
    errors: MutableList<String>,
    warnings: MutableList<String>,
  ) {
    if (entry.id.isBlank() || !seenIds.add(entry.id)) {
      errors += "Duplicate or blank plugin id '${entry.id}'."
    }
    if (entry.name.isBlank()) {
      errors += "Plugin '${entry.id}' is missing a name."
    }
    if (entry.version.major < 0 || entry.version.minor < 0 || entry.version.patch < 0) {
      errors += "Plugin '${entry.id}' has negative semantic version numbers."
    }
    if (runCatching { PluginCategory.valueOf(entry.category) }.isFailure) {
      errors += "Plugin '${entry.id}' declares unsupported category '${entry.category}'."
    }
    if (!entry.authorizedIntegration) {
      errors += "Plugin '${entry.id}' rejected: only authorized streaming integrations are permitted."
    }
    if (!entry.executablePayloadUrl.isNullOrBlank()) {
      errors += "Plugin '${entry.id}' rejected: executable payloads are prohibited."
    }
    if (entry.defaultConfig.pluginId != entry.id) {
      warnings += "Plugin '${entry.id}' config pluginId normalized."
    }

    entry.endpointUrl?.takeIf { it.isNotBlank() }?.let { endpoint ->
      if (!isSafeHttpsOrAssetUri(endpoint)) {
        errors += "Plugin '${entry.id}' has unsafe or non-HTTPS endpointUrl '$endpoint'."
      }
      if (hasForbiddenExecutableExtension(endpoint)) {
        errors += "Plugin '${entry.id}' endpoint references blocked binary artifact."
      }
    }

    entry.logoUrl?.takeIf { it.isNotBlank() }?.let { logo ->
      if (!isSafeHttpsOrAssetUri(logo)) {
        warnings += "Plugin '${entry.id}' logoUrl ignored because it is not HTTPS."
      }
    }
  }

  private fun hasForbiddenExecutableExtension(rawUrl: String): Boolean {
    val pathOnly = rawUrl.substringBefore('?').substringBefore('#').lowercase()
    return forbiddenExecutableExtensions.any { ext -> pathOnly.endsWith(ext) }
  }

  private fun isSafeHttpsOrAssetUri(raw: String): Boolean {
    if (raw.startsWith("asset://")) return !raw.contains("..")
    val uri = runCatching { URI(raw) }.getOrNull() ?: return false
    val host = uri.host ?: return false
    return uri.scheme?.lowercase() == "https" &&
      host.isNotBlank() &&
      uri.userInfo.isNullOrBlank() &&
      !NetworkSecurityUtils.isDisallowedPrivateHost(host)
  }
}
