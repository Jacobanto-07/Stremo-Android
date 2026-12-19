package com.example.domain.model

import kotlinx.serialization.Serializable

/**
 * Semantic versioning representation for STREMO plugins.
 */
@Serializable
data class PluginVersion(
  val major: Int,
  val minor: Int,
  val patch: Int,
  val preReleaseTag: String? = null,
) : Comparable<PluginVersion> {
  val formatted: String
    get() = buildString {
      append("v$major.$minor.$patch")
      if (!preReleaseTag.isNullOrBlank()) {
        append("-$preReleaseTag")
      }
    }

  override fun compareTo(other: PluginVersion): Int {
    val baseCompare = compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch })
    if (baseCompare != 0) return baseCompare
    return when {
      this.preReleaseTag.isNullOrBlank() && !other.preReleaseTag.isNullOrBlank() -> 1
      !this.preReleaseTag.isNullOrBlank() && other.preReleaseTag.isNullOrBlank() -> -1
      else -> (this.preReleaseTag ?: "").compareTo(other.preReleaseTag ?: "")
    }
  }

  companion object {
    fun parse(raw: String): PluginVersion? {
      val cleaned = raw.trim().removePrefix("v").removePrefix("V")
      val parts = cleaned.split("-", limit = 2)
      val nums = parts[0].split(".")
      if (nums.size < 2 || nums.size > 3) return null
      val major = nums[0].toIntOrNull() ?: return null
      val minor = nums[1].toIntOrNull() ?: return null
      val patch = if (nums.size == 3) nums[2].toIntOrNull() ?: return null else 0
      val tag = parts.getOrNull(1)?.takeIf { it.isNotBlank() }
      return PluginVersion(major = major, minor = minor, patch = patch, preReleaseTag = tag)
    }
  }
}

enum class PluginCategory(val displayName: String, val description: String) {
  CATALOG_PROVIDER(
    displayName = "Catalog",
    description = "Authorized metadata & catalog discovery providers",
  ),
  METADATA(
    displayName = "Metadata",
    description = "Artwork, cast, ratings, and editorial enrichment",
  ),
  SUBTITLES(
    displayName = "Subtitles",
    description = "Multi-language closed captions and timed-text schemas",
  ),
  STREAM_SOURCE(
    displayName = "Providers",
    description = "Authorized streaming & deep-link provider contracts",
  ),
  UTILITY(
    displayName = "Utility",
    description = "Manifest verification, diagnostics, and library sync tools",
  ),
}

enum class PluginStatus(val label: String) {
  AVAILABLE("Available"),
  ACTIVE("Active"),
  DISABLED("Disabled"),
  UPDATE_AVAILABLE("Update Ready"),
  PHASE_LOCKED("Playback Deferred"),
  ERROR("Error"),
}

enum class PluginInstallState(val label: String) {
  NOT_INSTALLED("Not Installed"),
  INSTALLING("Installing…"),
  INSTALLED("Installed"),
  UPDATING("Updating…"),
  UNINSTALLING("Removing…"),
  FAILED("Failed"),
}

enum class RepositoryTrustTier(val label: String) {
  OFFICIAL_STREMO("Official STREMO"),
  VERIFIED_PARTNER("Authorized Partner"),
  COMMUNITY_STAGED("Custom HTTPS"),
}

enum class RepositorySyncStatus(val label: String) {
  SCHEMA_READY("Ready"),
  SYNCED("Synced"),
  SYNCING("Syncing…"),
  SYNC_DEFERRED("Cached"),
  OFFLINE("Offline"),
  VALIDATION_ERROR("Validation Error"),
}

enum class PluginFilterTab(val label: String) {
  ALL("All"),
  INSTALLED("Installed"),
  UPDATES("Updates"),
  AVAILABLE("Discover"),
}

enum class PluginErrorSeverity(val label: String) {
  WARNING("Warning"),
  ERROR("Error"),
  CRITICAL("Rejected"),
}

/**
 * Strongly-typed configuration interface for STREMO plugins.
 * Persisted cleanly in Room without executing untrusted third-party code.
 */
@Serializable
sealed interface PluginConfigField {
  val key: String
  val label: String
  val description: String

  @Serializable
  data class ToggleField(
    override val key: String,
    override val label: String,
    override val description: String,
    val enabled: Boolean,
  ) : PluginConfigField

