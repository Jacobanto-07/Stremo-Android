package com.example.provider

import com.example.data.mapper.EntityMappers
import com.example.database.dao.MediaDao
import com.example.database.dao.ProviderSourceDao
import com.example.database.entity.MediaEntity
import com.example.database.entity.ProviderSourceEntity
import com.example.database.entity.SeriesEpisodeEntity
import com.example.database.entity.SeriesSeasonEntity
import com.example.domain.model.ArtworkKey
import com.example.domain.model.CastMember
import com.example.domain.model.CatalogSection
import com.example.domain.model.MediaItem
import com.example.domain.model.MediaType
import com.example.domain.model.Plugin
import com.example.domain.model.PluginCategory
import com.example.domain.model.PluginConfigField
import com.example.domain.model.PluginErrorSeverity
import com.example.domain.model.PluginInstallState
import com.example.domain.model.PluginStatus
import com.example.domain.model.ProviderCatalogSyncSummary
import com.example.domain.model.ProviderConnectionValidationResult
import com.example.domain.model.ProviderCredentials
import com.example.domain.model.ProviderSourceCandidate
import com.example.domain.model.SourceAvailabilityStatus
import com.example.domain.model.StreamFormat
import com.example.domain.model.StremoStreamSourceDto
import com.example.domain.repository.PluginRepositoryStore
import com.example.playback.PlaybackSourceResolver
import com.example.playback.StreamUrlValidationResult
import com.example.playback.StreamUrlValidator
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.serialization.encodeToString

data class ProviderSourcesSnapshot(
  val candidates: List<ProviderSourceCandidate> = emptyList(),
  val activeProviderCount: Int = 0,
  val diagnostics: List<String> = emptyList(),
)

interface ProviderIntegrationManager {
  suspend fun syncAllEnabledProviders(): List<ProviderCatalogSyncSummary>
  suspend fun syncSingleProvider(pluginId: String): ProviderCatalogSyncSummary
  suspend fun resolveAndCheckSources(
    media: MediaItem,
    seasonNumber: Int? = null,
    episodeNumber: Int? = null,
  ): ProviderSourcesSnapshot
  suspend fun runAutomaticUpdatesIfNeeded(minIntervalMs: Long = DEFAULT_AUTO_UPDATE_INTERVAL_MS): Int
  suspend fun validateAndTestProvider(
    pluginId: String,
    catalogEndpointUrl: String? = null,
    streamEndpointUrl: String? = null,
    overrideCredentials: ProviderCredentials? = null,
  ): ProviderConnectionValidationResult =
    ProviderConnectionValidationResult(
      pluginId = pluginId,
      checkedEndpoint = streamEndpointUrl ?: catalogEndpointUrl ?: "",
      httpsValid = false,
      isReachable = false,
      summaryMessage = "Validation is unavailable in this environment.",
      isSuccess = false,
    )

  companion object {
    const val DEFAULT_AUTO_UPDATE_INTERVAL_MS: Long = 30 * 60 * 1000L
  }
}

