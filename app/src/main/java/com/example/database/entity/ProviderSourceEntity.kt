package com.example.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "provider_sources")
data class ProviderSourceEntity(
  @PrimaryKey val id: String,
  val mediaId: String,
  val seasonNumber: Int? = null,
  val episodeNumber: Int? = null,
  val providerPluginId: String,
  val providerName: String,
  val label: String,
  val streamUrl: String,
  val format: String = "AUTO",
  val qualityLabel: String = "Auto",
  val audioLanguagesCsv: String = "",
  val subtitlesJson: String = "[]",
  val isAuthorized: Boolean = true,
  val updatedAtMillis: Long = 0L,
)
