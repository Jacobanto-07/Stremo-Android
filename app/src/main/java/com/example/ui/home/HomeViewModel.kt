package com.example.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.domain.model.CatalogSection
import com.example.domain.model.MediaItem
import com.example.domain.model.MediaType
import com.example.domain.model.PlaybackProgress
import com.example.domain.repository.CatalogSyncState
import com.example.domain.repository.MediaRepository
import com.example.domain.repository.PlaybackProgressRepository
import com.example.domain.repository.SettingsRepository
import com.example.ui.catalog.NoOpPlaybackProgressRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ContinueWatchingEntry(
  val media: MediaItem,
  val progress: PlaybackProgress,
)

sealed interface HomeUiState {
  data object Loading : HomeUiState

  data class Success(
    val featuredItem: MediaItem?,
    val continueWatching: List<ContinueWatchingEntry> = emptyList(),
    val trendingMovies: List<MediaItem>,
    val trendingSeries: List<MediaItem>,
    val popularMovies: List<MediaItem>,
    val popularSeries: List<MediaItem>,
    val topRatedMovies: List<MediaItem>,
    val topRatedSeries: List<MediaItem>,
    val recentlyViewed: List<MediaItem>,
    val recentlyAdded: List<MediaItem>,
    val genres: List<String>,
    val selectedGenre: String,
    val genreFilteredItems: List<MediaItem>,
    val showSampleBadges: Boolean,
    val syncState: CatalogSyncState,
  ) : HomeUiState

  data class Error(val message: String) : HomeUiState
}

@HiltViewModel
class HomeViewModel @Inject constructor(
  private val mediaRepository: MediaRepository,
  private val settingsRepository: SettingsRepository,
  private val playbackProgressRepository: PlaybackProgressRepository,
) : ViewModel() {

  constructor(
    mediaRepository: MediaRepository,
    settingsRepository: SettingsRepository,
  ) : this(
    mediaRepository = mediaRepository,
    settingsRepository = settingsRepository,
    playbackProgressRepository = NoOpPlaybackProgressRepository,
  )

  private val selectedGenreFlow = MutableStateFlow("All")

  init {
    viewModelScope.launch {
      mediaRepository.ensureSeeded()
      settingsRepository.ensureInitialized()
      mediaRepository.syncHomeCatalog(forceRefresh = false)
    }
  }

  val uiState: StateFlow<HomeUiState> =
    combine(
      mediaRepository.observeAllMedia(),
      mediaRepository.observeRecentlyViewedMedia(),
      playbackProgressRepository.observeResumeHistory(),
      selectedGenreFlow,
      settingsRepository.observeSettings(),
      mediaRepository.syncState,
    ) { values ->
      @Suppress("UNCHECKED_CAST")
      val allMedia = values[0] as List<MediaItem>
      @Suppress("UNCHECKED_CAST")
      val recentlyViewed = values[1] as List<MediaItem>
      @Suppress("UNCHECKED_CAST")
      val resumeHistory = values[2] as List<PlaybackProgress>
      val selectedGenre = values[3] as String
      val settings = values[4] as com.example.domain.repository.UserSettings
      val syncState = values[5] as CatalogSyncState

      if (allMedia.isEmpty()) {
        HomeUiState.Loading
      } else {
        val byId = allMedia.associateBy { it.id }
        val continueWatching =
          resumeHistory
            .mapNotNull { progress ->
              byId[progress.mediaId]?.let { media -> ContinueWatchingEntry(media, progress) }
            }
            .take(10)

        val featured =
          allMedia.firstOrNull { CatalogSection.FEATURED in it.sections } ?: allMedia.first()
        val trendingMovies =
          allMedia.filter {
            it.type == MediaType.MOVIE && CatalogSection.TRENDING in it.sections
          }
        val trendingSeries =
          allMedia.filter {
            it.type == MediaType.SERIES && CatalogSection.TRENDING_SERIES in it.sections
          }
        val popularMovies =
          allMedia.filter {
            it.type == MediaType.MOVIE && CatalogSection.POPULAR_MOVIES in it.sections
          }
        val popularSeries =
          allMedia.filter {
            it.type == MediaType.SERIES && CatalogSection.POPULAR_SERIES in it.sections
          }
        val topRatedMovies =
          allMedia.filter {
            it.type == MediaType.MOVIE && CatalogSection.TOP_RATED_MOVIES in it.sections
          }
        val topRatedSeries =
          allMedia.filter {
            it.type == MediaType.SERIES && CatalogSection.TOP_RATED_SERIES in it.sections
          }
        val recentlyAdded =
          allMedia.filter { CatalogSection.RECENTLY_ADDED in it.sections }

        val genres =
          listOf("All") + allMedia.flatMap { it.genres }.distinct().sorted()

        val filtered =
          if (selectedGenre == "All") emptyList()
          else allMedia.filter { selectedGenre in it.genres }

        HomeUiState.Success(
          featuredItem = featured,
          continueWatching = continueWatching,
          trendingMovies = trendingMovies,
          trendingSeries = trendingSeries,
          popularMovies = popularMovies,
          popularSeries = popularSeries,
          topRatedMovies = topRatedMovies,
          topRatedSeries = topRatedSeries,
          recentlyViewed = recentlyViewed.take(12),
          recentlyAdded = recentlyAdded,
          genres = genres,
          selectedGenre = selectedGenre,
          genreFilteredItems = filtered,
          showSampleBadges = settings.showSampleBadges,
          syncState = syncState,
        )
      }
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = HomeUiState.Loading,
    )

  fun selectGenre(genre: String) {
    selectedGenreFlow.value = genre
  }

  fun toggleLibrary(mediaId: String) {
    viewModelScope.launch {
      mediaRepository.toggleWatchlist(mediaId)
    }
  }

  fun toggleFavorite(mediaId: String) {
    viewModelScope.launch {
      mediaRepository.toggleFavorite(mediaId)
    }
  }

  fun refreshCatalog() {
    viewModelScope.launch {
      mediaRepository.syncHomeCatalog(forceRefresh = true)
    }
  }
}
