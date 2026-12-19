package com.example.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "media_items")
data class MediaEntity(
  @PrimaryKey val id: String,
  val tmdbId: Int? = null,
  val title: String,
  val tagline: String,
  val synopsis: String,
  val type: String,
  val releaseYear: Int,
  val releaseDate: String = "",
  val durationMinutes: Int,
  val seasonCount: Int?,
  val episodeCount: Int?,
  val rating: Double,
  val voteCount: Int = 0,
  val popularity: Double = 0.0,
  val maturityRating: String,
  val qualityBadge: String,
  val genresCsv: String,
  val castCsv: String,
  val castJson: String = "[]",
  val artworkKey: String,
  val posterUrl: String? = null,
  val backdropUrl: String? = null,
  val accentTintHex: Long,
  val sectionsCsv: String,
  val isInLibrary: Boolean,
  val isFavorite: Boolean = false,
  val isInWatchlist: Boolean = isInLibrary,
  val isSampleData: Boolean,
  val sortOrder: Int,
)
