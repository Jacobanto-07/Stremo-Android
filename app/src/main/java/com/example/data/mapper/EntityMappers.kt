package com.example.data.mapper

import com.example.database.entity.MediaEntity
import com.example.database.entity.PlaybackProgressEntity
import com.example.database.entity.PluginEntity
import com.example.database.entity.PluginErrorLogEntity
import com.example.database.entity.PluginRepositoryEntity
import com.example.database.entity.SeriesEpisodeEntity
import com.example.database.entity.SeriesSeasonEntity
import com.example.database.entity.UserPreferenceEntity
import com.example.domain.model.ArtworkKey
import com.example.domain.model.CastMember
import com.example.domain.model.CatalogSection
import com.example.domain.model.MediaItem
import com.example.domain.model.MediaType
import com.example.domain.model.PlaybackProgress
import com.example.domain.model.Plugin
import com.example.domain.model.PluginCategory
import com.example.domain.model.PluginConfiguration
import com.example.domain.model.PluginErrorReport
import com.example.domain.model.PluginErrorSeverity
import com.example.domain.model.PluginInstallState
import com.example.domain.model.PluginRepository
import com.example.domain.model.PluginStatus
import com.example.domain.model.PluginVersion
import com.example.domain.model.RepositorySyncStatus
import com.example.domain.model.RepositoryTrustTier
import com.example.domain.model.SeriesEpisode
import com.example.domain.model.SeriesSeason
import com.example.domain.model.StreamFormat
import com.example.domain.repository.UserSettings
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object EntityMappers {
  val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
  }

  fun MediaEntity.toDomain(): MediaItem {
    val parsedType = runCatching { MediaType.valueOf(type) }.getOrDefault(MediaType.MOVIE)
    val parsedArtwork =
      runCatching { ArtworkKey.valueOf(artworkKey) }.getOrDefault(ArtworkKey.POSTER_CYBERPUNK)
    val parsedSections =
      sectionsCsv
        .split("|")
        .filter { it.isNotBlank() }
        .mapNotNull { runCatching { CatalogSection.valueOf(it) }.getOrNull() }
        .toSet()
    val parsedCastNames = castCsv.split("|").filter { it.isNotBlank() }
    val parsedCastMembers =
      runCatching { json.decodeFromString<List<CastMember>>(castJson) }
        .getOrDefault(emptyList())
        .ifEmpty { parsedCastNames.map { CastMember(name = it) } }

    return MediaItem(
      id = id,
      tmdbId = tmdbId,
      title = title,
      tagline = tagline,
      synopsis = synopsis,
      type = parsedType,
      releaseYear = releaseYear,
      releaseDate = releaseDate,
      durationMinutes = durationMinutes,
      seasonCount = seasonCount,
      episodeCount = episodeCount,
      rating = rating,
      voteCount = voteCount,
      popularity = popularity,
      maturityRating = maturityRating,
      qualityBadge = qualityBadge,
      genres = genresCsv.split("|").filter { it.isNotBlank() },
      cast = parsedCastNames.ifEmpty { parsedCastMembers.map { it.name } },
      castMembers = parsedCastMembers,
      artworkKey = parsedArtwork,
      posterUrl = posterUrl,
      backdropUrl = backdropUrl,
      accentTintHex = accentTintHex,
      sections = parsedSections,
      isInLibrary = isInLibrary || isInWatchlist,
      isFavorite = isFavorite,
      isInWatchlist = isInWatchlist || isInLibrary,
      isSampleData = isSampleData,
    )
  }

  fun encodeCast(castMembers: List<CastMember>): String = json.encodeToString(castMembers)

  fun SeriesSeasonEntity.toDomain(): SeriesSeason =
    SeriesSeason(
      seriesId = seriesId,
      seasonNumber = seasonNumber,
      name = name,
      overview = overview,
      posterUrl = posterUrl,
      airDate = airDate,
      episodeCount = episodeCount,
    )

  fun SeriesEpisodeEntity.toDomain(): SeriesEpisode =
    SeriesEpisode(
      id = id,
      seriesId = seriesId,
      seasonNumber = seasonNumber,
      episodeNumber = episodeNumber,
      name = name,
      overview = overview,
      stillUrl = stillUrl,
      airDate = airDate,
      runtimeMinutes = runtimeMinutes,
      rating = rating,
    )

  fun PluginRepositoryEntity.toDomain(): PluginRepository =
    PluginRepository(
      id = id,
      name = name,
      owner = owner,
      manifestUrl = manifestUrl,
      trustTier =
        runCatching { RepositoryTrustTier.valueOf(trustTier) }
          .getOrDefault(RepositoryTrustTier.OFFICIAL_STREMO),
      syncStatus =
        runCatching { RepositorySyncStatus.valueOf(syncStatus) }
          .getOrDefault(RepositorySyncStatus.SCHEMA_READY),
      schemaVersion = schemaVersion,
      description = description,
      pluginCount = pluginCount,
      isOfficialStremo = isOfficialStremo,
      isAutoDiscoveryEnabled = isAutoDiscoveryEnabled,
      lastSyncedAtMillis = lastSyncedAtMillis,
      lastLatencyMs = lastLatencyMs,
      lastErrorMessage = lastErrorMessage,
      isCustomAdded = isCustomAdded,
    )

  fun PluginEntity.toDomain(): Plugin {
    val parsedConfig =
      runCatching { json.decodeFromString<PluginConfiguration>(configurationJson) }
        .getOrDefault(PluginConfiguration(pluginId = id))
    val availVersion =
      if (availableMajor != null && availableMinor != null && availablePatch != null) {
        PluginVersion(
          major = availableMajor,
          minor = availableMinor,
          patch = availablePatch,
          preReleaseTag = availablePreReleaseTag,
        )
      } else {
        null
      }
    return Plugin(
      id = id,
      name = name,
      summary = summary,
      author = author,
      version =
        PluginVersion(
          major = versionMajor,
          minor = versionMinor,
          patch = versionPatch,
          preReleaseTag = preReleaseTag,
        ),
      category =
        runCatching { PluginCategory.valueOf(category) }.getOrDefault(PluginCategory.UTILITY),
      status = runCatching { PluginStatus.valueOf(status) }.getOrDefault(PluginStatus.AVAILABLE),
      installState =
        runCatching { PluginInstallState.valueOf(installState) }
          .getOrDefault(PluginInstallState.NOT_INSTALLED),
      repositoryId = repositoryId,
      manifestSchemaVersion = manifestSchemaVersion,
      capabilities = capabilitiesCsv.split("|").filter { it.isNotBlank() },
      configuration = parsedConfig,
      isPhase1Executable = isPhase1Executable,
      availableVersion = availVersion,
      logoUrl = logoUrl,
      accentColorHex = accentColorHex,
      endpointUrl = endpointUrl,
      authorizedIntegration = authorizedIntegration,
      lastErrorMessage = lastErrorMessage,
      lastCheckedAtMillis = lastCheckedAtMillis,
    )
  }

  fun PluginErrorLogEntity.toDomain(): PluginErrorReport =
    PluginErrorReport(
      id = id,
      pluginId = pluginId,
      repositoryId = repositoryId,
      source = source,
      message = message,
      severity =
        runCatching { PluginErrorSeverity.valueOf(severity) }
          .getOrDefault(PluginErrorSeverity.ERROR),
      createdAtMillis = createdAtMillis,
    )

  fun encodeConfig(config: PluginConfiguration): String = json.encodeToString(config)

  fun UserPreferenceEntity.toDomain(): UserSettings =
    UserSettings(
      previewTvMode = previewTvMode,
      showSampleBadges = showSampleBadges,
      highContrastFocusRing = highContrastFocusRing,
      preferredMetadataLanguage = preferredMetadataLanguage,
      media3PlaceholderQuality = media3PlaceholderQuality,
    )

  fun PlaybackProgressEntity.toDomain(): PlaybackProgress =
    PlaybackProgress(
      progressKey = progressKey,
      mediaId = mediaId,
      seasonNumber = seasonNumber,
      episodeNumber = episodeNumber,
      episodeTitle = episodeTitle,
      positionMs = positionMs,
      durationMs = durationMs,
      completed = completed,
      sourcePluginId = sourcePluginId,
      sourcePluginName = sourcePluginName,
      lastStreamUrl = lastStreamUrl,
      lastFormat = runCatching { StreamFormat.valueOf(lastFormat) }.getOrDefault(StreamFormat.AUTO),
      updatedAtMillis = updatedAtMillis,
    )
}
