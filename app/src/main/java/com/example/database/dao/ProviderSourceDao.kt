package com.example.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.database.entity.ProviderSourceEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ProviderSourceDao {
  @Query(
    """
    SELECT * FROM provider_sources
    WHERE mediaId = :mediaId
      AND (
        (:seasonNumber IS NULL AND seasonNumber IS NULL)
        OR seasonNumber = :seasonNumber
      )
      AND (
        (:episodeNumber IS NULL AND episodeNumber IS NULL)
        OR episodeNumber = :episodeNumber
      )
    ORDER BY providerName ASC, qualityLabel DESC
    """
  )
  suspend fun getSourcesForMediaOnce(
    mediaId: String,
    seasonNumber: Int?,
    episodeNumber: Int?,
  ): List<ProviderSourceEntity>

  @Query(
    """
    SELECT * FROM provider_sources
    WHERE mediaId = :mediaId
      AND (
        (:seasonNumber IS NULL AND seasonNumber IS NULL)
        OR seasonNumber = :seasonNumber
      )
      AND (
        (:episodeNumber IS NULL AND episodeNumber IS NULL)
        OR episodeNumber = :episodeNumber
      )
    ORDER BY providerName ASC, qualityLabel DESC
    """
  )
  fun observeSourcesForMedia(
    mediaId: String,
    seasonNumber: Int?,
    episodeNumber: Int?,
  ): Flow<List<ProviderSourceEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertSources(sources: List<ProviderSourceEntity>)

  @Query("DELETE FROM provider_sources WHERE providerPluginId = :providerPluginId")
  suspend fun deleteSourcesByProvider(providerPluginId: String)

  @Query("SELECT COUNT(*) FROM provider_sources WHERE providerPluginId = :providerPluginId")
  suspend fun countSourcesByProvider(providerPluginId: String): Int
}
