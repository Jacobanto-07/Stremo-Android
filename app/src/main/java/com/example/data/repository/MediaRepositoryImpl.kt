package com.example.data.repository

import com.example.data.di.TmdbApiKey
import com.example.data.mapper.EntityMappers.toDomain
import com.example.data.remote.tmdb.TmdbApiService
import com.example.data.remote.tmdb.TmdbMappers
import com.example.data.remote.tmdb.TmdbMappers.toEntity
import com.example.data.remote.tmdb.TmdbMappers.toEpisodeEntities
import com.example.data.remote.tmdb.TmdbMappers.toSeasonEntities
import com.example.data.seed.SampleCatalogData
import com.example.database.dao.MediaDao
import com.example.database.entity.MediaEntity
import com.example.database.entity.RecentlyViewedEntity
import com.example.domain.model.CatalogSection
import com.example.domain.model.CatalogSortOption
import com.example.domain.model.MediaItem
import com.example.domain.model.MediaType
import com.example.domain.model.SeriesEpisode
import com.example.domain.model.SeriesSeason
import com.example.domain.repository.CatalogSyncState
import com.example.domain.repository.MediaRepository
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Singleton
class MediaRepositoryImpl @Inject constructor(
  private val mediaDao: MediaDao,
  private val tmdbApi: TmdbApiService,
  @TmdbApiKey private val tmdbApiKey: String,
) : MediaRepository {
  private val seedMutex = Mutex()
  private val syncMutex = Mutex()

  private val genreNameById = ConcurrentHashMap<Int, String>(TmdbMappers.defaultGenreNames)
  private val movieGenreIdByName = ConcurrentHashMap<String, Int>()
  private val tvGenreIdByName = ConcurrentHashMap<String, Int>()

  private val _syncState =
    MutableStateFlow(
      CatalogSyncState(
        isTmdbConfigured = tmdbApiKey.isNotEmpty(),
        isSyncing = false,
        isUsingLiveTmdb = false,
      )
    )
  override val syncState: StateFlow<CatalogSyncState> = _syncState.asStateFlow()

  init {
    TmdbMappers.defaultGenreNames.forEach { (id, name) ->
      movieGenreIdByName.putIfAbsent(name.lowercase(), id)
      tvGenreIdByName.putIfAbsent(name.lowercase(), id)
    }
  }

  override fun observeAllMedia(): Flow<List<MediaItem>> =
    mediaDao.observeAllMedia().map { list -> list.map { it.toDomain() } }

  override fun observeMediaByType(type: MediaType): Flow<List<MediaItem>> =
    mediaDao.observeMediaByType(type.name).map { list -> list.map { it.toDomain() } }

  override fun observeLibraryMedia(): Flow<List<MediaItem>> = observeWatchlistMedia()

  override fun observeWatchlistMedia(): Flow<List<MediaItem>> =
    mediaDao.observeWatchlistMedia().map { list -> list.map { it.toDomain() } }

  override fun observeFavoriteMedia(): Flow<List<MediaItem>> =
    mediaDao.observeFavoriteMedia().map { list -> list.map { it.toDomain() } }

  override fun observeRecentlyViewedMedia(): Flow<List<MediaItem>> =
    mediaDao.observeRecentlyViewedMedia().map { list -> list.map { it.toDomain() } }

  override fun observeMediaById(id: String): Flow<MediaItem?> =
    mediaDao.observeMediaById(id).map { it?.toDomain() }

  override suspend fun getMediaByIdOnce(id: String): MediaItem? =
    mediaDao.getMediaByIdOnce(id)?.toDomain()

  override fun searchMedia(query: String): Flow<List<MediaItem>> {
    val normalized = query.trim()
    return if (normalized.isEmpty()) {
      observeAllMedia()
    } else {
      mediaDao.searchMedia(normalized).map { list -> list.map { it.toDomain() } }
    }
  }

  override fun observeSeasons(seriesId: String): Flow<List<SeriesSeason>> =
    mediaDao.observeSeasons(seriesId).map { list -> list.map { it.toDomain() } }

  override fun observeEpisodes(seriesId: String, seasonNumber: Int): Flow<List<SeriesEpisode>> =
    mediaDao.observeEpisodes(seriesId, seasonNumber).map { list -> list.map { it.toDomain() } }

  override suspend fun toggleLibrary(mediaId: String) = toggleWatchlist(mediaId)

  override suspend fun toggleWatchlist(mediaId: String) {
    val existing = mediaDao.getMediaByIdOnce(mediaId) ?: return
    val next = !(existing.isInWatchlist || existing.isInLibrary)
    mediaDao.updateWatchlistStatus(mediaId, next)
  }

  override suspend fun toggleFavorite(mediaId: String) {
    val existing = mediaDao.getMediaByIdOnce(mediaId) ?: return
    mediaDao.updateFavoriteStatus(mediaId, !existing.isFavorite)
  }

  override suspend fun recordRecentlyViewed(mediaId: String) {
    val existing = mediaDao.getRecentlyViewedOnce(mediaId)
    mediaDao.upsertRecentlyViewed(
      RecentlyViewedEntity(
        mediaId = mediaId,
        viewedAtMillis = System.currentTimeMillis(),
        viewCount = (existing?.viewCount ?: 0) + 1,
      )
    )
  }

  override suspend fun removeRecentlyViewed(mediaId: String) {
    mediaDao.removeRecentlyViewed(mediaId)
  }

  override suspend fun clearRecentlyViewed() {
    mediaDao.clearRecentlyViewed()
  }

  override suspend fun ensureSeeded() {
    seedMutex.withLock {
      if (mediaDao.countMedia() == 0) {
        mediaDao.insertAll(SampleCatalogData.createSeedMediaEntities())
        val (seasons, episodes) = SampleCatalogData.createSampleSeasonsAndEpisodes()
        mediaDao.insertSeasons(seasons)
        mediaDao.insertEpisodes(episodes)
      }
    }
  }

  override suspend fun syncHomeCatalog(forceRefresh: Boolean) {
    ensureSeeded()

    val hasTmdb = mediaDao.countTmdbMedia() > 0
    if (tmdbApiKey.isEmpty()) {
      _syncState.value =
        _syncState.value.copy(
          isTmdbConfigured = false,
          isSyncing = false,
          isUsingLiveTmdb = hasTmdb,
          errorMessage = if (hasTmdb) null else MISSING_KEY_MESSAGE,
        )
      return
    }

    val lastSynced = _syncState.value.lastSyncedAtMillis
    val isRecent = lastSynced != null && (System.currentTimeMillis() - lastSynced) < 5 * 60_000L
    if (!forceRefresh && hasTmdb && isRecent) {
      _syncState.value = _syncState.value.copy(isUsingLiveTmdb = true)
      return
    }

    syncMutex.withLock {
      _syncState.value =
        _syncState.value.copy(isTmdbConfigured = true, isSyncing = true, errorMessage = null)

      runCatching {
        coroutineScope {
          val movieGenresDeferred = async { runCatching { tmdbApi.getMovieGenres() }.getOrNull() }
          val tvGenresDeferred = async { runCatching { tmdbApi.getTvGenres() }.getOrNull() }
          val trendingMoviesDeferred = async { tmdbApi.getTrendingMovies() }
          val trendingSeriesDeferred = async { tmdbApi.getTrendingSeries() }
          val popularMoviesDeferred = async { tmdbApi.getPopularMovies() }
          val popularSeriesDeferred = async { tmdbApi.getPopularSeries() }
          val topRatedMoviesDeferred = async { tmdbApi.getTopRatedMovies() }
          val topRatedSeriesDeferred = async { tmdbApi.getTopRatedSeries() }

          movieGenresDeferred.await()?.genres?.forEach { genre ->
            genreNameById[genre.id] = genre.name
            movieGenreIdByName[genre.name.lowercase()] = genre.id
          }
          tvGenresDeferred.await()?.genres?.forEach { genre ->
            genreNameById[genre.id] = genre.name
            tvGenreIdByName[genre.name.lowercase()] = genre.id
          }

          val merged = linkedMapOf<String, MediaEntity>()
          fun collect(
            items: List<com.example.data.remote.tmdb.TmdbMediaSummaryDto>,
            type: MediaType,
            section: CatalogSection,
            baseOrder: Int,
            markFirstAsFeatured: Boolean = false,
          ) {
            items.forEachIndexed { index, dto ->
              val mapped =
                dto.toEntity(
                  forcedType = type,
                  section = section,
                  genreMap = genreNameById,
                  sortOrder = baseOrder + index,
                ) ?: return@forEachIndexed

              val withFeatured =
                if (markFirstAsFeatured && index == 0) {
                  mapped.copy(
                    sectionsCsv = "${CatalogSection.FEATURED.name}|${mapped.sectionsCsv}"
                  )
                } else {
                  mapped
                }

              val current = merged[withFeatured.id]
              if (current == null) {
                merged[withFeatured.id] = withFeatured
              } else {
                val combinedSections =
                  (current.sectionsCsv.split("|") + withFeatured.sectionsCsv.split("|"))
                    .filter { it.isNotBlank() }
                    .distinct()
                    .joinToString("|")
                merged[withFeatured.id] =
                  current.copy(
                    sectionsCsv = combinedSections,
                    sortOrder = minOf(current.sortOrder, withFeatured.sortOrder),
                  )
              }
            }
          }

          collect(
            items = trendingMoviesDeferred.await().results,
            type = MediaType.MOVIE,
            section = CatalogSection.TRENDING,
            baseOrder = 0,
            markFirstAsFeatured = true,
          )
          collect(
            items = trendingSeriesDeferred.await().results,
            type = MediaType.SERIES,
            section = CatalogSection.TRENDING_SERIES,
            baseOrder = 100,
          )
          collect(
            items = popularMoviesDeferred.await().results,
            type = MediaType.MOVIE,
            section = CatalogSection.POPULAR_MOVIES,
            baseOrder = 200,
          )
          collect(
            items = popularSeriesDeferred.await().results,
            type = MediaType.SERIES,
            section = CatalogSection.POPULAR_SERIES,
            baseOrder = 300,
          )
          collect(
            items = topRatedMoviesDeferred.await().results,
            type = MediaType.MOVIE,
            section = CatalogSection.TOP_RATED_MOVIES,
            baseOrder = 400,
          )
          collect(
            items = topRatedSeriesDeferred.await().results,
            type = MediaType.SERIES,
            section = CatalogSection.TOP_RATED_SERIES,
            baseOrder = 500,
          )

          val entities = merged.values.toList()
          if (entities.isNotEmpty()) {
            mediaDao.upsertMediaPreservingUserState(entities, mergeSections = true)
            mediaDao.clearUnsavedSampleMedia()
          }
          entities.size
        }
      }.onSuccess { count ->
        _syncState.value =
          _syncState.value.copy(
            isSyncing = false,
            isUsingLiveTmdb = count > 0 || mediaDao.countTmdbMedia() > 0,
            errorMessage = null,
            lastSyncedAtMillis = System.currentTimeMillis(),
          )
      }.onFailure { err ->
        _syncState.value =
          _syncState.value.copy(
            isSyncing = false,
            isUsingLiveTmdb = mediaDao.countTmdbMedia() > 0,
            errorMessage = formatTmdbError(err),
          )
      }
    }
  }

  override suspend fun refreshMediaDetail(mediaId: String) {
    val ref = TmdbMappers.parseTmdbRef(mediaId) ?: return
    if (tmdbApiKey.isEmpty()) return

    runCatching {
      when (ref.first) {
        MediaType.MOVIE -> {
          val detail = tmdbApi.getMovieDetail(ref.second)
          val entity = detail.toEntity()
          mediaDao.upsertMediaPreservingUserState(listOf(entity), mergeSections = true)
        }
        MediaType.SERIES -> {
          val detail = tmdbApi.getTvDetail(ref.second)
          val entity = detail.toEntity()
          val seasonEntities = detail.toSeasonEntities()
          mediaDao.upsertMediaPreservingUserState(listOf(entity), mergeSections = true)
          if (seasonEntities.isNotEmpty()) {
            mediaDao.insertSeasons(seasonEntities)
            val defaultSeason =
              seasonEntities.firstOrNull { it.seasonNumber > 0 } ?: seasonEntities.first()
            val cachedEps = mediaDao.observeEpisodes(entity.id, defaultSeason.seasonNumber).first()
            if (cachedEps.isEmpty()) {
              loadSeasonEpisodes(entity.id, defaultSeason.seasonNumber)
            }
          }
        }
      }
    }.onFailure { reportAuthFailureIfNeeded(it) }
  }

  override suspend fun loadSeasonEpisodes(seriesId: String, seasonNumber: Int) {
    val ref = TmdbMappers.parseTmdbRef(seriesId) ?: return
    if (ref.first != MediaType.SERIES || tmdbApiKey.isEmpty()) return

    runCatching {
      val seasonDetail = tmdbApi.getTvSeasonDetail(ref.second, seasonNumber)
      val episodes = seasonDetail.toEpisodeEntities(seriesId)
      if (episodes.isNotEmpty()) {
        mediaDao.insertEpisodes(episodes)
      }
    }.onFailure { reportAuthFailureIfNeeded(it) }
  }

  override suspend fun searchTmdbRemote(query: String): List<MediaItem> {
    val trimmed = query.trim()
    if (trimmed.length < 2 || tmdbApiKey.isEmpty()) return emptyList()

    return runCatching {
      val response = tmdbApi.searchMulti(query = trimmed)
      val entities =
        response.results.mapIndexedNotNull { index, dto ->
          dto.toEntity(
            forcedType = null,
            section = null,
            genreMap = genreNameById,
            sortOrder = 2000 + index,
          )
        }
      if (entities.isNotEmpty()) {
        mediaDao.upsertMediaPreservingUserState(entities, mergeSections = true)
      }
      entities.map { entity ->
        mediaDao.getMediaByIdOnce(entity.id)?.toDomain() ?: entity.toDomain()
      }
    }.onFailure { reportAuthFailureIfNeeded(it) }.getOrDefault(emptyList())
  }

  override suspend fun discoverRemote(
    type: MediaType?,
    genreName: String?,
    sortBy: CatalogSortOption,
    minRating: Double?,
  ): List<MediaItem> {
    if (tmdbApiKey.isEmpty()) return emptyList()

    val normalizedGenre = genreName?.takeIf { it.isNotBlank() && it != "All" }?.lowercase()
    val movieGenreId = normalizedGenre?.let { movieGenreIdByName[it] }
    val tvGenreId = normalizedGenre?.let { tvGenreIdByName[it] }

    val movieSort =
      when (sortBy) {
        CatalogSortOption.DEFAULT, CatalogSortOption.POPULARITY -> "popularity.desc"
        CatalogSortOption.TOP_RATED -> "vote_average.desc"
        CatalogSortOption.NEWEST -> "primary_release_date.desc"
      }
    val tvSort =
      when (sortBy) {
        CatalogSortOption.DEFAULT, CatalogSortOption.POPULARITY -> "popularity.desc"
        CatalogSortOption.TOP_RATED -> "vote_average.desc"
        CatalogSortOption.NEWEST -> "first_air_date.desc"
      }

    return runCatching {
      coroutineScope {
        val moviesDeferred =
          if (type == null || type == MediaType.MOVIE) {
            async {
              tmdbApi
                .discoverMovies(
                  genreId = movieGenreId,
                  sortBy = movieSort,
                  minRating = minRating,
                )
                .results
                .mapIndexedNotNull { index, dto ->
                  dto.toEntity(MediaType.MOVIE, null, genreNameById, 3000 + index)
                }
            }
          } else {
            null
          }

        val seriesDeferred =
          if (type == null || type == MediaType.SERIES) {
            async {
              tmdbApi
                .discoverSeries(
                  genreId = tvGenreId,
                  sortBy = tvSort,
                  minRating = minRating,
                )
                .results
                .mapIndexedNotNull { index, dto ->
                  dto.toEntity(MediaType.SERIES, null, genreNameById, 3100 + index)
                }
            }
          } else {
            null
          }

        val combined =
          (moviesDeferred?.await().orEmpty() + seriesDeferred?.await().orEmpty())
        if (combined.isNotEmpty()) {
          mediaDao.upsertMediaPreservingUserState(combined, mergeSections = true)
        }
        combined
          .map { entity -> mediaDao.getMediaByIdOnce(entity.id)?.toDomain() ?: entity.toDomain() }
          .let { list ->
            when (sortBy) {
              CatalogSortOption.TOP_RATED -> list.sortedByDescending { it.rating }
              CatalogSortOption.NEWEST -> list.sortedByDescending { it.releaseDate }
              CatalogSortOption.POPULARITY, CatalogSortOption.DEFAULT ->
                list.sortedByDescending { it.popularity }
            }
          }
      }
    }.onFailure { reportAuthFailureIfNeeded(it) }.getOrDefault(emptyList())
  }

  private fun reportAuthFailureIfNeeded(error: Throwable) {
    if (error is retrofit2.HttpException && (error.code() == 401 || error.code() == 403)) {
      _syncState.value = _syncState.value.copy(errorMessage = INVALID_KEY_MESSAGE)
    }
  }

  private fun formatTmdbError(error: Throwable): String {
    if (error is retrofit2.HttpException && (error.code() == 401 || error.code() == 403)) {
      return INVALID_KEY_MESSAGE
    }
    val raw = error.localizedMessage ?: "Unable to sync TMDB catalog."
    return com.example.plugin.NetworkSecurityUtils.sanitizeSensitiveText(raw)
  }

  companion object {
    const val MISSING_KEY_MESSAGE =
      "TMDB_API_KEY is not configured. Add it in AI Studio Secrets to enable live TMDB discovery. Running in Sample Mode."
    const val INVALID_KEY_MESSAGE =
      "TMDB rejected the configured API key (HTTP 401/403). Verify TMDB_API_KEY in AI Studio Secrets. Keeping Sample Mode / cached catalog."
  }
}
