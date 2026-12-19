package com.example.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "playback_progress")
data class PlaybackProgressEntity(
  @PrimaryKey val progressKey: String,
  val mediaId: String,
  val seasonNumber: Int? = null,
  val episodeNumber: Int? = null,
  val episodeTitle: String? = null,
  val positionMs: Long,
  val durationMs: Long,
  val completed: Boolean = false,
  val sourcePluginId: String? = null,
  val sourcePluginName: String? = null,
  val lastStreamUrl: String? = null,
  val lastFormat: String = "AUTO",
  val updatedAtMillis: Long,
)
