package com.example.domain.model

import kotlinx.serialization.Serializable

enum class MediaType(val displayLabel: String) {
  MOVIE("Movie"),
  SERIES("Series"),
}

enum class CatalogSection(val title: String) {
  FEATURED("Featured"),
  TRENDING("Trending Movies"),
  TRENDING_SERIES("Trending Series"),
  POPULAR_MOVIES("Popular Movies"),
  POPULAR_SERIES("Popular Series"),
  TOP_RATED_MOVIES("Top Rated Movies"),
  TOP_RATED_SERIES("Top Rated Series"),
  RECENTLY_ADDED("Recently Added"),
}

enum class ArtworkKey {
  FEATURED_NEBULA,
  POSTER_CYBERPUNK,
  POSTER_ODYSSEY,
  POSTER_ECLIPSE,
}

enum class CatalogCategoryFilter(val label: String) {
  ALL("All"),
  TRENDING("Trending"),
  POPULAR("Popular"),
  TOP_RATED("Top Rated"),
}

enum class CatalogSortOption(val label: String) {
  DEFAULT("Featured"),
  POPULARITY("Most Popular"),
  TOP_RATED("Top Rated"),
  NEWEST("Newest"),
}

enum class LibraryTab(val label: String) {
  WATCHLIST("Watchlist"),
  FAVORITES("Favorites"),
  RECENTLY_VIEWED("Recently Viewed"),
}

@Serializable
data class CastMember(
  val id: Int = 0,
  val name: String,
  val character: String = "",
  val profileUrl: String? = null,
)

data class SeriesSeason(
  val seriesId: String,
  val seasonNumber: Int,
  val name: String,
  val overview: String,
  val posterUrl: String?,
  val airDate: String,
  val episodeCount: Int,
)

data class SeriesEpisode(
  val id: String,
  val seriesId: String,
  val seasonNumber: Int,
  val episodeNumber: Int,
  val name: String,
  val overview: String,
  val stillUrl: String?,
  val airDate: String,
  val runtimeMinutes: Int,
  val rating: Double,
) {
  val formattedCode: String
    get() = "S${seasonNumber.toString().padStart(2, '0')}E${episodeNumber.toString().padStart(2, '0')}"

  val formattedRuntime: String
    get() = if (runtimeMinutes > 0) "${runtimeMinutes}m" else ""
}

data class MediaItem(
  val id: String,
  val tmdbId: Int? = null,
  val title: String,
  val tagline: String,
  val synopsis: String,
  val type: MediaType,
  val releaseYear: Int,
  val releaseDate: String = "",
  val durationMinutes: Int,
  val seasonCount: Int? = null,
  val episodeCount: Int? = null,
  val rating: Double,
  val voteCount: Int = 0,
  val popularity: Double = 0.0,
  val maturityRating: String,
  val qualityBadge: String,
  val genres: List<String>,
  val cast: List<String>,
  val castMembers: List<CastMember> = emptyList(),
  val artworkKey: ArtworkKey,
  val posterUrl: String? = null,
  val backdropUrl: String? = null,
  val accentTintHex: Long,
  val sections: Set<CatalogSection>,
  val isInLibrary: Boolean = false,
  val isFavorite: Boolean = false,
  val isInWatchlist: Boolean = isInLibrary,
  val isSampleData: Boolean = true,
) {
  val formattedRuntime: String
    get() =
      if (type == MediaType.SERIES && seasonCount != null) {
        val seasonsLabel = if (seasonCount == 1) "1 Season" else "$seasonCount Seasons"
        val eps = episodeCount?.takeIf { it > 0 }?.let { " • $it Episodes" } ?: ""
        "$seasonsLabel$eps"
      } else if (durationMinutes > 0) {
        val hrs = durationMinutes / 60
        val mins = durationMinutes % 60
        if (hrs > 0) "${hrs}h ${mins}m" else "${mins}m"
      } else if (releaseYear > 0) {
        releaseYear.toString()
      } else {
        type.displayLabel
      }

  val formattedReleaseDate: String
    get() = releaseDate.ifBlank { if (releaseYear > 0) releaseYear.toString() else "TBA" }
}

data class GenreCategory(
  val name: String,
  val tagline: String,
  val itemCount: Int,
)
