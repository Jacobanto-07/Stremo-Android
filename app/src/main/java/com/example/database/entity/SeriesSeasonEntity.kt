package com.example.database.entity

import androidx.room.Entity

@Entity(
  tableName = "series_seasons",
  primaryKeys = ["seriesId", "seasonNumber"],
)
data class SeriesSeasonEntity(
  val seriesId: String,
  val seasonNumber: Int,
  val name: String,
  val overview: String,
  val posterUrl: String?,
  val airDate: String,
  val episodeCount: Int,
)
