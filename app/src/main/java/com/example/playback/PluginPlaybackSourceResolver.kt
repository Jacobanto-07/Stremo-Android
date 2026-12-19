package com.example.playback

import com.example.data.di.PluginOkHttpClient
import com.example.data.mapper.EntityMappers
import com.example.database.dao.ProviderSourceDao
import com.example.domain.model.AuthorizedPlaybackSource
import com.example.domain.model.AuthorizedSubtitleTrack
import com.example.domain.model.MediaItem
import com.example.domain.model.Plugin
import com.example.domain.model.PluginCategory
import com.example.domain.model.PluginConfigField
import com.example.domain.model.PluginErrorSeverity
import com.example.domain.model.PluginInstallState
import com.example.domain.model.PluginStatus
import com.example.domain.model.ResolvedPlaybackSources
import com.example.domain.model.StreamFormat
import com.example.domain.model.StremoStreamResolverResponse
import com.example.domain.model.classifyPluginCapability
import com.example.domain.repository.PluginRepositoryStore
import com.example.plugin.NetworkSecurityUtils
import com.example.provider.ProviderCredentialStore
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

interface PlaybackSourceResolver {
  suspend fun resolveSources(
    media: MediaItem,
    seasonNumber: Int? = null,
    episodeNumber: Int? = null,
  ): ResolvedPlaybackSources
}

