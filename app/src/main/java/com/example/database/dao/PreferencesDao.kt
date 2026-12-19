package com.example.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.database.entity.UserPreferenceEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PreferencesDao {
  @Query("SELECT * FROM user_preferences WHERE id = 1 LIMIT 1")
  fun observePreferences(): Flow<UserPreferenceEntity?>

  @Query("SELECT * FROM user_preferences WHERE id = 1 LIMIT 1")
  suspend fun getPreferencesOnce(): UserPreferenceEntity?

  @Query("SELECT COUNT(*) FROM user_preferences WHERE id = 1")
  suspend fun countPreferences(): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertPreferences(preferences: UserPreferenceEntity)

  @Query("UPDATE user_preferences SET previewTvMode = :enabled WHERE id = 1")
  suspend fun updatePreviewTvMode(enabled: Boolean)

  @Query("UPDATE user_preferences SET showSampleBadges = :enabled WHERE id = 1")
  suspend fun updateShowSampleBadges(enabled: Boolean)

  @Query("UPDATE user_preferences SET highContrastFocusRing = :enabled WHERE id = 1")
  suspend fun updateHighContrastFocusRing(enabled: Boolean)

  @Query("UPDATE user_preferences SET preferredMetadataLanguage = :language WHERE id = 1")
  suspend fun updatePreferredMetadataLanguage(language: String)

  @Query("UPDATE user_preferences SET media3PlaceholderQuality = :quality WHERE id = 1")
  suspend fun updateMedia3PlaceholderQuality(quality: String)
}