@Singleton
class DefaultProviderIntegrationManager private constructor(
  private val pluginStore: PluginRepositoryStore,
  private val mediaDao: MediaDao,
  private val providerSourceDao: ProviderSourceDao,
  private val catalogClient: ProviderCatalogClient,
  private val playbackSourceResolver: PlaybackSourceResolver,
  private val credentialStore: ProviderCredentialStore?,
  @Suppress("UNUSED_PARAMETER") internalMarker: Boolean,
) : ProviderIntegrationManager {

  @Inject
  constructor(
    pluginStore: PluginRepositoryStore,
    mediaDao: MediaDao,
    providerSourceDao: ProviderSourceDao,
    catalogClient: ProviderCatalogClient,
    playbackSourceResolver: PlaybackSourceResolver,
    credentialStore: ProviderCredentialStore,
  ) : this(
    pluginStore = pluginStore,
    mediaDao = mediaDao,
    providerSourceDao = providerSourceDao,
    catalogClient = catalogClient,
    playbackSourceResolver = playbackSourceResolver,
    credentialStore = credentialStore,
    internalMarker = true,
  )

  constructor(
    pluginStore: PluginRepositoryStore,
    mediaDao: MediaDao,
    providerSourceDao: ProviderSourceDao,
    catalogClient: ProviderCatalogClient,
    playbackSourceResolver: PlaybackSourceResolver,
  ) : this(
    pluginStore = pluginStore,
    mediaDao = mediaDao,
    providerSourceDao = providerSourceDao,
    catalogClient = catalogClient,
    playbackSourceResolver = playbackSourceResolver,
    credentialStore = null,
    internalMarker = false,
  )

  override suspend fun syncAllEnabledProviders(): List<ProviderCatalogSyncSummary> {
    val activeProviders =
      pluginStore.observePlugins().first().filter { plugin ->
        plugin.isEligibleProvider() && !extractCatalogEndpoint(plugin).isNullOrBlank()
      }
    return activeProviders.map { syncProviderInternal(it) }
  }

  override suspend fun syncSingleProvider(pluginId: String): ProviderCatalogSyncSummary {
    val plugin =
      pluginStore.observePluginById(pluginId).first()
        ?: return ProviderCatalogSyncSummary(
          providerId = pluginId,
          providerName = pluginId,
          errorMessage = "Provider plugin not found.",
        )

    if (!plugin.authorizedIntegration) {
      val msg = "Blocked: '${plugin.name}' is not an authorized integration."
      pluginStore.reportPluginError(
        pluginId = plugin.id,
        repositoryId = plugin.repositoryId,
        source = "Policy Guard",
        message = msg,
        severity = PluginErrorSeverity.CRITICAL,
      )
      return ProviderCatalogSyncSummary(
        providerId = plugin.id,
        providerName = plugin.name,
        errorMessage = msg,
      )
    }

    if (plugin.installState != PluginInstallState.INSTALLED ||
      (plugin.status != PluginStatus.ACTIVE && plugin.status != PluginStatus.UPDATE_AVAILABLE)
    ) {
      return ProviderCatalogSyncSummary(
        providerId = plugin.id,
        providerName = plugin.name,
        errorMessage = "Install and enable '${plugin.name}' before syncing its catalog.",
      )
    }

    return syncProviderInternal(plugin)
  }

  private suspend fun syncProviderInternal(plugin: Plugin): ProviderCatalogSyncSummary {
    val endpointUrl = extractCatalogEndpoint(plugin)
    if (endpointUrl.isNullOrBlank()) {
      return ProviderCatalogSyncSummary(
        providerId = plugin.id,
        providerName = plugin.name,
        errorMessage =
          "No Authorized Catalog Feed URL configured. Enter an HTTPS JSON feed URL in Plugin Settings.",
      )
    }

    val authHeaders = credentialStore?.getAuthHeaders(plugin.id).orEmpty()
    val fetchResult =
      if (authHeaders.isEmpty()) catalogClient.fetchAndValidateCatalog(endpointUrl)
      else catalogClient.fetchAndValidateCatalog(endpointUrl, authHeaders)
    val now = System.currentTimeMillis()
    return when (fetchResult) {
      is ProviderCatalogFetchResult.Failure -> {
        pluginStore.reportPluginError(
          pluginId = plugin.id,
          repositoryId = plugin.repositoryId,
          source = "Provider Catalog Sync (${plugin.name})",
          message = fetchResult.reason,
          severity =
            if (fetchResult.isNetworkError) PluginErrorSeverity.WARNING
            else PluginErrorSeverity.ERROR,
        )
        ProviderCatalogSyncSummary(
          providerId = plugin.id,
          providerName = plugin.name,
          errorMessage = fetchResult.reason,
          syncedAtMillis = now,
        )
      }
      is ProviderCatalogFetchResult.Success -> {
        val displayName = fetchResult.catalog.providerName.ifBlank { plugin.name }
        val mediaEntities = mutableListOf<MediaEntity>()
        val seasonEntities = mutableListOf<SeriesSeasonEntity>()
        val episodeEntities = mutableListOf<SeriesEpisodeEntity>()
        val sourceEntities = mutableListOf<ProviderSourceEntity>()
        var moviesCount = 0
        var seriesCount = 0

        fetchResult.catalog.items.forEachIndexed { index, dto ->
          if (dto.id.isBlank() || dto.title.isBlank()) return@forEachIndexed
          val mediaType =
            if (dto.type.equals("SERIES", ignoreCase = true) ||
              dto.type.equals("TV", ignoreCase = true)
            ) {
              MediaType.SERIES
            } else {
              MediaType.MOVIE
            }
          if (mediaType == MediaType.MOVIE) moviesCount++ else seriesCount++

          val year =
            dto.releaseDate.take(4).toIntOrNull()
              ?: 2026
          val castMembers =
            dto.cast.map { c ->
              CastMember(
                id = c.id,
                name = c.name,
                character = c.character,
                profileUrl = c.profileUrl?.takeIf { it.startsWith("https://") },
              )
            }
          val defaultSection =
            if (mediaType == MediaType.MOVIE) CatalogSection.RECENTLY_ADDED.name
            else CatalogSection.POPULAR_SERIES.name
          val totalEpisodes = dto.seasons.sumOf { it.episodes.size }.takeIf { it > 0 }

          mediaEntities +=
            MediaEntity(
              id = dto.id,
              tmdbId = dto.tmdbId,
              title = dto.title,
              tagline = dto.tagline,
              synopsis = dto.synopsis,
              type = mediaType.name,
              releaseYear = year,
              releaseDate = dto.releaseDate,
              durationMinutes = dto.durationMinutes,
              seasonCount = dto.seasons.size.takeIf { it > 0 },
              episodeCount = totalEpisodes,
              rating = dto.rating,
              voteCount = dto.voteCount,
              popularity = dto.popularity,
              maturityRating = dto.maturityRating.ifBlank { "NR" },
              qualityBadge = dto.qualityBadge.ifBlank { "HD" },
              genresCsv = dto.genres.joinToString("|"),
              castCsv = castMembers.joinToString("|") { it.name },
              castJson = EntityMappers.encodeCast(castMembers),
              artworkKey =
                if (mediaType == MediaType.MOVIE) ArtworkKey.FEATURED_NEBULA.name
                else ArtworkKey.POSTER_ODYSSEY.name,
              posterUrl = dto.posterUrl?.takeIf { it.startsWith("https://") },
              backdropUrl = dto.backdropUrl?.takeIf { it.startsWith("https://") },
              accentTintHex = if (mediaType == MediaType.MOVIE) 0xFF38BDF8L else 0xFFA78BFAL,
              sectionsCsv = defaultSection,
              isInLibrary = false,
              isFavorite = false,
              isInWatchlist = false,
              isSampleData = false,
              sortOrder = 500 + index,
            )

          // Movie-level (or title-level) authorized sources
          sourceEntities +=
            mapSourcesToEntities(
              mediaId = dto.id,
              seasonNumber = null,
              episodeNumber = null,
              providerId = plugin.id,
              providerName = displayName,
              sources = dto.sources,
              timestamp = now,
            )

          dto.seasons.forEach { seasonDto ->
            seasonEntities +=
              SeriesSeasonEntity(
                seriesId = dto.id,
                seasonNumber = seasonDto.seasonNumber,
                name = seasonDto.name.ifBlank { "Season ${seasonDto.seasonNumber}" },
                overview = seasonDto.overview,
                posterUrl = seasonDto.posterUrl?.takeIf { it.startsWith("https://") },
                airDate = seasonDto.airDate,
                episodeCount = seasonDto.episodes.size,
              )
            seasonDto.episodes.forEach { epDto ->
              episodeEntities +=
                SeriesEpisodeEntity(
                  id = "${dto.id}_s${seasonDto.seasonNumber}_e${epDto.episodeNumber}",
                  seriesId = dto.id,
                  seasonNumber = seasonDto.seasonNumber,
                  episodeNumber = epDto.episodeNumber,
                  name = epDto.name,
                  overview = epDto.overview,
                  stillUrl = epDto.stillUrl?.takeIf { it.startsWith("https://") },
                  airDate = epDto.airDate,
                  runtimeMinutes = epDto.runtimeMinutes,
                  rating = epDto.rating,
                )
              sourceEntities +=
                mapSourcesToEntities(
                  mediaId = dto.id,
                  seasonNumber = seasonDto.seasonNumber,
                  episodeNumber = epDto.episodeNumber,
                  providerId = plugin.id,
                  providerName = displayName,
                  sources = epDto.sources,
                  timestamp = now,
                )
            }
          }
        }

        if (mediaEntities.isNotEmpty()) {
          mediaDao.upsertMediaPreservingUserState(mediaEntities, mergeSections = true)
        }
        if (seasonEntities.isNotEmpty()) {
          mediaDao.insertSeasons(seasonEntities)
        }
        if (episodeEntities.isNotEmpty()) {
          mediaDao.insertEpisodes(episodeEntities)
        }
        providerSourceDao.deleteSourcesByProvider(plugin.id)
        if (sourceEntities.isNotEmpty()) {
          providerSourceDao.insertSources(sourceEntities)
        }

        ProviderCatalogSyncSummary(
          providerId = plugin.id,
          providerName = displayName,
          moviesImported = moviesCount,
          seriesImported = seriesCount,
          episodesImported = episodeEntities.size,
          sourcesImported = sourceEntities.size,
          errorMessage = null,
          syncedAtMillis = now,
        )
      }
    }
  }

  override suspend fun resolveAndCheckSources(
    media: MediaItem,
    seasonNumber: Int?,
    episodeNumber: Int?,
  ): ProviderSourcesSnapshot = coroutineScope {
    val resolved =
      playbackSourceResolver.resolveSources(
        media = media,
        seasonNumber = seasonNumber,
        episodeNumber = episodeNumber,
      )
    val storedSourceIds =
      providerSourceDao
        .getSourcesForMediaOnce(media.id, seasonNumber, episodeNumber)
        .map { it.id }
        .toSet()

    val probed =
      resolved.sources
        .map { source ->
          async {
            val probe = catalogClient.probeSourceAvailability(source)
            ProviderSourceCandidate(
              source = source,
              availabilityStatus = probe.status,
              latencyMs = probe.latencyMs.takeIf { it > 0L },
              statusMessage = probe.message.ifBlank { probe.status.label },
              isFromCatalogFeed = source.id in storedSourceIds,
            )
          }
        }
        .awaitAll()
        .sortedWith(
          compareBy<ProviderSourceCandidate> { availabilityRank(it.availabilityStatus) }
            .thenBy { it.latencyMs ?: Long.MAX_VALUE }
            .thenBy { it.providerName }
        )

    ProviderSourcesSnapshot(
      candidates = probed,
      activeProviderCount = resolved.activeProviderPlugins.size,
      diagnostics = resolved.diagnosticMessages,
    )
  }

  override suspend fun runAutomaticUpdatesIfNeeded(minIntervalMs: Long): Int {
    pluginStore.ensureSeeded()
    val now = System.currentTimeMillis()
    val repos = pluginStore.observeRepositories().first()
    var refreshedRepos = 0
    repos
      .filter { it.isAutoDiscoveryEnabled }
      .filter { repo ->
        val last = repo.lastSyncedAtMillis
        last == null || (now - last) >= minIntervalMs
      }
      .forEach { repo ->
        val res = pluginStore.refreshRepository(repo.id)
        if (res.isManifestValid) refreshedRepos++
      }
    syncAllEnabledProviders()
    return refreshedRepos
  }

  override suspend fun validateAndTestProvider(
    pluginId: String,
    catalogEndpointUrl: String?,
    streamEndpointUrl: String?,
    overrideCredentials: ProviderCredentials?,
  ): ProviderConnectionValidationResult {
    val plugin = pluginStore.observePluginById(pluginId).first()
    val effectiveCatalog =
      catalogEndpointUrl?.trim()?.takeIf { it.isNotBlank() }
        ?: plugin?.let { extractCatalogEndpoint(it) }.orEmpty()
    val effectiveStream =
      streamEndpointUrl?.trim()?.takeIf { it.isNotBlank() }
        ?: plugin?.let { extractStreamEndpoint(it) }.orEmpty()
    val authHeaders =
      overrideCredentials?.toHttpHeaders()
        ?: credentialStore?.getAuthHeaders(pluginId).orEmpty()
    val authModeLabel =
      when {
        authHeaders.containsKey("Authorization") -> "Auth header attached"
        authHeaders.isNotEmpty() -> "API key header attached"
        else -> "No auth header"
      }

    if (effectiveCatalog.isBlank() && effectiveStream.isBlank()) {
      return ProviderConnectionValidationResult(
        pluginId = pluginId,
        checkedEndpoint = "",
        httpsValid = false,
        isReachable = false,
        authStatusLabel = authModeLabel,
        summaryMessage =
          "Enter an authorized HTTPS Catalog Feed URL (JSON) or HLS/DASH/MP4 Stream URL before validating.",
        isSuccess = false,
      )
    }

    if (effectiveStream.contains("api.themoviedb.org") || effectiveCatalog.contains("api.themoviedb.org")) {
      return ProviderConnectionValidationResult(
        pluginId = pluginId,
        checkedEndpoint = effectiveStream.ifBlank { effectiveCatalog },
        httpsValid = true,
        isReachable = false,
        authStatusLabel = authModeLabel,
        summaryMessage =
          "TMDB endpoints supply metadata only and cannot be used as authorized video playback sources.",
        isSuccess = false,
      )
    }

    // Prefer validating the Catalog JSON feed if configured, because it provides structured source counts
    if (effectiveCatalog.isNotBlank()) {
      val catalogCheck =
        if (authHeaders.isEmpty()) catalogClient.fetchAndValidateCatalog(effectiveCatalog)
        else catalogClient.fetchAndValidateCatalog(effectiveCatalog, authHeaders)

      return when (catalogCheck) {
        is ProviderCatalogFetchResult.Failure -> {
          val isAuthErr = catalogCheck.httpStatusCode == 401 || catalogCheck.httpStatusCode == 403
          val httpsOk = effectiveCatalog.startsWith("https://")
          ProviderConnectionValidationResult(
            pluginId = pluginId,
            checkedEndpoint = catalogCheck.normalizedUrl,
            httpsValid = httpsOk,
            isReachable = catalogCheck.httpStatusCode != null,
            httpStatusCode = catalogCheck.httpStatusCode,
            authStatusLabel =
              when {
                isAuthErr -> "Rejected (HTTP ${catalogCheck.httpStatusCode})"
                catalogCheck.httpStatusCode != null -> "Accepted"
                else -> authModeLabel
              },
            isAuthError = isAuthErr,
            schemaValid = false,
            latencyMs = catalogCheck.latencyMs.takeIf { it > 0L },
            summaryMessage = catalogCheck.reason,
            isSuccess = false,
          )
        }
        is ProviderCatalogFetchResult.Success -> {
          val allSources =
            catalogCheck.catalog.items.flatMap { item ->
              item.sources + item.seasons.flatMap { s -> s.episodes.flatMap { it.sources } }
            }.filter { it.isAuthorized }
          var hls = 0
          var dash = 0
          var mp4 = 0
          allSources.forEach { dto ->
            val check = StreamUrlValidator.validateStreamUrl(dto.streamUrl)
            if (check !is StreamUrlValidationResult.Valid) return@forEach
            when (StreamUrlValidator.inferStreamFormat(check.normalizedUrl, dto.format)) {
              StreamFormat.HLS -> hls++
              StreamFormat.DASH -> dash++
              StreamFormat.PROGRESSIVE_MP4 -> mp4++
              StreamFormat.AUTO -> Unit
            }
          }
          val playableTotal = hls + dash + mp4
          val validSourcesTotal =
            allSources.count { StreamUrlValidator.validateStreamUrl(it.streamUrl) is StreamUrlValidationResult.Valid }
          val summary =
            if (validSourcesTotal > 0) {
              "Validated ${catalogCheck.catalog.providerName.ifBlank { plugin?.name ?: "provider" }} • ${catalogCheck.catalog.items.size} titles, $validSourcesTotal authorized sources (${formatCounts(hls, dash, mp4)})."
            } else {
              "Catalog reachable and authorized, but contains 0 valid HTTPS HLS/DASH/MP4 stream URLs."
            }
          ProviderConnectionValidationResult(
            pluginId = pluginId,
            checkedEndpoint = catalogCheck.normalizedUrl,
            httpsValid = true,
            isReachable = true,
            httpStatusCode = catalogCheck.httpStatusCode,
            authStatusLabel = if (authHeaders.isNotEmpty()) "Authenticated" else "Public HTTPS",
            schemaValid = true,
            playableSourceCount = validSourcesTotal.coerceAtLeast(playableTotal),
            hlsCount = hls,
            dashCount = dash,
            mp4Count = mp4,
            latencyMs = catalogCheck.latencyMs.takeIf { it > 0L },
            summaryMessage = summary,
            isSuccess = validSourcesTotal > 0,
          )
        }
      }
    }

    // Otherwise validate the direct stream / resolver endpoint
    val streamCheck = StreamUrlValidator.validateStreamUrl(effectiveStream)
    if (streamCheck is StreamUrlValidationResult.Invalid) {
      return ProviderConnectionValidationResult(
        pluginId = pluginId,
        checkedEndpoint = effectiveStream,
        httpsValid = effectiveStream.startsWith("https://"),
        isReachable = false,
        authStatusLabel = authModeLabel,
        summaryMessage = streamCheck.reason,
        isSuccess = false,
      )
    }
    val normalizedStream = (streamCheck as StreamUrlValidationResult.Valid).normalizedUrl
    val inferred = StreamUrlValidator.inferStreamFormat(normalizedStream)
    val probe =
      catalogClient.probeSourceAvailability(
        com.example.domain.model.AuthorizedPlaybackSource(
          id = "${pluginId}_validation_probe",
          pluginId = pluginId,
          pluginName = plugin?.name ?: pluginId,
          label = "Validation Probe",
          streamUrl = normalizedStream,
          format = inferred,
          requestHeaders = authHeaders,
        )
      )
    val isAuthErr = probe.httpStatusCode == 401 || probe.httpStatusCode == 403
    val hls = if (probe.isAvailable && inferred == StreamFormat.HLS) 1 else 0
    val dash = if (probe.isAvailable && inferred == StreamFormat.DASH) 1 else 0
    val mp4 = if (probe.isAvailable && inferred == StreamFormat.PROGRESSIVE_MP4) 1 else 0
    val summary =
      if (probe.isAvailable) {
        "Stream endpoint reachable (${inferred.displayName}) • ${probe.message}."
      } else {
        probe.message.ifBlank { "Stream endpoint unavailable." }
      }
    return ProviderConnectionValidationResult(
      pluginId = pluginId,
      checkedEndpoint = normalizedStream,
      httpsValid = true,
      isReachable = probe.httpStatusCode != null,
      httpStatusCode = probe.httpStatusCode,
      authStatusLabel =
        when {
          isAuthErr -> "Rejected (HTTP ${probe.httpStatusCode})"
          probe.isAvailable && authHeaders.isNotEmpty() -> "Authenticated"
          probe.isAvailable -> "Public HTTPS"
          else -> authModeLabel
        },
      isAuthError = isAuthErr,
      schemaValid = probe.isAvailable,
      playableSourceCount = if (probe.isAvailable) 1 else 0,
      hlsCount = hls,
      dashCount = dash,
      mp4Count = mp4,
      latencyMs = probe.latencyMs.takeIf { it > 0L },
      summaryMessage = summary,
      isSuccess = probe.isAvailable,
    )
  }

  private fun formatCounts(hls: Int, dash: Int, mp4: Int): String =
    buildList {
      if (hls > 0) add("$hls HLS")
      if (dash > 0) add("$dash DASH")
      if (mp4 > 0) add("$mp4 MP4")
    }.joinToString(" • ").ifEmpty { "Auto format" }

  private fun extractStreamEndpoint(plugin: Plugin): String? =
    plugin.configuration.fields
      .filterIsInstance<PluginConfigField.TextField>()
      .firstOrNull {
        it.key == "authorized_stream_endpoint" ||
          it.key == "stream_url" ||
          it.key == "resolver_endpoint"
      }
      ?.value
      ?.trim()
      ?.takeIf { it.isNotBlank() }

  private fun Plugin.isEligibleProvider(): Boolean =
    installState == PluginInstallState.INSTALLED &&
      (status == PluginStatus.ACTIVE || status == PluginStatus.UPDATE_AVAILABLE) &&
      authorizedIntegration &&
      (category == PluginCategory.CATALOG_PROVIDER || category == PluginCategory.STREAM_SOURCE)

  private fun extractCatalogEndpoint(plugin: Plugin): String? =
    plugin.configuration.fields
      .filterIsInstance<PluginConfigField.TextField>()
      .firstOrNull {
        it.key == "catalog_endpoint_url" || it.key == "catalog_feed_url"
      }
      ?.value
      ?.trim()
      ?.takeIf { it.isNotBlank() }

  private fun mapSourcesToEntities(
    mediaId: String,
    seasonNumber: Int?,
    episodeNumber: Int?,
    providerId: String,
    providerName: String,
    sources: List<StremoStreamSourceDto>,
    timestamp: Long,
  ): List<ProviderSourceEntity> {
    return sources.mapNotNull { dto ->
      if (!dto.isAuthorized) return@mapNotNull null
      val check = StreamUrlValidator.validateStreamUrl(dto.streamUrl)
      if (check !is StreamUrlValidationResult.Valid) return@mapNotNull null
      val validSubtitles =
        dto.subtitleTracks.filter { StreamUrlValidator.validateSubtitleUrl(it.subtitleUrl) != null }
      val format = StreamUrlValidator.inferStreamFormat(check.normalizedUrl, dto.format)
      val uniqueId = "${providerId}_${mediaId}_${seasonNumber ?: "m"}_${episodeNumber ?: "0"}_${dto.id}"
      ProviderSourceEntity(
        id = uniqueId,
        mediaId = mediaId,
        seasonNumber = seasonNumber,
        episodeNumber = episodeNumber,
        providerPluginId = providerId,
        providerName = providerName,
        label = dto.label.ifBlank { "$providerName (${format.displayName})" },
        streamUrl = check.normalizedUrl,
        format = format.name,
        qualityLabel = dto.qualityLabel.ifBlank { "Auto" },
        audioLanguagesCsv = dto.audioLanguages.joinToString("|"),
        subtitlesJson = EntityMappers.json.encodeToString(validSubtitles),
        isAuthorized = true,
        updatedAtMillis = timestamp,
      )
    }
  }

  private fun availabilityRank(status: SourceAvailabilityStatus): Int =
    when (status) {
      SourceAvailabilityStatus.AVAILABLE -> 0
      SourceAvailabilityStatus.CHECKING -> 1
      SourceAvailabilityStatus.NOT_CONFIGURED -> 2
      SourceAvailabilityStatus.ERROR -> 3
      SourceAvailabilityStatus.UNAVAILABLE -> 4
    }
}
