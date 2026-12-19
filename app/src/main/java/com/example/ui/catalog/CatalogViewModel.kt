package com.example.ui.catalog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.domain.model.CatalogCategoryFilter
import com.example.domain.model.CatalogSection
import com.example.domain.model.CatalogSortOption
import com.example.domain.model.GenreCategory
import com.example.domain.model.LibraryTab
import com.example.domain.model.MediaItem
import com.example.domain.model.MediaType
import com.example.domain.model.PlaybackProgress
import com.example.domain.model.Plugin
import com.example.domain.model.PluginAvailabilityResult
import com.example.domain.model.PluginCategory
import com.example.domain.model.PluginErrorReport
import com.example.domain.model.PluginErrorSeverity
import com.example.domain.model.PluginInstallState
import com.example.domain.model.PluginRepository
import com.example.domain.model.PluginStatus
import com.example.domain.model.ProviderSourceCandidate
import com.example.domain.model.RepositoryConnectivityResult
import com.example.domain.model.SeriesEpisode
import com.example.domain.model.SeriesSeason
import com.example.domain.model.StreamFormat
import com.example.domain.repository.AddRepositoryResult
import com.example.domain.repository.CatalogSyncState
import com.example.domain.repository.MediaRepository
import com.example.domain.repository.PlaybackProgressRepository
import com.example.domain.repository.PluginRepositoryStore
import com.example.domain.repository.SettingsRepository
import com.example.provider.ProviderIntegrationManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CatalogUiState(
  val items: List<MediaItem> = emptyList(),
  val genres: List<String> = listOf("All"),
  val selectedGenre: String = "All",
  val selectedCategory: CatalogCategoryFilter = CatalogCategoryFilter.ALL,
  val selectedSort: CatalogSortOption = CatalogSortOption.DEFAULT,
  val selectedLibraryTab: LibraryTab = LibraryTab.WATCHLIST,
  val watchlistCount: Int = 0,
  val favoritesCount: Int = 0,
  val historyCount: Int = 0,
  val showSampleBadges: Boolean = true,
  val syncState: CatalogSyncState = CatalogSyncState(),
  val isLoading: Boolean = true,
)

data class DiscoverUiState(
  val query: String = "",
  val selectedType: MediaType? = null,
  val selectedGenre: String = "All",
  val selectedSort: CatalogSortOption = CatalogSortOption.POPULARITY,
  val minRating: Double? = null,
  val results: List<MediaItem> = emptyList(),
  val genreCards: List<GenreCategory> = emptyList(),
  val showSampleBadges: Boolean = true,
  val isSearchingRemote: Boolean = false,
  val syncState: CatalogSyncState = CatalogSyncState(),
)

private data class DiscoverFilterParams(
  val query: String,
  val type: MediaType?,
  val genre: String,
  val sort: CatalogSortOption,
  val minRating: Double?,
)

data class MediaSourcesUiState(
  val isLoading: Boolean = false,
  val candidates: List<ProviderSourceCandidate> = emptyList(),
  val activeProviderCount: Int = 0,
  val diagnostics: List<String> = emptyList(),
)

