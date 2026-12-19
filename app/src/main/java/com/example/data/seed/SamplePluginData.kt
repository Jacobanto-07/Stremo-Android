package com.example.data.seed

import com.example.database.entity.PluginEntity
import com.example.database.entity.PluginRepositoryEntity
import com.example.domain.model.PluginCategory
import com.example.domain.model.PluginConfigField
import com.example.domain.model.PluginConfiguration
import com.example.domain.model.PluginInstallState
import com.example.domain.model.PluginStatus
import com.example.domain.model.RepositorySyncStatus
import com.example.domain.model.RepositoryTrustTier
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object SamplePluginData {
  private val json = Json { encodeDefaults = true }

  const val OFFICIAL_MANIFEST_ASSET_URL = "asset://stremo_official_manifest.json"
  const val PARTNERS_MANIFEST_ASSET_URL = "asset://stremo_authorized_providers_manifest.json"

  fun createSeedRepositories(): List<PluginRepositoryEntity> =
    listOf(
      PluginRepositoryEntity(
        id = "repo_stremo_official",
        name = "STREMO Official Registry",
        owner = "STREMO Core Architecture",
        manifestUrl = OFFICIAL_MANIFEST_ASSET_URL,
        trustTier = RepositoryTrustTier.OFFICIAL_STREMO.name,
        syncStatus = RepositorySyncStatus.SCHEMA_READY.name,
        schemaVersion = "1.1.0",
        description =
          "Primary STREMO-owned JSON manifest index providing authorized catalog, metadata, subtitle, and diagnostics plugins.",
        pluginCount = 5,
        isOfficialStremo = true,
        isAutoDiscoveryEnabled = true,
        isCustomAdded = false,
      ),
      PluginRepositoryEntity(
        id = "repo_stremo_labs",
        name = "STREMO Authorized Partners",
        owner = "STREMO Platform Team",
        manifestUrl = PARTNERS_MANIFEST_ASSET_URL,
        trustTier = RepositoryTrustTier.VERIFIED_PARTNER.name,
        syncStatus = RepositorySyncStatus.SCHEMA_READY.name,
        schemaVersion = "1.1.0",
        description =
          "Authorized partner deep-link availability indexes, watch-history connectors, and verified Media3 contracts.",
        pluginCount = 4,
        isOfficialStremo = false,
        isAutoDiscoveryEnabled = true,
        isCustomAdded = false,
      ),
    )

  fun createSeedPlugins(): List<PluginEntity> {
    val sampleCatalogConfig =
      json.encodeToString(
        PluginConfiguration(
          pluginId = "plugin_stremo_sample_catalog",
          schemaVersion = 1,
          fields =
            listOf(
              PluginConfigField.ToggleField(
                key = "include_4k_tags",
                label = "Display 4K / HDR Badges",
                description = "Shows resolution metadata tags on catalog cards.",
                enabled = true,
              ),
              PluginConfigField.SelectField(
                key = "default_sort",
                label = "Catalog Ordering",
                description = "Default sort order for showcase shelves.",
                selectedOption = "Editorial Curated",
                options = listOf("Editorial Curated", "Highest Rated", "Release Year"),
              ),
              PluginConfigField.TextField(
                key = "catalog_endpoint_url",
                label = "Authorized Catalog Feed URL",
                description = "Optional HTTPS STREMO provider catalog JSON URL supplying movies, episodes, and sources.",
                value = "",
                placeholder = "https://.../catalog.json",
              ),
            ),
        )
      )

    val editorialConfig =
      json.encodeToString(
        PluginConfiguration(
          pluginId = "plugin_editorial_metadata",
          schemaVersion = 1,
          fields =
            listOf(
              PluginConfigField.ToggleField(
                key = "show_cast_credits",
                label = "Include Cast Metadata",
                description = "Displays cast credits and character roles on detail views.",
                enabled = true,
              ),
              PluginConfigField.SelectField(
                key = "rating_scale",
                label = "Score Presentation",
                description = "Format used for media ratings across TV and mobile.",
                selectedOption = "10-Point Decimal",
                options = listOf("10-Point Decimal", "Percentage Match"),
              ),
            ),
        )
      )

    val subtitlesConfig =
      json.encodeToString(
        PluginConfiguration(
          pluginId = "plugin_subtitles_contract",
          schemaVersion = 1,
          fields =
            listOf(
              PluginConfigField.SelectField(
                key = "subtitle_size",
                label = "10-Foot TV Caption Scale",
                description = "Preferred subtitle scale for Android TV and Firestick.",
                selectedOption = "Large (TV Optimized)",
                options = listOf("Standard", "Large (TV Optimized)", "Extra Large"),
              ),
              PluginConfigField.ToggleField(
                key = "auto_sdh",
                label = "Prefer SDH Captions",
                description = "Prioritize descriptive captions when available.",
                enabled = false,
              ),
              PluginConfigField.TextField(
                key = "preferred_lang",
                label = "Primary Caption Language",
                description = "BCP-47 language tag for subtitle selection.",
                value = "en-US",
                placeholder = "e.g. en-US, es-ES, fr-FR",
              ),
              PluginConfigField.TextField(
                key = "external_subtitle_url",
                label = "Authorized Subtitle Track URL",
                description = "Optional HTTPS WebVTT (.vtt), SRT, or TTML subtitle track loaded by Media3.",
                value = "",
                placeholder = "https://.../captions.vtt",
              ),
            ),
        )
      )

    val media3Config =
      json.encodeToString(
        PluginConfiguration(
          pluginId = "plugin_media3_source_adapter",
          schemaVersion = 1,
          fields =
            listOf(
              PluginConfigField.ToggleField(
                key = "prefer_hardware_decoder",
                label = "Prefer Hardware Video Decoder",
                description = "Configures AndroidX Media3 hardware codec preference.",
                enabled = true,
              ),
              PluginConfigField.SelectField(
                key = "abr_profile",
                label = "Adaptive Bitrate Target",
                description = "Preferred adaptive streaming buffer profile for Fire TV and mobile.",
                selectedOption = "Auto (Network Aware)",
                options = listOf("Data Saver", "Auto (Network Aware)", "Max Quality"),
              ),
              PluginConfigField.TextField(
                key = "authorized_stream_endpoint",
                label = "Authorized Stream / Resolver URL",
                description = "Optional HTTPS HLS (.m3u8), DASH (.mpd), MP4, or STREMO JSON source resolver URL.",
                value = "",
                placeholder = "https://.../stream.m3u8",
              ),
              PluginConfigField.TextField(
                key = "catalog_endpoint_url",
                label = "Authorized Catalog Feed URL",
                description = "Optional HTTPS STREMO provider catalog JSON URL for dynamic movies, seasons, and playback sources.",
                value = "",
                placeholder = "https://.../catalog.json",
              ),
            ),
        )
      )

    val diagnosticsConfig =
      json.encodeToString(
        PluginConfiguration(
          pluginId = "plugin_library_diagnostics",
          schemaVersion = 1,
          fields =
            listOf(
              PluginConfigField.ToggleField(
                key = "log_focus_events",
                label = "Track Focus Restoration",
                description = "Records D-pad navigation focus targets for TV diagnostics.",
                enabled = true,
              ),
            ),
        )
      )

    val verifierConfig =
      json.encodeToString(
        PluginConfiguration(
          pluginId = "plugin_manifest_validator",
          schemaVersion = 1,
          fields =
            listOf(
              PluginConfigField.ToggleField(
                key = "strict_schema",
                label = "Strict Manifest Schema Validation",
                description = "Rejects manifests missing required schemaVersion or authorization flags.",
                enabled = true,
              ),
              PluginConfigField.ToggleField(
                key = "auto_discover_startup",
                label = "Auto-Discover on Launch",
                description = "Automatically refreshes verified repositories when STREMO launches.",
                enabled = true,
              ),
            ),
        )
      )

    return listOf(
      PluginEntity(
        id = "plugin_stremo_sample_catalog",
        name = "STREMO Showcase Catalog",
        summary =
          "Offline-ready curated showcase catalog supplying editorial movies, series, and fallback artwork.",
        author = "STREMO Core",
        versionMajor = 1,
        versionMinor = 0,
        versionPatch = 0,
        preReleaseTag = null,
        category = PluginCategory.CATALOG_PROVIDER.name,
        status = PluginStatus.ACTIVE.name,
        installState = PluginInstallState.INSTALLED.name,
        repositoryId = "repo_stremo_official",
        manifestSchemaVersion = "1.1.0",
        capabilitiesCsv = "Offline Fallback|Editorial Shelves|Genre Indexing",
        configurationJson = sampleCatalogConfig,
        defaultConfigJson = sampleCatalogConfig,
        isPhase1Executable = true,
        availableMajor = 1,
        availableMinor = 1,
        availablePatch = 0,
        accentColorHex = "#8B5CF6",
        endpointUrl = OFFICIAL_MANIFEST_ASSET_URL,
        authorizedIntegration = true,
      ),
      PluginEntity(
        id = "plugin_editorial_metadata",
        name = "Cinematic Metadata Enricher",
        summary =
          "Authorized cast credits, localized synopsis formatting, and parental maturity classification.",
        author = "STREMO Core",
        versionMajor = 1,
        versionMinor = 2,
        versionPatch = 0,
        preReleaseTag = "schema",
        category = PluginCategory.METADATA.name,
        status = PluginStatus.ACTIVE.name,
        installState = PluginInstallState.INSTALLED.name,
        repositoryId = "repo_stremo_official",
        manifestSchemaVersion = "1.1.0",
        capabilitiesCsv = "Cast Lists|Synopsis Localization|Ratings Schema",
        configurationJson = editorialConfig,
        defaultConfigJson = editorialConfig,
        isPhase1Executable = false,
        accentColorHex = "#A78BFA",
        endpointUrl = OFFICIAL_MANIFEST_ASSET_URL,
        authorizedIntegration = true,
      ),
      PluginEntity(
        id = "plugin_subtitles_contract",
        name = "Timed-Text Subtitle Engine",
        summary =
          "Authorized WebVTT, SRT, and CEA-708 closed-caption styling & language preference provider.",
        author = "STREMO Media Labs",
        versionMajor = 1,
        versionMinor = 0,
        versionPatch = 0,
        preReleaseTag = null,
        category = PluginCategory.SUBTITLES.name,
        status = PluginStatus.AVAILABLE.name,
        installState = PluginInstallState.NOT_INSTALLED.name,
        repositoryId = "repo_stremo_official",
        manifestSchemaVersion = "1.1.0",
        capabilitiesCsv = "WebVTT / SRT|TV Caption Scaling|SDH Priority",
        configurationJson = subtitlesConfig,
        defaultConfigJson = subtitlesConfig,
        isPhase1Executable = false,
        accentColorHex = "#34D399",
        endpointUrl = OFFICIAL_MANIFEST_ASSET_URL,
        authorizedIntegration = true,
      ),
      PluginEntity(
        id = "plugin_media3_source_adapter",
        name = "Media3 Playback Adapter",
        summary =
          "Authorized AndroidX Media3 HLS, DASH, and progressive MP4 playback resolver with adaptive bitrate and hardware decode controls.",
        author = "STREMO Media Labs",
        versionMajor = 1,
        versionMinor = 0,
        versionPatch = 0,
        preReleaseTag = null,
        category = PluginCategory.STREAM_SOURCE.name,
        status = PluginStatus.AVAILABLE.name,
        installState = PluginInstallState.NOT_INSTALLED.name,
        repositoryId = "repo_stremo_labs",
        manifestSchemaVersion = "1.1.0",
        capabilitiesCsv = "HLS / DASH / MP4|Hardware Decode|Adaptive Bitrate",
        configurationJson = media3Config,
        defaultConfigJson = media3Config,
        isPhase1Executable = false,
        accentColorHex = "#A78BFA",
        endpointUrl = PARTNERS_MANIFEST_ASSET_URL,
        authorizedIntegration = true,
      ),
      PluginEntity(
        id = "plugin_library_diagnostics",
        name = "Library & Focus Telemetry",
        summary =
          "Tracks Room database integrity, repository latency checks, and Firestick D-pad focus restoration.",
        author = "STREMO Core",
        versionMajor = 1,
        versionMinor = 2,
        versionPatch = 1,
        preReleaseTag = null,
        category = PluginCategory.UTILITY.name,
        status = PluginStatus.DISABLED.name,
        installState = PluginInstallState.INSTALLED.name,
        repositoryId = "repo_stremo_official",
        manifestSchemaVersion = "1.1.0",
        capabilitiesCsv = "Room Integrity|D-Pad Focus Check|Latency Probes",
        configurationJson = diagnosticsConfig,
        defaultConfigJson = diagnosticsConfig,
        isPhase1Executable = false,
        accentColorHex = "#67E8F9",
        endpointUrl = OFFICIAL_MANIFEST_ASSET_URL,
        authorizedIntegration = true,
      ),
      PluginEntity(
        id = "plugin_manifest_validator",
        name = "STREMO JSON Manifest Verifier",
        summary =
          "Enforces HTTPS transport, schema compliance, SemVer upgrade detection, and authorized-integration checks.",
        author = "STREMO Media Labs",
        versionMajor = 1,
        versionMinor = 0,
        versionPatch = 1,
        preReleaseTag = "rc1",
        category = PluginCategory.UTILITY.name,
        status = PluginStatus.UPDATE_AVAILABLE.name,
        installState = PluginInstallState.INSTALLED.name,
        repositoryId = "repo_stremo_labs",
        manifestSchemaVersion = "1.1.0",
        capabilitiesCsv = "Schema Validation|Policy Guard|SemVer Diff",
        configurationJson = verifierConfig,
        defaultConfigJson = verifierConfig,
        isPhase1Executable = false,
        availableMajor = 1,
        availableMinor = 1,
        availablePatch = 0,
        accentColorHex = "#38BDF8",
        endpointUrl = PARTNERS_MANIFEST_ASSET_URL,
        authorizedIntegration = true,
      ),
    )
  }
}