@Singleton
class PluginPlaybackSourceResolver private constructor(
  private val pluginStore: PluginRepositoryStore,
  private val okHttpClient: OkHttpClient,
  private val providerSourceDao: ProviderSourceDao?,
  private val credentialStore: ProviderCredentialStore?,
  @Suppress("UNUSED_PARAMETER") internalMarker: Boolean,
) : PlaybackSourceResolver {

  @Inject
  constructor(
    pluginStore: PluginRepositoryStore,
    @PluginOkHttpClient okHttpClient: OkHttpClient,
    providerSourceDao: ProviderSourceDao,
    credentialStore: ProviderCredentialStore,
  ) : this(
    pluginStore = pluginStore,
    okHttpClient = okHttpClient,
    providerSourceDao = providerSourceDao,
    credentialStore = credentialStore,
    internalMarker = true,
  )

  constructor(
    pluginStore: PluginRepositoryStore,
    okHttpClient: OkHttpClient,
    providerSourceDao: ProviderSourceDao,
  ) : this(
    pluginStore = pluginStore,
    okHttpClient = okHttpClient,
    providerSourceDao = providerSourceDao,
    credentialStore = null,
    internalMarker = false,
  )

  constructor(
    pluginStore: PluginRepositoryStore,
    okHttpClient: OkHttpClient,
  ) : this(
    pluginStore = pluginStore,
    okHttpClient = okHttpClient,
    providerSourceDao = null,
    credentialStore = null,
    internalMarker = false,
  )

  override suspend fun resolveSources(
    media: MediaItem,
    seasonNumber: Int?,
    episodeNumber: Int?,
  ): ResolvedPlaybackSources =
    withContext(Dispatchers.IO) {
      val allPlugins = pluginStore.observePlugins().first()
      val activeAuthorized =
        allPlugins.filter {
          it.installState == PluginInstallState.INSTALLED &&
            (it.status == PluginStatus.ACTIVE || it.status == PluginStatus.UPDATE_AVAILABLE) &&
            it.authorizedIntegration
        }

      val providerPlugins =
        activeAuthorized.filter {
          it.category == PluginCategory.STREAM_SOURCE ||
            it.category == PluginCategory.CATALOG_PROVIDER
        }
      val subtitlePlugins = activeAuthorized.filter { it.category == PluginCategory.SUBTITLES }

      val resolvedSubtitles = extractPluginSubtitles(subtitlePlugins)
      val resolvedSources = mutableListOf<AuthorizedPlaybackSource>()
      val diagnostics = mutableListOf<String>()
      val activeProviderIds = providerPlugins.map { it.id }.toSet()

      // Merge dynamically imported catalog sources belonging to currently active authorized providers
      if (providerSourceDao != null && activeProviderIds.isNotEmpty()) {
        val stored = providerSourceDao.getSourcesForMediaOnce(media.id, seasonNumber, episodeNumber)
        stored
          .filter { it.isAuthorized && it.providerPluginId in activeProviderIds }
          .forEach { entity ->
            val check = StreamUrlValidator.validateStreamUrl(entity.streamUrl)
            if (check !is StreamUrlValidationResult.Valid) return@forEach
            val parsedSubs =
              runCatching {
                EntityMappers.json.decodeFromString<List<AuthorizedSubtitleTrack>>(entity.subtitlesJson)
              }.getOrDefault(emptyList())
            val mergedSubs =
              (parsedSubs.filter { StreamUrlValidator.validateSubtitleUrl(it.subtitleUrl) != null } +
                resolvedSubtitles)
                .distinctBy { it.subtitleUrl }
            val parsedFormat =
              runCatching { StreamFormat.valueOf(entity.format) }
                .getOrDefault(StreamUrlValidator.inferStreamFormat(check.normalizedUrl))
            val authHeaders = credentialStore?.getAuthHeaders(entity.providerPluginId).orEmpty()
            resolvedSources +=
              AuthorizedPlaybackSource(
                id = entity.id,
                pluginId = entity.providerPluginId,
                pluginName = entity.providerName,
                label = entity.label,
                streamUrl = check.normalizedUrl,
                format = parsedFormat,
                qualityLabel = entity.qualityLabel,
                audioLanguages = entity.audioLanguagesCsv.split("|").filter { it.isNotBlank() },
                subtitleTracks = mergedSubs,
                isAuthorized = true,
                requestHeaders = authHeaders,
              )
          }
      }

      val unconfiguredPlugins = mutableListOf<String>()
      val metadataOnlyPlugins = mutableListOf<String>()

      providerPlugins.forEach { plugin ->
        val candidateUrl = extractCandidateEndpoint(plugin)
        if (candidateUrl.isNullOrBlank()) {
          val capability = classifyPluginCapability(plugin)
          if (capability == com.example.domain.model.ProviderPlaybackCapability.METADATA_ONLY ||
            capability == com.example.domain.model.ProviderPlaybackCapability.AVAILABILITY_INDEX
          ) {
            metadataOnlyPlugins += plugin.name
          } else {
            unconfiguredPlugins += plugin.name
          }
          return@forEach
        }

        val urlCheck = StreamUrlValidator.validateStreamUrl(candidateUrl)
        if (urlCheck is StreamUrlValidationResult.Invalid) {
          diagnostics += "${plugin.name}: ${urlCheck.reason}"
          return@forEach
        }
        val validUrl = (urlCheck as StreamUrlValidationResult.Valid).normalizedUrl
        val authHeaders = credentialStore?.getAuthHeaders(plugin.id).orEmpty()

        if (StreamUrlValidator.isDirectMediaFile(validUrl)) {
          val format = StreamUrlValidator.inferStreamFormat(validUrl)
          resolvedSources +=
            AuthorizedPlaybackSource(
              id = "${plugin.id}_direct",
              pluginId = plugin.id,
              pluginName = plugin.name,
              label = "${plugin.name} (${format.displayName})",
              streamUrl = validUrl,
              format = format,
              qualityLabel = readPreferredQualityLabel(plugin),
              subtitleTracks = resolvedSubtitles,
              isAuthorized = true,
              requestHeaders = authHeaders,
            )
        } else if (isResolverEndpoint(validUrl)) {
          val fetched =
            queryJsonResolver(
              plugin = plugin,
              resolverUrl = validUrl,
              authHeaders = authHeaders,
              media = media,
              seasonNumber = seasonNumber,
              episodeNumber = episodeNumber,
              pluginSubtitles = resolvedSubtitles,
            )
          resolvedSources += fetched.first
          fetched.second?.let { diagnostics += it }
        }
      }

      val distinctSources = resolvedSources.distinctBy { it.streamUrl }
      if (distinctSources.isEmpty()) {
        val adapterInstalled =
          providerPlugins.any { it.id == "plugin_media3_source_adapter" }
        when {
          providerPlugins.isEmpty() ->
            diagnostics +=
              "No authorized stream provider plugins are installed and enabled. Install and configure Media3 Playback Adapter with an authorized HTTPS endpoint."
          diagnostics.isNotEmpty() -> {
            // Preserve concrete HTTP/auth/connection errors reported above
          }
          unconfiguredPlugins.isNotEmpty() ->
            diagnostics +=
              "Provider endpoint not configured for: ${unconfiguredPlugins.joinToString()}. Open Plugin Manager to add an authorized HTTPS stream/resolver URL and credentials."
          !adapterInstalled && metadataOnlyPlugins.isNotEmpty() ->
            diagnostics +=
              "Active plugins (${metadataOnlyPlugins.joinToString()}) provide metadata or availability only — TMDB metadata is never used as playback streams. Install and configure Media3 Playback Adapter."
          metadataOnlyPlugins.isNotEmpty() ->
            diagnostics +=
              "No matching playable sources returned. Active plugins (${metadataOnlyPlugins.joinToString()}) do not supply stream URLs for this title."
          else ->
            diagnostics +=
              "Configured authorized providers returned 0 matching HLS/DASH/MP4 streams for '${media.title}'."
        }
      }

      ResolvedPlaybackSources(
        activeProviderPlugins = providerPlugins,
        activeSubtitlePlugins = subtitlePlugins,
        sources = distinctSources,
        subtitleTracks = resolvedSubtitles,
        diagnosticMessages = diagnostics.distinct(),
      )
    }

  private fun extractPluginSubtitles(subtitlePlugins: List<Plugin>): List<AuthorizedSubtitleTrack> {
    return subtitlePlugins.mapNotNull { plugin ->
      val rawUrl =
        plugin.configuration.fields
          .filterIsInstance<PluginConfigField.TextField>()
          .firstOrNull { it.key == "external_subtitle_url" || it.key.contains("subtitle") }
          ?.value
      val validUrl = rawUrl?.let { StreamUrlValidator.validateSubtitleUrl(it) } ?: return@mapNotNull null
      val lang =
        plugin.configuration.fields
          .filterIsInstance<PluginConfigField.TextField>()
          .firstOrNull { it.key == "preferred_lang" }
          ?.value
          ?.takeIf { it.isNotBlank() } ?: "en"
      AuthorizedSubtitleTrack(
        id = "${plugin.id}_sub",
        label = "${plugin.name} ($lang)",
        languageCode = lang,
        subtitleUrl = validUrl,
        mimeType = StreamUrlValidator.inferSubtitleMimeType(validUrl),
        isDefault = true,
      )
    }
  }

  private fun extractCandidateEndpoint(plugin: Plugin): String? {
    val configuredFieldUrl =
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
    if (!configuredFieldUrl.isNullOrBlank()) return configuredFieldUrl

    val manifestEndpoint = plugin.endpointUrl?.trim()?.takeIf { it.isNotBlank() } ?: return null
    if (manifestEndpoint.startsWith("asset://")) return null
    // Avoid querying TMDB metadata-only endpoints as stream playback resolvers
    if (manifestEndpoint.contains("api.themoviedb.org")) return null
    return manifestEndpoint
  }

  private fun isResolverEndpoint(url: String): Boolean {
    return url.startsWith("https://") &&
      !url.contains("api.themoviedb.org") &&
      !url.contains("api.trakt.tv")
  }

  private fun readPreferredQualityLabel(plugin: Plugin): String {
    return plugin.configuration.fields
      .filterIsInstance<PluginConfigField.SelectField>()
      .firstOrNull { it.key == "abr_profile" }
      ?.selectedOption ?: "Auto"
  }

  private suspend fun queryJsonResolver(
    plugin: Plugin,
    resolverUrl: String,
    authHeaders: Map<String, String>,
    media: MediaItem,
    seasonNumber: Int?,
    episodeNumber: Int?,
    pluginSubtitles: List<AuthorizedSubtitleTrack>,
  ): Pair<List<AuthorizedPlaybackSource>, String?> {
    val httpUrl = resolverUrl.toHttpUrlOrNull()?.newBuilder()?.apply {
      addQueryParameter("mediaId", media.id)
      media.tmdbId?.let { addQueryParameter("tmdbId", it.toString()) }
      addQueryParameter("type", media.type.name.lowercase())
      seasonNumber?.let { addQueryParameter("season", it.toString()) }
      episodeNumber?.let { addQueryParameter("episode", it.toString()) }
    }?.build() ?: return emptyList<AuthorizedPlaybackSource>() to "${plugin.name}: Invalid resolver URL."

    return try {
      val requestBuilder = Request.Builder().url(httpUrl).header("Accept", "application/json").get()
      authHeaders.forEach { (name, value) ->
        if (name.isNotBlank() && value.isNotBlank()) {
          requestBuilder.header(name, value)
        }
      }
      val request = requestBuilder.build()
      okHttpClient.newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
          val msg =
            when (response.code) {
              401 -> "${plugin.name}: Authorization required (HTTP 401). Add or update provider credentials."
              403 -> "${plugin.name}: Access denied (HTTP 403). Check your provider token or API key."
              404 -> "${plugin.name}: Resolver endpoint not found (HTTP 404)."
              else -> "${plugin.name} resolver returned HTTP ${response.code}."
            }
          pluginStore.reportPluginError(
            pluginId = plugin.id,
            repositoryId = plugin.repositoryId,
            source = "Playback Resolver",
            message = msg,
            severity = PluginErrorSeverity.WARNING,
          )
          return emptyList<AuthorizedPlaybackSource>() to msg
        }

        val contentType = response.header("Content-Type")?.lowercase().orEmpty()
        if (contentType.contains("mpegurl") || contentType.contains("dash+xml") || contentType.contains("video/")) {
          val format =
            when {
              contentType.contains("mpegurl") -> StreamFormat.HLS
              contentType.contains("dash+xml") -> StreamFormat.DASH
              else -> StreamFormat.PROGRESSIVE_MP4
            }
          return listOf(
            AuthorizedPlaybackSource(
              id = "${plugin.id}_resolved_direct",
              pluginId = plugin.id,
              pluginName = plugin.name,
              label = "${plugin.name} (${format.displayName})",
              streamUrl = resolverUrl,
              format = format,
              subtitleTracks = pluginSubtitles,
              isAuthorized = true,
              requestHeaders = authHeaders,
            )
          ) to null
        }

        val body = NetworkSecurityUtils.readBoundedUtf8(response.body)
        val parsed =
          runCatching { EntityMappers.json.decodeFromString<StremoStreamResolverResponse>(body) }
            .getOrElse { parseErr ->
              val detail =
                NetworkSecurityUtils.sanitizeSensitiveText(
                  parseErr.localizedMessage ?: "schema mismatch"
                )
              val msg = "${plugin.name}: Invalid stream resolver JSON ($detail)."
              return emptyList<AuthorizedPlaybackSource>() to msg
            }

        if (!parsed.authorizedIntegration) {
          val msg = "${plugin.name} rejected: unauthorized stream response."
          pluginStore.reportPluginError(
            pluginId = plugin.id,
            repositoryId = plugin.repositoryId,
            source = "Policy Guard",
            message = msg,
            severity = PluginErrorSeverity.CRITICAL,
          )
          return emptyList<AuthorizedPlaybackSource>() to msg
        }

        val validSources =
          parsed.sources.mapNotNull { dto ->
            if (!dto.isAuthorized) return@mapNotNull null
            val urlCheck = StreamUrlValidator.validateStreamUrl(dto.streamUrl)
            if (urlCheck !is StreamUrlValidationResult.Valid) return@mapNotNull null
            val mergedSubtitles =
              (dto.subtitleTracks.filter { StreamUrlValidator.validateSubtitleUrl(it.subtitleUrl) != null } +
                pluginSubtitles)
                .distinctBy { it.subtitleUrl }
            AuthorizedPlaybackSource(
              id = dto.id,
              pluginId = plugin.id,
              pluginName = plugin.name,
              label = dto.label.ifBlank { plugin.name },
              streamUrl = urlCheck.normalizedUrl,
              format = StreamUrlValidator.inferStreamFormat(urlCheck.normalizedUrl, dto.format),
              qualityLabel = dto.qualityLabel,
              audioLanguages = dto.audioLanguages,
              subtitleTracks = mergedSubtitles,
              isAuthorized = true,
              requestHeaders = authHeaders,
            )
          }
        val emptyMsg =
          if (validSources.isEmpty()) {
            "${plugin.name}: Resolver responded cleanly but returned 0 authorized HLS/DASH/MP4 streams for '${media.title}'."
          } else {
            null
          }
        validSources to emptyMsg
      }
    } catch (e: Exception) {
      val detail =
        NetworkSecurityUtils.sanitizeSensitiveText(e.localizedMessage ?: e.javaClass.simpleName)
      val msg = "${plugin.name} unreachable: $detail"
      emptyList<AuthorizedPlaybackSource>() to msg
    }
  }
}
