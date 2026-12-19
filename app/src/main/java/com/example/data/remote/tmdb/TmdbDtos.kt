package com.example.data.remote.tmdb

import com.squareup.moshi.Json

data class TmdbPagedResponse<T>(
  val page: Int = 1,
  val results: List<T> = emptyList(),
  @Json(name = "total_pages") val totalPages: Int = 1,
  @Json(name = "total_results") val totalResults: Int = 0,
)

data class TmdbMediaSummaryDto(
  val id: Int,
  @Json(name = "media_type") val mediaType: String? = null,
  val title: String? = null,
  val name: String? = null,
  val overview: String? = null,
  @Json(name = "poster_path") val posterPath: String? = null,
  @Json(name = "backdrop_path") val backdropPath: String? = null,
  @Json(name = "release_date") val releaseDate: String? = null,
  @Json(name = "first_air_date") val firstAirDate: String? = null,
  @Json(name = "vote_average") val voteAverage: Double = 0.0,
  @Json(name = "vote_count") val voteCount: Int = 0,
  val popularity: Double = 0.0,
  @Json(name = "genre_ids") val genreIds: List<Int> = emptyList(),
)

data class TmdbGenreListResponse(
  val genres: List<TmdbGenreDto> = emptyList(),
)

data class TmdbGenreDto(
  val id: Int,
  val name: String,
)

data class TmdbCreditsDto(
  val cast: List<TmdbCastDto> = emptyList(),
)

data class TmdbCastDto(
  val id: Int = 0,
  val name: String = "",
  val character: String? = null,
  @Json(name = "profile_path") val profilePath: String? = null,
  val order: Int = 0,
)

data class TmdbMovieReleaseDatesDto(
  val results: List<TmdbReleaseDateCountryDto> = emptyList(),
)

data class TmdbReleaseDateCountryDto(
  @Json(name = "iso_3166_1") val iso31661: String = "",
  @Json(name = "release_dates") val releaseDates: List<TmdbReleaseCertDto> = emptyList(),
)

data class TmdbReleaseCertDto(
  val certification: String = "",
)

data class TmdbContentRatingsDto(
  val results: List<TmdbContentRatingItemDto> = emptyList(),
)

data class TmdbContentRatingItemDto(
  @Json(name = "iso_3166_1") val iso31661: String = "",
  val rating: String = "",
)

data class TmdbMovieDetailDto(
  val id: Int,
  val title: String = "",
  val tagline: String? = null,
  val overview: String? = null,
  @Json(name = "poster_path") val posterPath: String? = null,
  @Json(name = "backdrop_path") val backdropPath: String? = null,
  @Json(name = "release_date") val releaseDate: String? = null,
  val runtime: Int? = null,
  @Json(name = "vote_average") val voteAverage: Double = 0.0,
  @Json(name = "vote_count") val voteCount: Int = 0,
  val popularity: Double = 0.0,
  val genres: List<TmdbGenreDto> = emptyList(),
  val credits: TmdbCreditsDto? = null,
  @Json(name = "release_dates") val releaseDates: TmdbMovieReleaseDatesDto? = null,
)

data class TmdbSeasonSummaryDto(
  val id: Int = 0,
  @Json(name = "season_number") val seasonNumber: Int = 0,
  val name: String = "",
  val overview: String? = null,
  @Json(name = "poster_path") val posterPath: String? = null,
  @Json(name = "air_date") val airDate: String? = null,
  @Json(name = "episode_count") val episodeCount: Int = 0,
)

data class TmdbTvDetailDto(
  val id: Int,
  val name: String = "",
  val tagline: String? = null,
  val overview: String? = null,
  @Json(name = "poster_path") val posterPath: String? = null,
  @Json(name = "backdrop_path") val backdropPath: String? = null,
  @Json(name = "first_air_date") val firstAirDate: String? = null,
  @Json(name = "episode_run_time") val episodeRunTime: List<Int> = emptyList(),
  @Json(name = "number_of_seasons") val numberOfSeasons: Int? = null,
  @Json(name = "number_of_episodes") val numberOfEpisodes: Int? = null,
  @Json(name = "vote_average") val voteAverage: Double = 0.0,
  @Json(name = "vote_count") val voteCount: Int = 0,
  val popularity: Double = 0.0,
  val genres: List<TmdbGenreDto> = emptyList(),
  val seasons: List<TmdbSeasonSummaryDto> = emptyList(),
  val credits: TmdbCreditsDto? = null,
  @Json(name = "content_ratings") val contentRatings: TmdbContentRatingsDto? = null,
)

data class TmdbSeasonDetailDto(
  val id: Int = 0,
  @Json(name = "season_number") val seasonNumber: Int = 0,
  val name: String = "",
  val overview: String? = null,
  val episodes: List<TmdbEpisodeDto> = emptyList(),
)

data class TmdbEpisodeDto(
  val id: Int = 0,
  @Json(name = "episode_number") val episodeNumber: Int = 0,
  @Json(name = "season_number") val seasonNumber: Int = 0,
  val name: String = "",
  val overview: String? = null,
  @Json(name = "still_path") val stillPath: String? = null,
  @Json(name = "air_date") val airDate: String? = null,
  val runtime: Int? = null,
  @Json(name = "vote_average") val voteAverage: Double = 0.0,
)
