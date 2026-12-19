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
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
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

  private fun buildMockTmdbService(
    apiKey: String,
    handler: (okhttp3.Request) -> okhttp3.Response,
  ): com.example.data.remote.tmdb.TmdbApiService {
    val okHttp =
      okhttp3.OkHttpClient.Builder()
        .addInterceptor(com.example.data.di.NetworkModule.createTmdbAuthInterceptor(apiKey))
        .addInterceptor { chain -> handler(chain.request()) }
        .build()
    val moshi = com.example.data.di.NetworkModule.provideMoshi()
    val retrofit = com.example.data.di.NetworkModule.provideRetrofit(okHttp, moshi)
    return com.example.data.di.NetworkModule.provideTmdbApiService(retrofit)
  }

  private fun jsonResponse(
    request: okhttp3.Request,
    body: String,
    code: Int = 200,
  ): okhttp3.Response =
    okhttp3.Response.Builder()
      .request(request)
      .protocol(okhttp3.Protocol.HTTP_1_1)
      .code(code)
      .message(if (code in 200..299) "OK" else "Error")
      .body(body.toResponseBody("application/json".toMediaType()))
      .build()

  @Test
  fun networkModuleAuthInterceptorHandlesV3V4MissingAndPlaceholderKeys() {
    assertEquals("", com.example.data.di.NetworkModule.normalizeTmdbApiKey(null))
    assertEquals("", com.example.data.di.NetworkModule.normalizeTmdbApiKey("   "))
    assertEquals("", com.example.data.di.NetworkModule.normalizeTmdbApiKey("YOUR_TMDB_API_KEY"))
    assertEquals("", com.example.data.di.NetworkModule.normalizeTmdbApiKey("YOUR_CUSTOM_PLACEHOLDER"))
    assertEquals("test-v3-key", com.example.data.di.NetworkModule.normalizeTmdbApiKey(" test-v3-key "))
    assertEquals("eyJhbGciOiJIUzI1NiJ9.token", com.example.data.di.NetworkModule.normalizeTmdbApiKey("eyJhbGciOiJIUzI1NiJ9.token"))

    assertFalse(com.example.data.di.NetworkModule.isTmdbKeyConfigured("YOUR_TMDB_API_KEY"))
    assertTrue(com.example.data.di.NetworkModule.isTmdbKeyConfigured("test-v3-key"))

    var capturedV3: okhttp3.Request? = null
    val v3Client =
      okhttp3.OkHttpClient.Builder()
        .addInterceptor(com.example.data.di.NetworkModule.createTmdbAuthInterceptor("test-v3-key"))
        .addInterceptor { chain ->
          capturedV3 = chain.request()
          jsonResponse(chain.request(), "{}")
        }
        .build()
    v3Client.newCall(okhttp3.Request.Builder().url("https://api.themoviedb.org/3/movie/popular").build()).execute().close()
    assertEquals("test-v3-key", capturedV3!!.url.queryParameter("api_key"))
    assertEquals(null, capturedV3!!.header("Authorization"))

    var capturedV4: okhttp3.Request? = null
    val v4Client =
      okhttp3.OkHttpClient.Builder()
        .addInterceptor(com.example.data.di.NetworkModule.createTmdbAuthInterceptor("eyJFAKE.JWT.TOKEN"))
        .addInterceptor { chain ->
          capturedV4 = chain.request()
          jsonResponse(chain.request(), "{}")
        }
        .build()
    v4Client.newCall(okhttp3.Request.Builder().url("https://api.themoviedb.org/3/trending/tv/week").build()).execute().close()
    assertEquals("Bearer eyJFAKE.JWT.TOKEN", capturedV4!!.header("Authorization"))
    assertEquals(null, capturedV4!!.url.queryParameter("api_key"))

    var capturedEmpty: okhttp3.Request? = null
    val emptyClient =
      okhttp3.OkHttpClient.Builder()
        .addInterceptor(com.example.data.di.NetworkModule.createTmdbAuthInterceptor(""))
        .addInterceptor { chain ->
          capturedEmpty = chain.request()
          jsonResponse(chain.request(), "{}")
        }
        .build()
    emptyClient.newCall(okhttp3.Request.Builder().url("https://api.themoviedb.org/3/movie/popular").build()).execute().close()
    assertEquals(null, capturedEmpty!!.url.queryParameter("api_key"))
    assertEquals(null, capturedEmpty!!.header("Authorization"))
  }

  @Test
  fun tmdbSyncHandlesMissingKeyInvalidKeyAndRedactsErrors() = runBlocking {
    // 1. Missing key -> Sample Mode preserved with clear message
    var callsMade = 0
    val missingApi = buildMockTmdbService("") { req ->
      callsMade++
      jsonResponse(req, "{}")
    }
    val missingRepo = com.example.data.repository.MediaRepositoryImpl(database.mediaDao(), missingApi, "")
    missingRepo.syncHomeCatalog(forceRefresh = true)
    assertEquals(0, callsMade)
    assertFalse(missingRepo.syncState.value.isTmdbConfigured)
    assertFalse(missingRepo.syncState.value.isUsingLiveTmdb)
    assertEquals(com.example.data.repository.MediaRepositoryImpl.MISSING_KEY_MESSAGE, missingRepo.syncState.value.errorMessage)
    assertTrue(missingRepo.observeAllMedia().first().isNotEmpty())
    assertTrue(missingRepo.searchTmdbRemote("Dune").isEmpty())

    // 2. HTTP 401 -> Invalid key message, Sample Mode preserved
    val unauthorizedApi = buildMockTmdbService("bad-key-123") { req ->
      jsonResponse(req, """{"status_code":7,"status_message":"Invalid API key."}""", code = 401)
    }
    val unauthorizedRepo = com.example.data.repository.MediaRepositoryImpl(database.mediaDao(), unauthorizedApi, "bad-key-123")
    unauthorizedRepo.syncHomeCatalog(forceRefresh = true)
    assertTrue(unauthorizedRepo.syncState.value.isTmdbConfigured)
    assertFalse(unauthorizedRepo.syncState.value.isUsingLiveTmdb)
    assertEquals(com.example.data.repository.MediaRepositoryImpl.INVALID_KEY_MESSAGE, unauthorizedRepo.syncState.value.errorMessage)
    assertFalse(unauthorizedRepo.syncState.value.errorMessage!!.contains("bad-key-123"))

    // 3. HTTP 403 on search -> also reports invalid key message
    val forbiddenApi = buildMockTmdbService("bad-key-403") { req ->
      jsonResponse(req, """{"status_code":3,"status_message":"Authentication failed."}""", code = 403)
    }
    val forbiddenRepo = com.example.data.repository.MediaRepositoryImpl(database.mediaDao(), forbiddenApi, "bad-key-403")
    assertTrue(forbiddenRepo.searchTmdbRemote("Dune").isEmpty())
    assertEquals(com.example.data.repository.MediaRepositoryImpl.INVALID_KEY_MESSAGE, forbiddenRepo.syncState.value.errorMessage)

    // 4. Generic IO failure containing key -> sanitized
    val leakingApi = buildMockTmdbService("LEAK_ME_99") { _ ->
      throw java.io.IOException("Failed GET https://api.themoviedb.org/3/trending/movie/week?api_key=LEAK_ME_99")
    }
    val leakingRepo = com.example.data.repository.MediaRepositoryImpl(database.mediaDao(), leakingApi, "LEAK_ME_99")
    leakingRepo.syncHomeCatalog(forceRefresh = true)
    val errMsg = requireNotNull(leakingRepo.syncState.value.errorMessage)
    assertFalse(errMsg.contains("LEAK_ME_99"))
    assertTrue(errMsg.contains("api_key=[REDACTED]"))
  }

  @Test
  fun tmdbEndpointsSyncSearchAndDetailWorkWithRetrofitAndMoshi() = runBlocking {
    val hitPaths = mutableSetOf<String>()
    val api =
      buildMockTmdbService("unit-test-v3-key") { req ->
        assertEquals("unit-test-v3-key", req.url.queryParameter("api_key"))
        val path = req.url.encodedPath
        hitPaths += path
        val body =
          when (path) {
            "/3/genre/movie/list" -> """{"genres":[{"id":878,"name":"Sci-Fi"}]}"""
            "/3/genre/tv/list" -> """{"genres":[{"id":18,"name":"Drama"}]}"""
            "/3/trending/movie/week" ->
              """{"page":1,"results":[{"id":101,"title":"Orbit One","overview":"Trending film","poster_path":"/p101.jpg","backdrop_path":"/b101.jpg","release_date":"2025-01-10","vote_average":8.1,"vote_count":500,"popularity":90.0,"genre_ids":[878]}]}"""
            "/3/movie/popular" ->
              """{"page":1,"results":[{"id":102,"title":"Signal Peak","overview":"Popular film","poster_path":"/p102.jpg","backdrop_path":"/b102.jpg","release_date":"2025-02-11","vote_average":7.6,"vote_count":300,"popularity":85.0,"genre_ids":[878]}]}"""
            "/3/movie/top_rated" ->
              """{"page":1,"results":[{"id":103,"title":"Quiet Dawn","overview":"Top movie","poster_path":"/p103.jpg","release_date":"2024-09-01","vote_average":8.9,"vote_count":1200,"popularity":70.0,"genre_ids":[878]}]}"""
            "/3/trending/tv/week" ->
              """{"page":1,"results":[{"id":201,"name":"Station Nine","overview":"Trending series","poster_path":"/p201.jpg","backdrop_path":"/b201.jpg","first_air_date":"2024-11-15","vote_average":8.4,"vote_count":410,"popularity":88.0,"genre_ids":[18]}]}"""
            "/3/tv/popular" ->
              """{"page":1,"results":[{"id":202,"name":"North Harbor","overview":"Popular series","poster_path":"/p202.jpg","first_air_date":"2023-05-04","vote_average":7.9,"vote_count":220,"popularity":65.0,"genre_ids":[18]}]}"""
            "/3/tv/top_rated" ->
              """{"page":1,"results":[{"id":203,"name":"Winter Glass","overview":"Top series","poster_path":"/p203.jpg","first_air_date":"2022-03-01","vote_average":9.0,"vote_count":900,"popularity":60.0,"genre_ids":[18]}]}"""
            "/3/search/multi" -> {
              assertEquals("Orbit", req.url.queryParameter("query"))
              """{"page":1,"results":[{"id":101,"media_type":"movie","title":"Orbit One","overview":"Trending film","poster_path":"/p101.jpg","release_date":"2025-01-10","vote_average":8.1,"vote_count":500,"popularity":90.0,"genre_ids":[878]}]}"""
            }
            "/3/movie/101" ->
              """{"id":101,"title":"Orbit One","tagline":"Beyond low orbit.","overview":"Full plot.","poster_path":"/p101.jpg","backdrop_path":"/b101.jpg","release_date":"2025-01-10","runtime":134,"vote_average":8.1,"vote_count":500,"genres":[{"id":878,"name":"Sci-Fi"}],"credits":{"cast":[{"id":1,"name":"Alex Rivera","character":"Cmdr. Vance","profile_path":"/a1.jpg","order":0}]},"release_dates":{"results":[{"iso_3166_1":"US","release_dates":[{"certification":"PG-13"}]}]}}"""
            "/3/tv/201" ->
              """{"id":201,"name":"Station Nine","tagline":"Hold the line.","overview":"Full series plot.","poster_path":"/p201.jpg","first_air_date":"2024-11-15","number_of_seasons":1,"number_of_episodes":1,"genres":[{"id":18,"name":"Drama"}],"seasons":[{"id":10,"season_number":1,"name":"Season 1","overview":"First season","poster_path":"/s1.jpg","air_date":"2024-11-15","episode_count":1}],"content_ratings":{"results":[{"iso_3166_1":"US","rating":"TV-14"}]}}"""
            "/3/tv/201/season/1" ->
              """{"id":10,"season_number":1,"name":"Season 1","episodes":[{"id":5001,"episode_number":1,"season_number":1,"name":"Signal Lost","overview":"Pilot episode","still_path":"/st1.jpg","air_date":"2024-11-15","runtime":52,"vote_average":8.5}]}"""
            else -> error("Unexpected TMDB path: $path")
          }
        jsonResponse(req, body)
      }

    val repo = com.example.data.repository.MediaRepositoryImpl(database.mediaDao(), api, "unit-test-v3-key")
    repo.syncHomeCatalog(forceRefresh = true)

    assertTrue(repo.syncState.value.isUsingLiveTmdb)
    assertEquals(null, repo.syncState.value.errorMessage)
    assertTrue(hitPaths.containsAll(listOf(
      "/3/trending/movie/week",
      "/3/movie/popular",
      "/3/movie/top_rated",
      "/3/trending/tv/week",
      "/3/tv/popular",
      "/3/tv/top_rated",
    )))

    val allMedia = repo.observeAllMedia().first()
    assertTrue(allMedia.any { it.id == "tmdb_movie_101" && !it.isSampleData })
    assertTrue(allMedia.any { it.id == "tmdb_movie_102" })
    assertTrue(allMedia.any { it.id == "tmdb_tv_201" })

    val searchResults = repo.searchTmdbRemote("Orbit")
    assertEquals(listOf("tmdb_movie_101"), searchResults.map { it.id })
    assertTrue(hitPaths.contains("/3/search/multi"))

    repo.refreshMediaDetail("tmdb_movie_101")
    val movieDetail = repo.getMediaByIdOnce("tmdb_movie_101")!!
    assertEquals("PG-13", movieDetail.maturityRating)
    assertEquals("2h 14m", movieDetail.formattedRuntime)
    assertEquals("Alex Rivera", movieDetail.castMembers.first().name)
    assertTrue(hitPaths.contains("/3/movie/101"))

    repo.refreshMediaDetail("tmdb_tv_201")
    val tvDetail = repo.getMediaByIdOnce("tmdb_tv_201")!!
    assertEquals("TV-14", tvDetail.maturityRating)
    val seasons = repo.observeSeasons("tmdb_tv_201").first()
    assertEquals(1, seasons.size)
    val episodes = repo.observeEpisodes("tmdb_tv_201", 1).first()
    assertEquals(1, episodes.size)
    assertEquals("Signal Lost", episodes.first().name)
    assertTrue(hitPaths.contains("/3/tv/201"))
    assertTrue(hitPaths.contains("/3/tv/201/season/1"))
  }
}
