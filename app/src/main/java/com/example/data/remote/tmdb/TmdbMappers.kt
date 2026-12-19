package com.example.data.remote.tmdb

import com.example.data.mapper.EntityMappers
import com.example.database.entity.MediaEntity
import com.example.database.entity.SeriesEpisodeEntity
import com.example.database.entity.SeriesSeasonEntity
import com.example.domain.model.ArtworkKey
import com.example.domain.model.CastMember
import com.example.domain.model.CatalogSection
import com.example.domain.model.MediaType
import kotlin.math.roundToInt

object TmdbMappers {
  private const val POSTER_BASE_URL = "https://image.tmdb.org/t/p/w500"
  private const val BACKDROP_BASE_URL = "https://image.tmdb.org/t/p/w1280"
  private const val STILL_BASE_URL = "https://image.tmdb.org/t/p/w500"
  private const val PROFILE_BASE_URL = "https://image.tmdb.org/t/p/w185"

  val defaultGenreNames: Map<Int, String> =
    mapOf(
      28 to "Action",
      12 to "Adventure",
      16 to "Animation",
      35 to "Comedy",
      80 to "Crime",
      99 to "Documentary",
      18 to "Drama",
      10751 to "Family",
      14 to "Fantasy",
      36 to "History",
      27 to "Horror",
      10402 to "Music",
      9648 to "Mystery",
      10749 to "Romance",
      878 to "Sci-Fi",
      10770 to "TV Movie",
      53 to "Thriller",
      10752 to "War",
      37 to "Western",
      10759 to "Action & Adventure",
      10762 to "Kids",
      10763 to "News",
      10764 to "Reality",
      10765 to "Sci-Fi & Fantasy",
      10766 to "Soap",
      10767 to "Talk",
      10768 to "War & Politics",
    )

  fun movieEntityId(tmdbId: Int): String = "tmdb_movie_$tmdbId"

  fun seriesEntityId(tmdbId: Int): String = "tmdb_tv_$tmdbId"

  fun parseTmdbRef(entityId: String): Pair<MediaType, Int>? {
    return when {
      entityId.startsWith("tmdb_movie_") ->
        entityId.removePrefix("tmdb_movie_").toIntOrNull()?.let { MediaType.MOVIE to it }
      entityId.startsWith("tmdb_tv_") ->
        entityId.removePrefix("tmdb_tv_").toIntOrNull()?.let { MediaType.SERIES to it }
      else -> null
    }
  }

  fun posterUrl(path: String?): String? =
    path?.takeIf { it.isNotBlank() }?.let { "$POSTER_BASE_URL$it" }

  fun backdropUrl(path: String?): String? =
    path?.takeIf { it.isNotBlank() }?.let { "$BACKDROP_BASE_URL$it" }

  fun stillUrl(path: String?): String? =
    path?.takeIf { it.isNotBlank() }?.let { "$STILL_BASE_URL$it" }

  fun profileUrl(path: String?): String? =
    path?.takeIf { it.isNotBlank() }?.let { "$PROFILE_BASE_URL$it" }

  fun roundRating(raw: Double): Double = (raw * 10.0).roundToInt() / 10.0

  fun parseYear(dateString: String?): Int =
    dateString?.take(4)?.toIntOrNull() ?: 0

  fun fallbackArtwork(tmdbId: Int): ArtworkKey {
    val options = listOf(
      ArtworkKey.FEATURED_NEBULA,
      ArtworkKey.POSTER_CYBERPUNK,
      ArtworkKey.POSTER_ODYSSEY,
      ArtworkKey.POSTER_ECLIPSE,
    )
    return options[kotlin.math.abs(tmdbId) % options.size]
  }

  fun accentColorForGenres(genres: List<String>, tmdbId: Int): Long {
    val primary = genres.firstOrNull().orEmpty().lowercase()
    return when {
      "sci-fi" in primary || "adventure" in primary -> 0xFF38BDF8L
      "action" in primary || "thriller" in primary || "crime" in primary -> 0xFF8B5CF6L
      "fantasy" in primary || "animation" in primary -> 0xFF22D3EEL
      "drama" in primary || "mystery" in primary -> 0xFFA78BFAL
      kotlin.math.abs(tmdbId) % 2 == 0 -> 0xFF38BDF8L
      else -> 0xFF8B5CF6L
    }
  }

