package com.example.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.database.entity.PlaybackProgressEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaybackDao {
  @Query("SELECT * FROM playback_progress WHERE progressKey = :progressKey LIMIT 1")
  fun observeProgress(progressKey: String): Flow<PlaybackProgressEntity?>

  @Query("SELECT * FROM playback_progress WHERE progressKey = :progressKey LIMIT 1")
  suspend fun getProgressOnce(progressKey: String): PlaybackProgressEntity?

  @Query(
    """
    SELECT * FROM playback_progress
    WHERE mediaId = :mediaId
    ORDER BY updatedAtMillis DESC
    """
  )
  fun observeProgressForMedia(mediaId: String): Flow<List<PlaybackProgressEntity>>

  @Query(
    """
    SELECT * FROM playback_progress
    WHERE completed = 0 AND positionMs >= 5000
    ORDER BY updatedAtMillis DESC
    LIMIT 30
    """
  )
  fun observeResumeHistory(): Flow<List<PlaybackProgressEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertProgress(entry: PlaybackProgressEntity)

  @Query("DELETE FROM playback_progress WHERE progressKey = :progressKey")
  suspend fun deleteProgress(progressKey: String)

  @Query("DELETE FROM playback_progress")
  suspend fun clearAllProgress()
}
