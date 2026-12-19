package com.example.data.repository

import com.example.data.mapper.EntityMappers.toDomain
import com.example.database.dao.PreferencesDao
import com.example.database.entity.UserPreferenceEntity
import com.example.domain.repository.SettingsRepository
import com.example.domain.repository.UserSettings
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Singleton
class SettingsRepositoryImpl @Inject constructor(
  private val preferencesDao: PreferencesDao,
) : SettingsRepository {
  private val initMutex = Mutex()

  override fun observeSettings(): Flow<UserSettings> =
    preferencesDao.observePreferences().map { it?.toDomain() ?: UserSettings() }

  override suspend fun getSettingsOnce(): UserSettings =
    preferencesDao.getPreferencesOnce()?.toDomain() ?: UserSettings()

  override suspend fun setPreviewTvMode(enabled: Boolean) {
    ensureInitialized()
    preferencesDao.updatePreviewTvMode(enabled)
  }

  override suspend fun setShowSampleBadges(enabled: Boolean) {
    ensureInitialized()
    preferencesDao.updateShowSampleBadges(enabled)
  }

  override suspend fun setHighContrastFocusRing(enabled: Boolean) {
    ensureInitialized()
    preferencesDao.updateHighContrastFocusRing(enabled)
  }

  override suspend fun setPreferredMetadataLanguage(language: String) {
    ensureInitialized()
    preferencesDao.updatePreferredMetadataLanguage(language)
  }

  override suspend fun setMedia3PlaceholderQuality(quality: String) {
    ensureInitialized()
    preferencesDao.updateMedia3PlaceholderQuality(quality)
  }

  override suspend fun ensureInitialized() {
    initMutex.withLock {
      if (preferencesDao.countPreferences() == 0) {
        preferencesDao.upsertPreferences(UserPreferenceEntity())
      }
    }
  }
}