  fun TmdbMediaSummaryDto.toEntity(
    forcedType: MediaType?,
    section: CatalogSection?,
    genreMap: Map<Int, String>,
    sortOrder: Int,
  ): MediaEntity? {
    val resolvedType =
      forcedType
        ?: when (mediaType?.lowercase()) {
          "movie" -> MediaType.MOVIE
          "tv" -> MediaType.SERIES
          else -> return null
        }

    val resolvedTitle =
      when (resolvedType) {
        MediaType.MOVIE -> title ?: name
        MediaType.SERIES -> name ?: title
      }?.takeIf { it.isNotBlank() } ?: return null

    val rawDate =
      when (resolvedType) {
        MediaType.MOVIE -> releaseDate.orEmpty()
        MediaType.SERIES -> firstAirDate.orEmpty()
      }
    val genres =
      genreIds.mapNotNull { genreMap[it] ?: defaultGenreNames[it] }.distinct()
    val resolvedId =
      when (resolvedType) {
        MediaType.MOVIE -> movieEntityId(id)
        MediaType.SERIES -> seriesEntityId(id)
      }

    return MediaEntity(
      id = resolvedId,
      tmdbId = id,
      title = resolvedTitle,
      tagline = "",
      synopsis = overview?.takeIf { it.isNotBlank() } ?: "Overview unavailable from TMDB.",
      type = resolvedType.name,
      releaseYear = parseYear(rawDate),
      releaseDate = rawDate,
      durationMinutes = 0,
      seasonCount = null,
      episodeCount = null,
      rating = roundRating(voteAverage),
      voteCount = voteCount,
      popularity = popularity,
      maturityRating = if (resolvedType == MediaType.MOVIE) "TMDB" else "TV",
      qualityBadge = "TMDB",
      genresCsv = genres.joinToString("|"),
      castCsv = "",
      castJson = "[]",
      artworkKey = fallbackArtwork(id).name,
      posterUrl = posterUrl(posterPath),
      backdropUrl = backdropUrl(backdropPath),
      accentTintHex = accentColorForGenres(genres, id),
      sectionsCsv = section?.name.orEmpty(),
      isInLibrary = false,
      isFavorite = false,
      isInWatchlist = false,
      isSampleData = false,
      sortOrder = sortOrder,
    )
  }

  fun TmdbMovieDetailDto.toEntity(sortOrder: Int = 500): MediaEntity {
    val genreNames = genres.map { it.name }.distinct()
    val castMembers =
      credits?.cast
        ?.sortedBy { it.order }
        ?.take(16)
        ?.map {
          CastMember(
            id = it.id,
            name = it.name,
            character = it.character.orEmpty(),
            profileUrl = profileUrl(it.profilePath),
          )
        }
        .orEmpty()
    val certification =
      releaseDates?.results
        ?.firstOrNull { it.iso31661.equals("US", ignoreCase = true) }
        ?.releaseDates
        ?.firstOrNull { it.certification.isNotBlank() }
        ?.certification
        ?: releaseDates?.results
          ?.flatMap { it.releaseDates }
          ?.firstOrNull { it.certification.isNotBlank() }
          ?.certification
        ?: "NR"

    return MediaEntity(
      id = movieEntityId(id),
      tmdbId = id,
      title = title.ifBlank { "Untitled Movie" },
      tagline = tagline.orEmpty(),
      synopsis = overview?.takeIf { it.isNotBlank() } ?: "No description available.",
      type = MediaType.MOVIE.name,
      releaseYear = parseYear(releaseDate),
      releaseDate = releaseDate.orEmpty(),
      durationMinutes = runtime ?: 0,
      seasonCount = null,
      episodeCount = null,
      rating = roundRating(voteAverage),
      voteCount = voteCount,
      popularity = popularity,
      maturityRating = certification,
      qualityBadge = "TMDB MOVIE",
      genresCsv = genreNames.joinToString("|"),
      castCsv = castMembers.joinToString("|") { it.name },
      castJson = EntityMappers.encodeCast(castMembers),
      artworkKey = fallbackArtwork(id).name,
      posterUrl = posterUrl(posterPath),
      backdropUrl = backdropUrl(backdropPath),
      accentTintHex = accentColorForGenres(genreNames, id),
      sectionsCsv = "",
      isInLibrary = false,
      isFavorite = false,
      isInWatchlist = false,
      isSampleData = false,
      sortOrder = sortOrder,
    )
  }

