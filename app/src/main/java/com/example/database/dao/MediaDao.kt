package com.example.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.database.entity.MediaEntity
import com.example.database.entity.RecentlyViewedEntity
import com.example.database.entity.SeriesEpisodeEntity
import com.example.database.entity.SeriesSeasonEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaDao {
  @Query("SELECT * FROM media_items ORDER BY sortOrder ASC")
  fun observeAllMedia(): Flow<List<MediaEntity>>

  @Query("SELECT * FROM media_items WHERE type = :type ORDER BY sortOrder ASC")
  fun observeMediaByType(type: String): Flow<List<MediaEntity>>

  @Query(
    """
    SELECT * FROM media_items
    WHERE isInWatchlist = 1 OR isInLibrary = 1
    ORDER BY sortOrder ASC
    """
  )
  fun observeWatchlistMedia(): Flow<List<MediaEntity>>

  @Query("SELECT * FROM media_items WHERE isFavorite = 1 ORDER BY sortOrder ASC")
  fun observeFavoriteMedia(): Flow<List<MediaEntity>>

  @Query(
    """
    SELECT m.* FROM media_items m
    INNER JOIN recently_viewed rv ON m.id = rv.mediaId
    ORDER BY rv.viewedAtMillis DESC
    """
  )
  fun observeRecentlyViewedMedia(): Flow<List<MediaEntity>>

  @Query("SELECT * FROM media_items WHERE id = :id LIMIT 1")
  fun observeMediaById(id: String): Flow<MediaEntity?>

  @Query(
    """
    SELECT * FROM media_items
    WHERE title LIKE '%' || :query || '%'
       OR genresCsv LIKE '%' || :query || '%'
       OR synopsis LIKE '%' || :query || '%'
       OR castCsv LIKE '%' || :query || '%'
    ORDER BY sortOrder ASC
    """
  )
  fun searchMedia(query: String): Flow<List<MediaEntity>>

  @Query("SELECT * FROM media_items WHERE id = :id LIMIT 1")
  suspend fun getMediaByIdOnce(id: String): MediaEntity?

  @Query("SELECT COUNT(*) FROM media_items")
  suspend fun countMedia(): Int

  @Query("SELECT COUNT(*) FROM media_items WHERE isSampleData = 0")
  suspend fun countTmdbMedia(): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAll(items: List<MediaEntity>)

  @Transaction
  suspend fun upsertMediaPreservingUserState(items: List<MediaEntity>, mergeSections: Boolean = true) {
    val resolved =
      items.map { incoming ->
        val existing = getMediaByIdOnce(incoming.id)
        if (existing == null) {
          incoming
        } else {
          val mergedSections =
            if (mergeSections) {
              (existing.sectionsCsv.split("|") + incoming.sectionsCsv.split("|"))
                .filter { it.isNotBlank() }
                .distinct()
                .joinToString("|")
            } else {
              incoming.sectionsCsv
            }
          incoming.copy(
            isFavorite = existing.isFavorite,
            isInWatchlist = existing.isInWatchlist || existing.isInLibrary,
            isInLibrary = existing.isInWatchlist || existing.isInLibrary,
            sectionsCsv = mergedSections,
            tagline = incoming.tagline.ifBlank { existing.tagline },
            synopsis = incoming.synopsis.ifBlank { existing.synopsis },
            durationMinutes = if (incoming.durationMinutes > 0) incoming.durationMinutes else existing.durationMinutes,
            seasonCount = incoming.seasonCount ?: existing.seasonCount,
            episodeCount = incoming.episodeCount ?: existing.episodeCount,
            maturityRating = incoming.maturityRating.ifBlank { existing.maturityRating },
            castCsv = incoming.castCsv.ifBlank { existing.castCsv },
            castJson = if (incoming.castJson != "[]") incoming.castJson else existing.castJson,
            genresCsv = incoming.genresCsv.ifBlank { existing.genresCsv },
            posterUrl = incoming.posterUrl ?: existing.posterUrl,
            backdropUrl = incoming.backdropUrl ?: existing.backdropUrl,
            sortOrder = minOf(existing.sortOrder, incoming.sortOrder),
          )
        }
      }
    insertAll(resolved)
  }

  @Query("DELETE FROM media_items WHERE isSampleData = 1 AND isFavorite = 0 AND isInWatchlist = 0 AND isInLibrary = 0")
  suspend fun clearUnsavedSampleMedia()

  @Query("UPDATE media_items SET isInLibrary = :inWatchlist, isInWatchlist = :inWatchlist WHERE id = :id")
  suspend fun updateWatchlistStatus(id: String, inWatchlist: Boolean)

  @Query("UPDATE media_items SET isFavorite = :isFavorite WHERE id = :id")
  suspend fun updateFavoriteStatus(id: String, isFavorite: Boolean)

  // Recently Viewed history
  @Query("SELECT * FROM recently_viewed WHERE mediaId = :mediaId LIMIT 1")
  suspend fun getRecentlyViewedOnce(mediaId: String): RecentlyViewedEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertRecentlyViewed(entry: RecentlyViewedEntity)

  @Query("DELETE FROM recently_viewed WHERE mediaId = :mediaId")
  suspend fun removeRecentlyViewed(mediaId: String)

  @Query("DELETE FROM recently_viewed")
  suspend fun clearRecentlyViewed()

  // Series Seasons & Episodes
  @Query("SELECT * FROM series_seasons WHERE seriesId = :seriesId ORDER BY seasonNumber ASC")
  fun observeSeasons(seriesId: String): Flow<List<SeriesSeasonEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertSeasons(seasons: List<SeriesSeasonEntity>)

  @Query(
    """
    SELECT * FROM series_episodes
    WHERE seriesId = :seriesId AND seasonNumber = :seasonNumber
    ORDER BY episodeNumber ASC
    """
  )
  fun observeEpisodes(seriesId: String, seasonNumber: Int): Flow<List<SeriesEpisodeEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertEpisodes(episodes: List<SeriesEpisodeEntity>)
}