  @Serializable
  data class TextField(
    override val key: String,
    override val label: String,
    override val description: String,
    val value: String,
    val placeholder: String = "",
  ) : PluginConfigField

  @Serializable
  data class SelectField(
    override val key: String,
    override val label: String,
    override val description: String,
    val selectedOption: String,
    val options: List<String>,
  ) : PluginConfigField
}

@Serializable
data class PluginConfiguration(
  val pluginId: String,
  val schemaVersion: Int = 1,
  val fields: List<PluginConfigField> = emptyList(),
)

/**
 * Contract for reading/updating plugin configuration state.
 */
interface PluginConfigurationController {
  suspend fun updateBooleanField(pluginId: String, key: String, value: Boolean)
  suspend fun updateSelectField(pluginId: String, key: String, option: String)
  suspend fun updateTextField(pluginId: String, key: String, value: String)
  suspend fun resetConfiguration(pluginId: String)
}

data class PluginRepository(
  val id: String,
  val name: String,
  val owner: String,
  val manifestUrl: String,
  val trustTier: RepositoryTrustTier,
  val syncStatus: RepositorySyncStatus,
  val schemaVersion: String,
  val description: String,
  val pluginCount: Int,
  val isOfficialStremo: Boolean,
  val isAutoDiscoveryEnabled: Boolean = true,
  val lastSyncedAtMillis: Long? = null,
  val lastLatencyMs: Long? = null,
  val lastErrorMessage: String? = null,
  val isCustomAdded: Boolean = false,
)

data class Plugin(
  val id: String,
  val name: String,
  val summary: String,
  val author: String,
  val version: PluginVersion,
  val category: PluginCategory,
  val status: PluginStatus,
  val installState: PluginInstallState,
  val repositoryId: String,
  val manifestSchemaVersion: String,
  val capabilities: List<String>,
  val configuration: PluginConfiguration,
  val isPhase1Executable: Boolean = false,
  val availableVersion: PluginVersion? = null,
  val logoUrl: String? = null,
  val accentColorHex: String? = null,
  val endpointUrl: String? = null,
  val authorizedIntegration: Boolean = true,
  val lastErrorMessage: String? = null,
  val lastCheckedAtMillis: Long? = null,
) {
  val hasUpdate: Boolean
    get() =
      installState == PluginInstallState.INSTALLED &&
        availableVersion != null &&
        availableVersion > version
}

data class PluginErrorReport(
  val id: Long = 0L,
  val pluginId: String?,
  val repositoryId: String?,
  val source: String,
  val message: String,
  val severity: PluginErrorSeverity,
  val createdAtMillis: Long,
)

data class RepositoryConnectivityResult(
  val repositoryId: String,
  val manifestUrl: String,
  val isReachable: Boolean,
  val isManifestValid: Boolean,
  val latencyMs: Long,
  val httpStatusCode: Int?,
  val discoveredPluginCount: Int,
  val availablePluginCount: Int,
  val message: String,
  val checkedAtMillis: Long,
)

data class PluginAvailabilityResult(
  val pluginId: String,
  val isAvailable: Boolean,
  val latencyMs: Long,
  val statusCode: Int?,
  val message: String,
  val checkedAtMillis: Long,
)

/**
 * STREMO-owned JSON manifest schema DTOs.
 * Supports validated HTTPS & bundled JSON manifest ingestion without executing untrusted binaries.
 */
@Serializable
data class StremoRepositoryManifest(
  val schemaVersion: String,
  val repositoryId: String,
  val publisher: String,
  val generatedAtIso: String,
  val plugins: List<StremoPluginManifestEntry>,
  val name: String = "",
  val description: String = "",
  val trustTier: String = RepositoryTrustTier.VERIFIED_PARTNER.name,
  val authorizedRepository: Boolean = true,
)

@Serializable
data class StremoPluginManifestEntry(
  val id: String,
  val name: String,
  val summary: String,
  val author: String,
  val version: PluginVersion,
  val category: String,
  val capabilities: List<String>,
  val minAppVersionCode: Int,
  val defaultConfig: PluginConfiguration,
  val logoUrl: String? = null,
  val accentColorHex: String? = null,
  val endpointUrl: String? = null,
  val authorizedIntegration: Boolean = true,
  val playbackDeferred: Boolean = false,
  val executablePayloadUrl: String? = null,
)
