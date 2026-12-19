package com.example.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "user_preferences")
data class UserPreferenceEntity(
  @PrimaryKey val id: Int = 1,
  val previewTvMode: Boolean = false,
  val showSampleBadges: Boolean = true,
  val highContrastFocusRing: Boolean = true,
  val preferredMetadataLanguage: String = "English (US)",
  val media3PlaceholderQuality: String = "Auto (Up to 4K HDR)",
)
