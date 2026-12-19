package com.example.domain.repository

import com.example.domain.model.CatalogSortOption
import com.example.domain.model.MediaItem
import com.example.domain.model.MediaType
import com.example.domain.model.SeriesEpisode
import com.example.domain.model.SeriesSeason
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

data class CatalogSyncState(
  val isTmdbConfigured: Boolean = false,
  val isSyncing: Boolean = false,
  val isUsingLiveTmdb: Boolean = false,
  val errorMessage: String? = null,
  val lastSyncedAtMillis: Long? = null,
)

interface MediaRepository {
  val syncState: StateFlow<CatalogSyncState>

  fun observeAllMedia(): Flow<List<MediaItem>>
  fun observeMediaByType(type: MediaType): Flow<List<MediaItem>>
  fun observeLibraryMedia(): Flow<List<MediaItem>>
  fun observeWatchlistMedia(): Flow<List<MediaItem>>
  fun observeFavoriteMedia(): Flow<List<MediaItem>>
  fun observeRecentlyViewedMedia(): Flow<List<MediaItem>>
  fun observeMediaById(id: String): Flow<MediaItem?>
  suspend fun getMediaByIdOnce(id: String): MediaItem? = null
  fun searchMedia(query: String): Flow<List<MediaItem>>
  fun observeSeasons(seriesId: String): Flow<List<SeriesSeason>>
  fun observeEpisodes(seriesId: String, seasonNumber: Int): Flow<List<SeriesEpisode>>

  suspend fun toggleLibrary(mediaId: String)
  suspend fun toggleWatchlist(mediaId: String)
  suspend fun toggleFavorite(mediaId: String)
  suspend fun recordRecentlyViewed(mediaId: String)
  suspend fun removeRecentlyViewed(mediaId: String)
  suspend fun clearRecentlyViewed()

  suspend fun ensureSeeded()
  suspend fun syncHomeCatalog(forceRefresh: Boolean = false)
  suspend fun refreshMediaDetail(mediaId: String)
  suspend fun loadSeasonEpisodes(seriesId: String, seasonNumber: Int)
  suspend fun searchTmdbRemote(query: String): List<MediaItem>
  suspend fun discoverRemote(
    type: MediaType?,
    genreName: String?,
    sortBy: CatalogSortOption,
    minRating: Double?,
  ): List<MediaItem>
}
