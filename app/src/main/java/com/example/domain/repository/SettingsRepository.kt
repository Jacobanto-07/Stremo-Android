package com.example.domain.repository

import kotlinx.coroutines.flow.Flow

data class UserSettings(
  val previewTvMode: Boolean = false,
  val showSampleBadges: Boolean = true,
  val highContrastFocusRing: Boolean = true,
  val preferredMetadataLanguage: String = "English (US)",
  val media3PlaceholderQuality: String = "Auto (Up to 4K HDR)",
)

interface SettingsRepository {
  fun observeSettings(): Flow<UserSettings>
  suspend fun getSettingsOnce(): UserSettings = UserSettings()
  suspend fun setPreviewTvMode(enabled: Boolean)
  suspend fun setShowSampleBadges(enabled: Boolean)
  suspend fun setHighContrastFocusRing(enabled: Boolean)
  suspend fun setPreferredMetadataLanguage(language: String)
  suspend fun setMedia3PlaceholderQuality(quality: String)
  suspend fun ensureInitialized()
}