@HiltViewModel
class CatalogViewModel private constructor(
  private val mediaRepository: MediaRepository,
  private val settingsRepository: SettingsRepository,
  private val playbackProgressRepository: PlaybackProgressRepository,
  private val pluginRepositoryStore: PluginRepositoryStore,
  private val providerIntegrationManager: ProviderIntegrationManager?,
  @Suppress("UNUSED_PARAMETER") internalMarker: Boolean,
) : ViewModel() {

  @Inject
  constructor(
    mediaRepository: MediaRepository,
    settingsRepository: SettingsRepository,
    playbackProgressRepository: PlaybackProgressRepository,
    pluginRepositoryStore: PluginRepositoryStore,
    providerIntegrationManager: ProviderIntegrationManager,
  ) : this(
    mediaRepository = mediaRepository,
    settingsRepository = settingsRepository,
    playbackProgressRepository = playbackProgressRepository,
    pluginRepositoryStore = pluginRepositoryStore,
    providerIntegrationManager = providerIntegrationManager,
    internalMarker = true,
  )

  constructor(
    mediaRepository: MediaRepository,
    settingsRepository: SettingsRepository,
    playbackProgressRepository: PlaybackProgressRepository,
    pluginRepositoryStore: PluginRepositoryStore,
  ) : this(
    mediaRepository = mediaRepository,
    settingsRepository = settingsRepository,
    playbackProgressRepository = playbackProgressRepository,
    pluginRepositoryStore = pluginRepositoryStore,
    providerIntegrationManager = null,
    internalMarker = false,
  )

  constructor(
    mediaRepository: MediaRepository,
    settingsRepository: SettingsRepository,
  ) : this(
    mediaRepository = mediaRepository,
    settingsRepository = settingsRepository,
    playbackProgressRepository = NoOpPlaybackProgressRepository,
    pluginRepositoryStore = NoOpPluginRepositoryStore,
    providerIntegrationManager = null,
    internalMarker = false,
  )

  private val _mediaSourcesState = MutableStateFlow(MediaSourcesUiState())
  val mediaSourcesState: StateFlow<MediaSourcesUiState> = _mediaSourcesState.asStateFlow()
  private var lastSourcesKey: String? = null

  private val selectedMovieGenre = MutableStateFlow("All")
  private val selectedMovieCategory = MutableStateFlow(CatalogCategoryFilter.ALL)
  private val selectedMovieSort = MutableStateFlow(CatalogSortOption.DEFAULT)

  private val selectedSeriesGenre = MutableStateFlow("All")
  private val selectedSeriesCategory = MutableStateFlow(CatalogCategoryFilter.ALL)
  private val selectedSeriesSort = MutableStateFlow(CatalogSortOption.DEFAULT)

  private val selectedLibraryTab = MutableStateFlow(LibraryTab.WATCHLIST)

  private val searchQueryFlow = MutableStateFlow("")
  private val discoverTypeFlow = MutableStateFlow<MediaType?>(null)
  private val discoverGenreFlow = MutableStateFlow("All")
  private val discoverSortFlow = MutableStateFlow(CatalogSortOption.POPULARITY)
  private val discoverMinRatingFlow = MutableStateFlow<Double?>(null)

  val moviesState: StateFlow<CatalogUiState> =
    combine(
      mediaRepository.observeMediaByType(MediaType.MOVIE),
      selectedMovieGenre,
      selectedMovieCategory,
      selectedMovieSort,
      settingsRepository.observeSettings(),
      mediaRepository.syncState,
    ) { values ->
      @Suppress("UNCHECKED_CAST")
      val movies = values[0] as List<MediaItem>
      val genre = values[1] as String
      val category = values[2] as CatalogCategoryFilter
      val sort = values[3] as CatalogSortOption
      val settings = values[4] as com.example.domain.repository.UserSettings
      val syncState = values[5] as CatalogSyncState

      val genres = listOf("All") + movies.flatMap { it.genres }.distinct().sorted()
      val filtered =
        movies
          .filter { item ->
            when (category) {
              CatalogCategoryFilter.ALL -> true
              CatalogCategoryFilter.TRENDING -> CatalogSection.TRENDING in item.sections
              CatalogCategoryFilter.POPULAR -> CatalogSection.POPULAR_MOVIES in item.sections
              CatalogCategoryFilter.TOP_RATED -> CatalogSection.TOP_RATED_MOVIES in item.sections
            }
          }
          .filter { genre == "All" || genre in it.genres }
          .let { list -> applySort(list, sort) }

      CatalogUiState(
        items = filtered,
        genres = genres,
        selectedGenre = genre,
        selectedCategory = category,
        selectedSort = sort,
        showSampleBadges = settings.showSampleBadges,
        syncState = syncState,
        isLoading = false,
      )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CatalogUiState())

  val seriesState: StateFlow<CatalogUiState> =
    combine(
      mediaRepository.observeMediaByType(MediaType.SERIES),
      selectedSeriesGenre,
      selectedSeriesCategory,
      selectedSeriesSort,
      settingsRepository.observeSettings(),
      mediaRepository.syncState,
    ) { values ->
      @Suppress("UNCHECKED_CAST")
      val series = values[0] as List<MediaItem>
      val genre = values[1] as String
      val category = values[2] as CatalogCategoryFilter
      val sort = values[3] as CatalogSortOption
      val settings = values[4] as com.example.domain.repository.UserSettings
      val syncState = values[5] as CatalogSyncState

      val genres = listOf("All") + series.flatMap { it.genres }.distinct().sorted()
      val filtered =
        series
          .filter { item ->
            when (category) {
              CatalogCategoryFilter.ALL -> true
              CatalogCategoryFilter.TRENDING -> CatalogSection.TRENDING_SERIES in item.sections
              CatalogCategoryFilter.POPULAR -> CatalogSection.POPULAR_SERIES in item.sections
              CatalogCategoryFilter.TOP_RATED -> CatalogSection.TOP_RATED_SERIES in item.sections
            }
          }
          .filter { genre == "All" || genre in it.genres }
          .let { list -> applySort(list, sort) }

      CatalogUiState(
        items = filtered,
        genres = genres,
        selectedGenre = genre,
        selectedCategory = category,
        selectedSort = sort,
        showSampleBadges = settings.showSampleBadges,
        syncState = syncState,
        isLoading = false,
      )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CatalogUiState())

  val libraryState: StateFlow<CatalogUiState> =
    combine(
      mediaRepository.observeWatchlistMedia(),
      mediaRepository.observeFavoriteMedia(),
      mediaRepository.observeRecentlyViewedMedia(),
      selectedLibraryTab,
      settingsRepository.observeSettings(),
    ) { watchlist, favorites, history, tab, settings ->
      val activeItems =
        when (tab) {
          LibraryTab.WATCHLIST -> watchlist
          LibraryTab.FAVORITES -> favorites
          LibraryTab.RECENTLY_VIEWED -> history
        }
      CatalogUiState(
        items = activeItems,
        selectedLibraryTab = tab,
        watchlistCount = watchlist.size,
        favoritesCount = favorites.size,
        historyCount = history.size,
        showSampleBadges = settings.showSampleBadges,
        isLoading = false,
      )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CatalogUiState())

  private val discoverParamsFlow: Flow<DiscoverFilterParams> =
    combine(
      searchQueryFlow,
      discoverTypeFlow,
      discoverGenreFlow,
      discoverSortFlow,
      discoverMinRatingFlow,
    ) { query, type, genre, sort, minRating ->
      DiscoverFilterParams(
        query = query,
        type = type,
        genre = genre,
        sort = sort,
        minRating = minRating,
      )
    }

  @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
  private val remoteDiscoverFlow: Flow<Pair<Boolean, List<MediaItem>>> =
    discoverParamsFlow
      .debounce(300)
      .flatMapLatest { params ->
        flow {
          val q = params.query.trim()
          if (q.length >= 2) {
            emit(true to emptyList())
            val remote = mediaRepository.searchTmdbRemote(q)
            emit(false to remote)
          } else if (params.type != null || params.genre != "All" || params.minRating != null) {
            emit(true to emptyList())
            val remote =
              mediaRepository.discoverRemote(
                type = params.type,
                genreName = params.genre,
                sortBy = params.sort,
                minRating = params.minRating,
              )
            emit(false to remote)
          } else {
            emit(false to emptyList())
          }
        }
      }

  @OptIn(ExperimentalCoroutinesApi::class)
  val discoverState: StateFlow<DiscoverUiState> =
    combine(
      discoverParamsFlow,
      searchQueryFlow.flatMapLatest { q -> mediaRepository.searchMedia(q) },
      remoteDiscoverFlow,
      mediaRepository.observeAllMedia(),
      settingsRepository.observeSettings(),
      mediaRepository.syncState,
    ) { values ->
      @Suppress("UNCHECKED_CAST")
      val params = values[0] as DiscoverFilterParams
      @Suppress("UNCHECKED_CAST")
      val localMatches = values[1] as List<MediaItem>
      @Suppress("UNCHECKED_CAST")
      val (isSearchingRemote, remoteMatches) = values[2] as Pair<Boolean, List<MediaItem>>
      @Suppress("UNCHECKED_CAST")
      val allMedia = values[3] as List<MediaItem>
      val settings = values[4] as com.example.domain.repository.UserSettings
      val syncState = values[5] as CatalogSyncState

      val genreCounts =
        allMedia
          .flatMap { item -> item.genres.map { genre -> genre to item } }
          .groupBy({ it.first }, { it.second })
          .map { (genre, list) ->
            GenreCategory(
              name = genre,
              tagline = "${list.size} ${if (list.size == 1) "title" else "titles"}",
              itemCount = list.size,
            )
          }
          .sortedByDescending { it.itemCount }

      val merged =
        if (remoteMatches.isNotEmpty()) {
          val byId = linkedMapOf<String, MediaItem>()
          remoteMatches.forEach { byId[it.id] = it }
          localMatches.forEach { byId.putIfAbsent(it.id, it) }
          byId.values.toList()
        } else {
          localMatches
        }

      val filtered =
        merged
          .filter { item -> params.type == null || item.type == params.type }
          .filter { item -> params.genre == "All" || params.genre in item.genres }
          .filter { item -> params.minRating == null || item.rating >= params.minRating }
          .let { list ->
            if (params.query.trim().length >= 2) list
            else applySort(list, params.sort)
          }

      DiscoverUiState(
        query = params.query,
        selectedType = params.type,
        selectedGenre = params.genre,
        selectedSort = params.sort,
        minRating = params.minRating,
        results = filtered,
        genreCards = genreCounts,
        showSampleBadges = settings.showSampleBadges,
        isSearchingRemote = isSearchingRemote,
        syncState = syncState,
      )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DiscoverUiState())

  private fun applySort(items: List<MediaItem>, sort: CatalogSortOption): List<MediaItem> =
    when (sort) {
      CatalogSortOption.DEFAULT -> items
      CatalogSortOption.POPULARITY -> items.sortedByDescending { it.popularity }
      CatalogSortOption.TOP_RATED -> items.sortedByDescending { it.rating }
      CatalogSortOption.NEWEST -> items.sortedByDescending { it.formattedReleaseDate }
    }

  fun setMovieGenre(genre: String) {
    selectedMovieGenre.value = genre
  }

  fun setMovieCategory(category: CatalogCategoryFilter) {
    selectedMovieCategory.value = category
  }

  fun setMovieSort(sort: CatalogSortOption) {
    selectedMovieSort.value = sort
  }

  fun setSeriesGenre(genre: String) {
    selectedSeriesGenre.value = genre
  }

  fun setSeriesCategory(category: CatalogCategoryFilter) {
    selectedSeriesCategory.value = category
  }

  fun setSeriesSort(sort: CatalogSortOption) {
    selectedSeriesSort.value = sort
  }

  fun selectLibraryTab(tab: LibraryTab) {
    selectedLibraryTab.value = tab
  }

  fun updateSearchQuery(query: String) {
    searchQueryFlow.value = query
  }

  fun setDiscoverType(type: MediaType?) {
    discoverTypeFlow.value = type
  }

  fun setDiscoverGenre(genre: String) {
    discoverGenreFlow.value = genre
  }

  fun setDiscoverSort(sort: CatalogSortOption) {
    discoverSortFlow.value = sort
  }

  fun setDiscoverMinRating(minRating: Double?) {
    discoverMinRatingFlow.value = minRating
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

  fun removeRecentlyViewed(mediaId: String) {
    viewModelScope.launch {
      mediaRepository.removeRecentlyViewed(mediaId)
    }
  }

  fun clearRecentlyViewed() {
    viewModelScope.launch {
      mediaRepository.clearRecentlyViewed()
    }
  }

  fun observeMediaDetail(mediaId: String): Flow<MediaItem?> =
    mediaRepository.observeMediaById(mediaId)

  fun observeSeasons(seriesId: String): Flow<List<SeriesSeason>> =
    mediaRepository.observeSeasons(seriesId)

  fun observeEpisodes(seriesId: String, seasonNumber: Int): Flow<List<SeriesEpisode>> =
    mediaRepository.observeEpisodes(seriesId, seasonNumber)

  fun observePlaybackProgress(mediaId: String): Flow<List<PlaybackProgress>> =
    playbackProgressRepository.observeProgressForMedia(mediaId)

  fun observeActivePlaybackPlugins(): Flow<List<Plugin>> =
    pluginRepositoryStore.observePlugins().map { list ->
      list.filter {
        it.installState == PluginInstallState.INSTALLED &&
          it.status == PluginStatus.ACTIVE &&
          it.authorizedIntegration &&
          it.category in
          setOf(
            PluginCategory.STREAM_SOURCE,
            PluginCategory.CATALOG_PROVIDER,
            PluginCategory.SUBTITLES,
          )
      }
    }

  fun onMediaDetailOpened(mediaId: String) {
    viewModelScope.launch {
      mediaRepository.recordRecentlyViewed(mediaId)
      mediaRepository.refreshMediaDetail(mediaId)
    }
  }

  fun selectSeason(seriesId: String, seasonNumber: Int) {
    viewModelScope.launch {
      mediaRepository.loadSeasonEpisodes(seriesId, seasonNumber)
    }
  }

  fun loadSourcesForMedia(
    mediaId: String,
    seasonNumber: Int? = null,
    episodeNumber: Int? = null,
    forceRefresh: Boolean = false,
  ) {
    val manager = providerIntegrationManager ?: return
    val key = "$mediaId|${seasonNumber ?: "m"}|${episodeNumber ?: "0"}"
    if (!forceRefresh && lastSourcesKey == key && _mediaSourcesState.value.candidates.isNotEmpty()) {
      return
    }
    lastSourcesKey = key
    viewModelScope.launch {
      _mediaSourcesState.value = _mediaSourcesState.value.copy(isLoading = true)
      val media = mediaRepository.observeMediaById(mediaId).first()
      if (media == null) {
        _mediaSourcesState.value = MediaSourcesUiState(isLoading = false)
        return@launch
      }
      val snapshot =
        runCatching {
          manager.resolveAndCheckSources(
            media = media,
            seasonNumber = if (media.type == MediaType.SERIES) seasonNumber else null,
            episodeNumber = if (media.type == MediaType.SERIES) episodeNumber else null,
          )
        }.getOrNull()

      _mediaSourcesState.value =
        if (snapshot != null) {
          MediaSourcesUiState(
            isLoading = false,
            candidates = snapshot.candidates,
            activeProviderCount = snapshot.activeProviderCount,
            diagnostics = snapshot.diagnostics,
          )
        } else {
          MediaSourcesUiState(
            isLoading = false,
            diagnostics = listOf("Unable to check provider source availability."),
          )
        }
    }
  }
}

internal object NoOpPlaybackProgressRepository : PlaybackProgressRepository {
  override fun observeProgress(progressKey: String): Flow<PlaybackProgress?> = flowOf(null)
  override fun observeProgressForMedia(mediaId: String): Flow<List<PlaybackProgress>> =
    flowOf(emptyList())
  override fun observeResumeHistory(): Flow<List<PlaybackProgress>> = flowOf(emptyList())
  override suspend fun getProgressOnce(progressKey: String): PlaybackProgress? = null
  override suspend fun saveProgress(
    mediaId: String,
    seasonNumber: Int?,
    episodeNumber: Int?,
    episodeTitle: String?,
    positionMs: Long,
    durationMs: Long,
    sourcePluginId: String?,
    sourcePluginName: String?,
    lastStreamUrl: String?,
    lastFormat: StreamFormat,
  ) = Unit
  override suspend fun markCompleted(
    mediaId: String,
    seasonNumber: Int?,
    episodeNumber: Int?,
    episodeTitle: String?,
    durationMs: Long,
  ) = Unit
  override suspend fun clearProgress(progressKey: String) = Unit
}

private object NoOpPluginRepositoryStore : PluginRepositoryStore {
  override fun observeRepositories(): Flow<List<PluginRepository>> = flowOf(emptyList())
  override fun observePlugins(): Flow<List<Plugin>> = flowOf(emptyList())
  override fun observePluginById(pluginId: String): Flow<Plugin?> = flowOf(null)
  override fun observeErrorLogs(): Flow<List<PluginErrorReport>> = flowOf(emptyList())
  override fun observeErrorLogsForPlugin(pluginId: String): Flow<List<PluginErrorReport>> =
    flowOf(emptyList())
  override suspend fun installPlugin(pluginId: String) = Unit
  override suspend fun updatePlugin(pluginId: String) = Unit
  override suspend fun uninstallPlugin(pluginId: String) = Unit
  override suspend fun toggleInstallState(pluginId: String) = Unit
  override suspend fun toggleEnabledStatus(pluginId: String) = Unit
  override suspend fun discoverAndRefreshAll(): Int = 0
  override suspend fun refreshRepository(repositoryId: String) =
    RepositoryConnectivityResult(
      repositoryId = repositoryId,
      manifestUrl = "",
      isReachable = true,
      isManifestValid = true,
      latencyMs = 0L,
      httpStatusCode = 200,
      discoveredPluginCount = 0,
      availablePluginCount = 0,
      message = "OK",
      checkedAtMillis = 0L,
    )
  override suspend fun addRepositoryByUrl(rawUrl: String): AddRepositoryResult =
    AddRepositoryResult.Rejected("Unavailable")
  override suspend fun removeRepository(repositoryId: String) = Unit
  override suspend fun testRepositoryConnectivity(repositoryId: String) =
    RepositoryConnectivityResult(
      repositoryId = repositoryId,
      manifestUrl = "",
      isReachable = true,
      isManifestValid = true,
      latencyMs = 0L,
      httpStatusCode = 200,
      discoveredPluginCount = 0,
      availablePluginCount = 0,
      message = "OK",
      checkedAtMillis = 0L,
    )
  override suspend fun testPluginAvailability(pluginId: String) =
    PluginAvailabilityResult(
      pluginId = pluginId,
      isAvailable = false,
      latencyMs = 0L,
      statusCode = null,
      message = "Unavailable",
      checkedAtMillis = 0L,
    )
  override suspend fun reportPluginError(
    pluginId: String?,
    repositoryId: String?,
    source: String,
    message: String,
    severity: PluginErrorSeverity,
  ) = Unit
  override suspend fun clearPluginErrors(pluginId: String?) = Unit
  override suspend fun ensureSeeded() = Unit
  override suspend fun updateBooleanField(pluginId: String, key: String, value: Boolean) = Unit
  override suspend fun updateTextField(pluginId: String, key: String, value: String) = Unit
  override suspend fun updateSelectField(pluginId: String, key: String, option: String) = Unit
  override suspend fun resetConfiguration(pluginId: String) = Unit
}
