package com.example.data.remote.tmdb

import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

interface TmdbApiService {
  @GET("trending/movie/week")
  suspend fun getTrendingMovies(
    @Query("page") page: Int = 1,
    @Query("language") language: String = "en-US",
  ): TmdbPagedResponse<TmdbMediaSummaryDto>

  @GET("trending/tv/week")
  suspend fun getTrendingSeries(
    @Query("page") page: Int = 1,
    @Query("language") language: String = "en-US",
  ): TmdbPagedResponse<TmdbMediaSummaryDto>

  @GET("movie/popular")
  suspend fun getPopularMovies(
    @Query("page") page: Int = 1,
    @Query("language") language: String = "en-US",
  ): TmdbPagedResponse<TmdbMediaSummaryDto>

  @GET("tv/popular")
  suspend fun getPopularSeries(
    @Query("page") page: Int = 1,
    @Query("language") language: String = "en-US",
  ): TmdbPagedResponse<TmdbMediaSummaryDto>

  @GET("movie/top_rated")
  suspend fun getTopRatedMovies(
    @Query("page") page: Int = 1,
    @Query("language") language: String = "en-US",
  ): TmdbPagedResponse<TmdbMediaSummaryDto>

  @GET("tv/top_rated")
  suspend fun getTopRatedSeries(
    @Query("page") page: Int = 1,
    @Query("language") language: String = "en-US",
  ): TmdbPagedResponse<TmdbMediaSummaryDto>

  @GET("genre/movie/list")
  suspend fun getMovieGenres(
    @Query("language") language: String = "en-US",
  ): TmdbGenreListResponse

  @GET("genre/tv/list")
  suspend fun getTvGenres(
    @Query("language") language: String = "en-US",
  ): TmdbGenreListResponse

  @GET("search/multi")
  suspend fun searchMulti(
    @Query("query") query: String,
    @Query("page") page: Int = 1,
    @Query("include_adult") includeAdult: Boolean = false,
    @Query("language") language: String = "en-US",
  ): TmdbPagedResponse<TmdbMediaSummaryDto>

  @GET("discover/movie")
  suspend fun discoverMovies(
    @Query("with_genres") genreId: Int? = null,
    @Query("sort_by") sortBy: String = "popularity.desc",
    @Query("vote_average.gte") minRating: Double? = null,
    @Query("vote_count.gte") minVoteCount: Int = 50,
    @Query("page") page: Int = 1,
    @Query("language") language: String = "en-US",
  ): TmdbPagedResponse<TmdbMediaSummaryDto>

  @GET("discover/tv")
  suspend fun discoverSeries(
    @Query("with_genres") genreId: Int? = null,
    @Query("sort_by") sortBy: String = "popularity.desc",
    @Query("vote_average.gte") minRating: Double? = null,
    @Query("vote_count.gte") minVoteCount: Int = 50,
    @Query("page") page: Int = 1,
    @Query("language") language: String = "en-US",
  ): TmdbPagedResponse<TmdbMediaSummaryDto>

  @GET("movie/{movie_id}")
  suspend fun getMovieDetail(
    @Path("movie_id") movieId: Int,
    @Query("append_to_response") appendToResponse: String = "credits,release_dates",
    @Query("language") language: String = "en-US",
  ): TmdbMovieDetailDto

  @GET("tv/{tv_id}")
  suspend fun getTvDetail(
    @Path("tv_id") tvId: Int,
    @Query("append_to_response") appendToResponse: String = "credits,content_ratings",
    @Query("language") language: String = "en-US",
  ): TmdbTvDetailDto

  @GET("tv/{tv_id}/season/{season_number}")
  suspend fun getTvSeasonDetail(
    @Path("tv_id") tvId: Int,
    @Path("season_number") seasonNumber: Int,
    @Query("language") language: String = "en-US",
  ): TmdbSeasonDetailDto
}
