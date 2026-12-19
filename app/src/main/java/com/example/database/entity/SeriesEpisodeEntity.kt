package com.example.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "series_episodes")
data class SeriesEpisodeEntity(
  @PrimaryKey val id: String,
  val seriesId: String,
  val seasonNumber: Int,
  val episodeNumber: Int,
  val name: String,
  val overview: String,
  val stillUrl: String?,
  val airDate: String,
  val runtimeMinutes: Int,
  val rating: Double,
)