  fun TmdbTvDetailDto.toEntity(sortOrder: Int = 500): MediaEntity {
    val genreNames = genres.map { it.name }.distinct()
    val castMembers =
      credits?.cast
        ?.sortedBy { it.order }
        ?.take(16)
        ?.map {
          CastMember(
            id = it.id,
            name = it.name,
            character = it.character.orEmpty(),
            profileUrl = profileUrl(it.profilePath),
          )
        }
        .orEmpty()
    val ratingBadge =
      contentRatings?.results
        ?.firstOrNull { it.iso31661.equals("US", ignoreCase = true) }
        ?.rating
        ?.takeIf { it.isNotBlank() }
        ?: contentRatings?.results?.firstOrNull { it.rating.isNotBlank() }?.rating
        ?: "TV"

    return MediaEntity(
      id = seriesEntityId(id),
      tmdbId = id,
      title = name.ifBlank { "Untitled Series" },
      tagline = tagline.orEmpty(),
      synopsis = overview?.takeIf { it.isNotBlank() } ?: "No description available.",
      type = MediaType.SERIES.name,
      releaseYear = parseYear(firstAirDate),
      releaseDate = firstAirDate.orEmpty(),
      durationMinutes = episodeRunTime.firstOrNull() ?: 45,
      seasonCount = numberOfSeasons,
      episodeCount = numberOfEpisodes,
      rating = roundRating(voteAverage),
      voteCount = voteCount,
      popularity = popularity,
      maturityRating = ratingBadge,
      qualityBadge = "TMDB SERIES",
      genresCsv = genreNames.joinToString("|"),
      castCsv = castMembers.joinToString("|") { it.name },
      castJson = EntityMappers.encodeCast(castMembers),
      artworkKey = fallbackArtwork(id).name,
      posterUrl = posterUrl(posterPath),
      backdropUrl = backdropUrl(backdropPath),
      accentTintHex = accentColorForGenres(genreNames, id),
      sectionsCsv = "",
      isInLibrary = false,
      isFavorite = false,
      isInWatchlist = false,
      isSampleData = false,
      sortOrder = sortOrder,
    )
  }

  fun TmdbTvDetailDto.toSeasonEntities(): List<SeriesSeasonEntity> {
    val entityId = seriesEntityId(id)
    return seasons
      .filter { it.seasonNumber >= 0 && it.episodeCount > 0 }
      .sortedWith(compareBy<TmdbSeasonSummaryDto> { it.seasonNumber == 0 }.thenBy { it.seasonNumber })
      .map { season ->
        SeriesSeasonEntity(
          seriesId = entityId,
          seasonNumber = season.seasonNumber,
          name = season.name.ifBlank { "Season ${season.seasonNumber}" },
          overview = season.overview.orEmpty(),
          posterUrl = posterUrl(season.posterPath),
          airDate = season.airDate.orEmpty(),
          episodeCount = season.episodeCount,
        )
      }
  }

  fun TmdbSeasonDetailDto.toEpisodeEntities(seriesEntityId: String): List<SeriesEpisodeEntity> {
    return episodes.map { ep ->
      val seasonNum = if (ep.seasonNumber > 0 || seasonNumber == 0) ep.seasonNumber else seasonNumber
      SeriesEpisodeEntity(
        id = "${seriesEntityId}_s${seasonNum}_e${ep.episodeNumber}",
        seriesId = seriesEntityId,
        seasonNumber = seasonNum,
        episodeNumber = ep.episodeNumber,
        name = ep.name.ifBlank { "Episode ${ep.episodeNumber}" },
        overview = ep.overview?.takeIf { it.isNotBlank() } ?: "No episode synopsis available.",
        stillUrl = stillUrl(ep.stillPath),
        airDate = ep.airDate.orEmpty(),
        runtimeMinutes = ep.runtime ?: 0,
        rating = roundRating(ep.voteAverage),
      )
    }
  }
}
