package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.mapper.EntityMappers.toDomain
import com.example.data.remote.tmdb.TmdbCastDto
import com.example.data.remote.tmdb.TmdbCreditsDto
import com.example.data.remote.tmdb.TmdbEpisodeDto
import com.example.data.remote.tmdb.TmdbGenreDto
import com.example.data.remote.tmdb.TmdbMappers
import com.example.data.remote.tmdb.TmdbMappers.toEntity
import com.example.data.remote.tmdb.TmdbMappers.toEpisodeEntities
import com.example.data.remote.tmdb.TmdbMappers.toSeasonEntities
import com.example.data.remote.tmdb.TmdbMediaSummaryDto
import com.example.data.remote.tmdb.TmdbMovieDetailDto
import com.example.data.remote.tmdb.TmdbMovieReleaseDatesDto
import com.example.data.remote.tmdb.TmdbReleaseCertDto
import com.example.data.remote.tmdb.TmdbReleaseDateCountryDto
import com.example.data.remote.tmdb.TmdbSeasonDetailDto
import com.example.data.remote.tmdb.TmdbSeasonSummaryDto
import com.example.data.remote.tmdb.TmdbTvDetailDto
import com.example.data.seed.SampleCatalogData
import com.example.database.StremoDatabase
import com.example.database.entity.RecentlyViewedEntity
import com.example.domain.model.CatalogSection
import com.example.domain.model.MediaType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StremoTmdbAndRoomTest {
  private lateinit var database: StremoDatabase

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    database =
      Room.inMemoryDatabaseBuilder(context, StremoDatabase::class.java)
        .allowMainThreadQueries()
        .build()
  }

  @After
  fun tearDown() {
    database.close()
  }

  @Test
  fun tmdbMappersConvertMoviesSeriesCastSeasonsAndEpisodesAccurately() {
    val summaryDto =
      TmdbMediaSummaryDto(
        id = 693134,
        title = "Dune: Part Two",
        overview = "Paul Atreides unites with the Fremen.",
        posterPath = "/poster123.jpg",
        backdropPath = "/backdrop123.jpg",
        releaseDate = "2024-02-27",
        voteAverage = 8.26,
        voteCount = 5400,
        popularity = 312.5,
        genreIds = listOf(878, 12),
      )

    val summaryEntity =
      summaryDto.toEntity(
        forcedType = MediaType.MOVIE,
        section = CatalogSection.TRENDING,
        genreMap = TmdbMappers.defaultGenreNames,
        sortOrder = 0,
      )!!
    val summaryDomain = summaryEntity.toDomain()

    assertEquals("tmdb_movie_693134", summaryDomain.id)
    assertEquals("https://image.tmdb.org/t/p/w500/poster123.jpg", summaryDomain.posterUrl)
    assertEquals("https://image.tmdb.org/t/p/w1280/backdrop123.jpg", summaryDomain.backdropUrl)
    assertEquals("2024-02-27", summaryDomain.formattedReleaseDate)
    assertEquals(8.3, summaryDomain.rating, 0.01)
    assertEquals(listOf("Sci-Fi", "Adventure"), summaryDomain.genres)
    assertFalse(summaryDomain.isSampleData)

    val movieDetailDto =
      TmdbMovieDetailDto(
        id = 693134,
        title = "Dune: Part Two",
        tagline = "Long live the fighters.",
        overview = "Full overview",
        posterPath = "/poster123.jpg",
        backdropPath = "/backdrop123.jpg",
        releaseDate = "2024-02-27",
        runtime = 166,
        voteAverage = 8.3,
        voteCount = 5500,
        genres = listOf(TmdbGenreDto(878, "Sci-Fi"), TmdbGenreDto(12, "Adventure")),
        credits =
          TmdbCreditsDto(
            cast = listOf(TmdbCastDto(1, "Timothée Chalamet", "Paul Atreides", "/actor.jpg", 0))
          ),
        releaseDates =
          TmdbMovieReleaseDatesDto(
            results = listOf(TmdbReleaseDateCountryDto("US", listOf(TmdbReleaseCertDto("PG-13"))))
          ),
      ).toEntity().toDomain()

    assertEquals("PG-13", movieDetailDto.maturityRating)
    assertEquals("2h 46m", movieDetailDto.formattedRuntime)
    assertEquals("Timothée Chalamet", movieDetailDto.castMembers.first().name)
    assertEquals("https://image.tmdb.org/t/p/w185/actor.jpg", movieDetailDto.castMembers.first().profileUrl)

    val tvDetail =
      TmdbTvDetailDto(
        id = 1396,
        name = "Breaking Bad",
        firstAirDate = "2008-01-20",
        numberOfSeasons = 5,
        numberOfEpisodes = 62,
        seasons = listOf(TmdbSeasonSummaryDto(1, 1, "Season 1", "First season", "/s1.jpg", "2008-01-20", 7)),
      )
    val seasons = tvDetail.toSeasonEntities()
    assertEquals(1, seasons.size)
    assertEquals("tmdb_tv_1396", seasons.first().seriesId)

    val seasonDetail =
      TmdbSeasonDetailDto(
        id = 1,
        seasonNumber = 1,
        name = "Season 1",
        episodes = listOf(
          TmdbEpisodeDto(
            id = 62085,
            episodeNumber = 1,
            seasonNumber = 1,
            name = "Pilot",
            overview = "Walter White starts cooking.",
            stillPath = "/still1.jpg",
            airDate = "2008-01-20",
            runtime = 58,
            voteAverage = 8.4,
          )
        ),
      ).toEpisodeEntities("tmdb_tv_1396")

    assertEquals(1, seasonDetail.size)
    assertEquals("S01E01", seasonDetail.first().toDomain().formattedCode)
    assertEquals("https://image.tmdb.org/t/p/w500/still1.jpg", seasonDetail.first().stillUrl)
  }

  @Test
  fun roomPersistsFavoritesWatchlistRecentlyViewedHistoryAndPreservesFlagsOnRefresh() = runBlocking {
    val dao = database.mediaDao()
    val seed = SampleCatalogData.createSeedMediaEntities().take(3)
    dao.insertAll(seed)

    val firstId = seed[0].id
    val secondId = seed[1].id

    dao.updateFavoriteStatus(secondId, true)
    dao.updateWatchlistStatus(secondId, true)

    dao.upsertRecentlyViewed(RecentlyViewedEntity(mediaId = firstId, viewedAtMillis = 1000L))
    dao.upsertRecentlyViewed(RecentlyViewedEntity(mediaId = secondId, viewedAtMillis = 2000L))

    val history = dao.observeRecentlyViewedMedia().first()
    assertEquals(listOf(secondId, firstId), history.map { it.id })

    // Upsert refreshed metadata for secondId and ensure user flags survive
    val refreshed = seed[1].copy(isFavorite = false, isInWatchlist = false, isInLibrary = false, rating = 9.5)
    dao.upsertMediaPreservingUserState(listOf(refreshed), mergeSections = true)

    val updated = dao.getMediaByIdOnce(secondId)!!
    assertTrue("Expected favorite preserved on metadata refresh", updated.isFavorite)
    assertTrue("Expected watchlist preserved on metadata refresh", updated.isInWatchlist)
    assertEquals(9.5, updated.rating, 0.01)

    dao.clearRecentlyViewed()
    assertTrue(dao.observeRecentlyViewedMedia().first().isEmpty())
  }
}
