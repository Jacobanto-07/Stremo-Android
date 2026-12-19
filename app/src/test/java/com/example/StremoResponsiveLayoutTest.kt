package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.mapper.EntityMappers.toDomain
import com.example.data.seed.SampleCatalogData
import com.example.designsystem.theme.StremoTheme
import com.example.domain.model.CatalogSortOption
import com.example.domain.model.MediaItem
import com.example.domain.model.MediaType
import com.example.domain.model.SeriesEpisode
import com.example.domain.model.SeriesSeason
import com.example.domain.repository.CatalogSyncState
import com.example.domain.repository.MediaRepository
import com.example.domain.repository.SettingsRepository
import com.example.domain.repository.UserSettings
import com.example.navigation.StremoAdaptiveScaffold
import com.example.navigation.TopLevelSection
import com.example.platform.DeviceAdaptation
import com.example.platform.StremoPlatformFormFactor
import com.example.ui.catalog.CatalogGridScreen
import com.example.ui.catalog.CatalogScreenMode
import com.example.ui.catalog.CatalogViewModel
import com.example.ui.catalog.MediaDetailScreen
import com.example.ui.home.HomeScreen
import com.example.ui.home.HomeViewModel
import com.example.ui.settings.SettingsScreen
import com.example.ui.settings.SettingsViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w1280dp-h800dp")
class StremoResponsiveLayoutTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun deviceAdaptationRulesProtectPortraitMobileAndPreserveTvRailElsewhere() {
    val portraitPhoneWithTvPreview =
      DeviceAdaptation(
        formFactor = StremoPlatformFormFactor.PHONE,
        widthSizeClass = WindowWidthSizeClass.Compact,
        isHardwareTv = false,
        isLandscape = false,
        hasTouchscreen = true,
        isFireTv = false,
        previewTvMode = true,
      )
    assertFalse(
      "Compact portrait mobile must NOT use side navigation even when TV Preview is enabled",
      portraitPhoneWithTvPreview.useSideNavigation,
    )
    assertFalse(
      "Compact portrait mobile must NOT apply 10-foot overscan margins when TV Preview is enabled",
      portraitPhoneWithTvPreview.useTvTenFootSizing,
    )

    val landscapePhoneWithTvPreview = portraitPhoneWithTvPreview.copy(isLandscape = true)
    assertTrue(landscapePhoneWithTvPreview.useSideNavigation)
    assertTrue(landscapePhoneWithTvPreview.useTvTenFootSizing)

    val tablet =
      DeviceAdaptation(
        formFactor = StremoPlatformFormFactor.TABLET,
        widthSizeClass = WindowWidthSizeClass.Expanded,
        isHardwareTv = false,
        isLandscape = true,
        hasTouchscreen = true,
        isFireTv = false,
        previewTvMode = false,
      )
    assertTrue(tablet.useSideNavigation)
    assertFalse(tablet.useTvTenFootSizing)

    val hardwareTv =
      DeviceAdaptation(
        formFactor = StremoPlatformFormFactor.TV,
        widthSizeClass = WindowWidthSizeClass.Expanded,
        isHardwareTv = true,
        isLandscape = true,
        hasTouchscreen = false,
        isFireTv = false,
        previewTvMode = false,
      )
    assertTrue(hardwareTv.useSideNavigation)
    assertTrue(hardwareTv.useTvTenFootSizing)
  }

  @Test
  fun portraitMobileWithTvPreviewUsesMobileBarsAndUnSqueezedSettings() {
    val settingsRepo = FakeSettingsRepository(UserSettings(previewTvMode = true))
    val settingsViewModel = SettingsViewModel(settingsRepo)
    val device =
      DeviceAdaptation(
        formFactor = StremoPlatformFormFactor.PHONE,
        widthSizeClass = WindowWidthSizeClass.Compact,
        isHardwareTv = false,
        isLandscape = false,
        hasTouchscreen = true,
        isFireTv = false,
        previewTvMode = true,
      )

    composeTestRule.setContent {
      TestHarnessShell(
        width = 360.dp,
        height = 800.dp,
        device = device,
        section = TopLevelSection.SETTINGS,
      ) {
        SettingsScreen(viewModel = settingsViewModel)
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("mobile_top_bar").assertIsDisplayed()
    composeTestRule.onNodeWithTag("mobile_bottom_bar").assertIsDisplayed()
    composeTestRule.onNodeWithTag("tv_preview_badge").assertIsDisplayed()
    composeTestRule.onNodeWithTag("tv_navigation_rail").assertDoesNotExist()
    composeTestRule.onNodeWithText("TV 10-Foot Layout Preview").assertIsDisplayed()

    val toggleBounds = composeTestRule.onNodeWithTag("setting_preview_tv_mode").getUnclippedBoundsInRoot()
    val cardWidth = toggleBounds.right - toggleBounds.left
    assertTrue("Expected un-squeezed settings card >= 310.dp, was $cardWidth", cardWidth >= 310.dp)
    assertTrue("Expected no horizontal overflow past 360.dp, right=${toggleBounds.right}", toggleBounds.right <= 360.dp)

    composeTestRule
      .onNodeWithTag("settings_screen_list")
      .performScrollToNode(hasText("Device & Architecture Profile"))
    composeTestRule.onNodeWithText("Navigation: Bottom Bar (TV Rail in Landscape)").assertIsDisplayed()
  }

  @Test
  fun portraitMobileWithTvPreviewRendersWideMovieGridCards() {
    val mediaRepo = FakeMediaRepository()
    val settingsRepo = FakeSettingsRepository(UserSettings(previewTvMode = true))
    val catalogViewModel = CatalogViewModel(mediaRepo, settingsRepo)
    val device =
      DeviceAdaptation(
        formFactor = StremoPlatformFormFactor.PHONE,
        widthSizeClass = WindowWidthSizeClass.Compact,
        isHardwareTv = false,
        isLandscape = false,
        hasTouchscreen = true,
        isFireTv = false,
        previewTvMode = true,
      )

    composeTestRule.setContent {
      TestHarnessShell(
        width = 360.dp,
        height = 800.dp,
        device = device,
        section = TopLevelSection.MOVIES,
      ) {
        CatalogGridScreen(
          mode = CatalogScreenMode.MOVIES,
          onOpenMediaDetail = {},
          viewModel = catalogViewModel,
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("mobile_bottom_bar").assertIsDisplayed()
    composeTestRule.onNodeWithTag("tv_navigation_rail").assertDoesNotExist()

    val firstCardBounds =
      composeTestRule
        .onAllNodesWithTag("grid_media_card_sample_aetheris_horizon")
        .onFirst()
        .getUnclippedBoundsInRoot()
    val cardWidth = firstCardBounds.right - firstCardBounds.left
    assertTrue("Expected adaptive mobile grid card width >= 148.dp, was $cardWidth", cardWidth >= 148.dp)
    assertTrue("Expected no horizontal overflow past 360.dp, right=${firstCardBounds.right}", firstCardBounds.right <= 360.dp)
  }

  @Test
  fun landscapeMobileWithTvPreviewPreservesTvSideRailAndReadableContent() {
    val settingsRepo = FakeSettingsRepository(UserSettings(previewTvMode = true))
    val settingsViewModel = SettingsViewModel(settingsRepo)
    val device =
      DeviceAdaptation(
        formFactor = StremoPlatformFormFactor.PHONE,
        widthSizeClass = WindowWidthSizeClass.Medium,
        isHardwareTv = false,
        isLandscape = true,
        hasTouchscreen = true,
        isFireTv = false,
        previewTvMode = true,
      )

    composeTestRule.setContent {
      TestHarnessShell(
        width = 800.dp,
        height = 360.dp,
        device = device,
        section = TopLevelSection.SETTINGS,
      ) {
        SettingsScreen(viewModel = settingsViewModel)
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("tv_navigation_rail").assertIsDisplayed()
    composeTestRule.onNodeWithTag("mobile_bottom_bar").assertDoesNotExist()

    val toggleBounds = composeTestRule.onNodeWithTag("setting_preview_tv_mode").getUnclippedBoundsInRoot()
    val cardWidth = toggleBounds.right - toggleBounds.left
    assertTrue("Expected wide landscape settings card >= 450.dp, was $cardWidth", cardWidth >= 450.dp)
    assertTrue("Expected no horizontal overflow past 800.dp, right=${toggleBounds.right}", toggleBounds.right <= 800.dp)

    composeTestRule
      .onNodeWithTag("settings_screen_list")
      .performScrollToNode(hasText("Navigation: TV Preview Side Rail"))
    composeTestRule.onNodeWithText("Navigation: TV Preview Side Rail").assertIsDisplayed()
  }

  @Test
  fun tabletLayoutShowsSideRailAndFullWidthHomeContent() {
    val mediaRepo = FakeMediaRepository()
    val settingsRepo = FakeSettingsRepository(UserSettings(previewTvMode = false))
    val homeViewModel = HomeViewModel(mediaRepo, settingsRepo)
    val device =
      DeviceAdaptation(
        formFactor = StremoPlatformFormFactor.TABLET,
        widthSizeClass = WindowWidthSizeClass.Expanded,
        isHardwareTv = false,
        isLandscape = true,
        hasTouchscreen = true,
        isFireTv = false,
        previewTvMode = false,
      )

    composeTestRule.setContent {
      TestHarnessShell(
        width = 1024.dp,
        height = 768.dp,
        device = device,
        section = TopLevelSection.HOME,
      ) {
        HomeScreen(
          onOpenSearch = {},
          onOpenMediaDetail = {},
          onOpenMoviesSection = {},
          onOpenSeriesSection = {},
          viewModel = homeViewModel,
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("tv_navigation_rail").assertIsDisplayed()
    composeTestRule.onNodeWithTag("mobile_bottom_bar").assertDoesNotExist()
    composeTestRule.onNodeWithTag("home_hero_banner").assertIsDisplayed()

    val heroBounds = composeTestRule.onNodeWithTag("home_hero_banner").getUnclippedBoundsInRoot()
    val heroWidth = heroBounds.right - heroBounds.left
    assertTrue("Expected tablet hero banner >= 650.dp, was $heroWidth", heroWidth >= 650.dp)
    assertTrue("Expected no horizontal overflow past 1024.dp, right=${heroBounds.right}", heroBounds.right <= 1024.dp)
  }

  @Test
  fun hardwareTvLayoutShowsExpandedSideRailAndTenFootHeroBanner() {
    val mediaRepo = FakeMediaRepository()
    val settingsRepo = FakeSettingsRepository(UserSettings(previewTvMode = false))
    val homeViewModel = HomeViewModel(mediaRepo, settingsRepo)
    val device =
      DeviceAdaptation(
        formFactor = StremoPlatformFormFactor.TV,
        widthSizeClass = WindowWidthSizeClass.Expanded,
        isHardwareTv = true,
        isLandscape = true,
        hasTouchscreen = false,
        isFireTv = false,
        previewTvMode = false,
      )

    composeTestRule.setContent {
      TestHarnessShell(
        width = 1280.dp,
        height = 720.dp,
        device = device,
        section = TopLevelSection.HOME,
      ) {
        HomeScreen(
          onOpenSearch = {},
          onOpenMediaDetail = {},
          onOpenMoviesSection = {},
          onOpenSeriesSection = {},
          viewModel = homeViewModel,
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("tv_navigation_rail").assertIsDisplayed()
    composeTestRule.onNodeWithTag("mobile_bottom_bar").assertDoesNotExist()
    composeTestRule.onNodeWithTag("home_hero_banner").assertIsDisplayed()

    val railBounds = composeTestRule.onNodeWithTag("tv_navigation_rail").getUnclippedBoundsInRoot()
    val railWidth = railBounds.right - railBounds.left
    assertTrue("Expected expanded TV side rail >= 190.dp, was $railWidth", railWidth >= 190.dp)

    val heroBounds = composeTestRule.onNodeWithTag("home_hero_banner").getUnclippedBoundsInRoot()
    val heroWidth = heroBounds.right - heroBounds.left
    assertTrue("Expected 10-foot TV hero banner >= 900.dp, was $heroWidth", heroWidth >= 900.dp)
    assertTrue("Expected no horizontal overflow past 1280.dp, right=${heroBounds.right}", heroBounds.right <= 1280.dp)
  }

  @Test
  fun libraryTabsSwitchBetweenWatchlistFavoritesAndRecentlyViewed() {
    val mediaRepo = FakeMediaRepository()
    val settingsRepo = FakeSettingsRepository()
    val catalogViewModel = CatalogViewModel(mediaRepo, settingsRepo)
    val device =
      DeviceAdaptation(
        formFactor = StremoPlatformFormFactor.PHONE,
        widthSizeClass = WindowWidthSizeClass.Compact,
        isHardwareTv = false,
        isLandscape = false,
        hasTouchscreen = true,
        isFireTv = false,
      )

    catalogViewModel.toggleFavorite("sample_neon_nocturne")
    catalogViewModel.onMediaDetailOpened("sample_protocol_zero")

    composeTestRule.setContent {
      TestHarnessShell(
        width = 390.dp,
        height = 800.dp,
        device = device,
        section = TopLevelSection.MY_LIBRARY,
      ) {
        CatalogGridScreen(
          mode = CatalogScreenMode.LIBRARY,
          onOpenMediaDetail = {},
          viewModel = catalogViewModel,
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("library_tab_watchlist").assertIsDisplayed()
    composeTestRule.onNodeWithTag("library_tab_favorites").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("grid_media_card_sample_neon_nocturne").assertIsDisplayed()

    composeTestRule.onNodeWithTag("library_tab_recently_viewed").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("grid_media_card_sample_protocol_zero").assertIsDisplayed()
  }

  @Test
  fun seriesDetailDisplaysCastSeasonsAndEpisodes() {
    val mediaRepo = FakeMediaRepository()
    val settingsRepo = FakeSettingsRepository()
    val catalogViewModel = CatalogViewModel(mediaRepo, settingsRepo)
    val device =
      DeviceAdaptation(
        formFactor = StremoPlatformFormFactor.TABLET,
        widthSizeClass = WindowWidthSizeClass.Expanded,
        isHardwareTv = false,
        isLandscape = true,
        hasTouchscreen = true,
        isFireTv = false,
      )

    composeTestRule.setContent {
      Box(modifier = Modifier.requiredSize(1024.dp, 768.dp)) {
        StremoTheme(deviceAdaptation = device) {
          MediaDetailScreen(
            mediaId = "sample_protocol_zero",
            onNavigateBack = {},
            viewModel = catalogViewModel,
          )
        }
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("detail_favorite_toggle").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("detail_library_toggle").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Cast").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("episode_card_1").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Seasons & Episodes").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("season_chip_1").assertIsDisplayed()
    composeTestRule.onNodeWithTag("season_chip_2").assertIsDisplayed()
  }
}

@Composable
private fun TestHarnessShell(
  width: Dp,
  height: Dp,
  device: DeviceAdaptation,
  section: TopLevelSection,
  content: @Composable () -> Unit,
) {
  val railFocusRequesters = remember { TopLevelSection.entries.associateWith { FocusRequester() } }
  Box(modifier = Modifier.requiredSize(width, height)) {
    StremoTheme(deviceAdaptation = device) {
      StremoAdaptiveScaffold(
        currentSection = section,
        isTopLevelScreen = true,
        onSelectSection = {},
        onOpenSearch = {},
        railFocusRequesters = railFocusRequesters,
      ) {
        content()
      }
    }
  }
}

private class FakeMediaRepository : MediaRepository {
  private val itemsFlow =
    MutableStateFlow(SampleCatalogData.createSeedMediaEntities().map { it.toDomain() })
  private val historyIdsFlow = MutableStateFlow<List<String>>(emptyList())
  private val seedSeasonsAndEpisodes = SampleCatalogData.createSampleSeasonsAndEpisodes()
  private val _syncState = MutableStateFlow(CatalogSyncState())

  override val syncState: StateFlow<CatalogSyncState> = _syncState.asStateFlow()

  override fun observeAllMedia(): Flow<List<MediaItem>> = itemsFlow

  override fun observeMediaByType(type: MediaType): Flow<List<MediaItem>> =
    itemsFlow.map { list -> list.filter { it.type == type } }

  override fun observeLibraryMedia(): Flow<List<MediaItem>> = observeWatchlistMedia()

  override fun observeWatchlistMedia(): Flow<List<MediaItem>> =
    itemsFlow.map { list -> list.filter { it.isInWatchlist || it.isInLibrary } }

  override fun observeFavoriteMedia(): Flow<List<MediaItem>> =
    itemsFlow.map { list -> list.filter { it.isFavorite } }

  override fun observeRecentlyViewedMedia(): Flow<List<MediaItem>> =
    historyIdsFlow.map { ids ->
      val byId = itemsFlow.value.associateBy { it.id }
      ids.mapNotNull { byId[it] }
    }

  override fun observeMediaById(id: String): Flow<MediaItem?> =
    itemsFlow.map { list -> list.firstOrNull { it.id == id } }

  override fun searchMedia(query: String): Flow<List<MediaItem>> =
    itemsFlow.map { list ->
      val q = query.trim().lowercase()
      if (q.isEmpty()) list
      else list.filter { it.title.lowercase().contains(q) }
    }

  override fun observeSeasons(seriesId: String): Flow<List<SeriesSeason>> =
    MutableStateFlow(
      seedSeasonsAndEpisodes.first.filter { it.seriesId == seriesId }.map { it.toDomain() }
    )

  override fun observeEpisodes(seriesId: String, seasonNumber: Int): Flow<List<SeriesEpisode>> =
    MutableStateFlow(
      seedSeasonsAndEpisodes.second
        .filter { it.seriesId == seriesId && it.seasonNumber == seasonNumber }
        .map { it.toDomain() }
    )

  override suspend fun toggleLibrary(mediaId: String) = toggleWatchlist(mediaId)

  override suspend fun toggleWatchlist(mediaId: String) {
    itemsFlow.value =
      itemsFlow.value.map {
        if (it.id == mediaId) {
          val next = !it.isInWatchlist
          it.copy(isInLibrary = next, isInWatchlist = next)
        } else {
          it
        }
      }
  }

  override suspend fun toggleFavorite(mediaId: String) {
    itemsFlow.value =
      itemsFlow.value.map { if (it.id == mediaId) it.copy(isFavorite = !it.isFavorite) else it }
  }

  override suspend fun recordRecentlyViewed(mediaId: String) {
    historyIdsFlow.value = listOf(mediaId) + historyIdsFlow.value.filterNot { it == mediaId }
  }

  override suspend fun removeRecentlyViewed(mediaId: String) {
    historyIdsFlow.value = historyIdsFlow.value.filterNot { it == mediaId }
  }

  override suspend fun clearRecentlyViewed() {
    historyIdsFlow.value = emptyList()
  }

  override suspend fun ensureSeeded() = Unit

  override suspend fun syncHomeCatalog(forceRefresh: Boolean) = Unit

  override suspend fun refreshMediaDetail(mediaId: String) = Unit

  override suspend fun loadSeasonEpisodes(seriesId: String, seasonNumber: Int) = Unit

  override suspend fun searchTmdbRemote(query: String): List<MediaItem> = emptyList()

  override suspend fun discoverRemote(
    type: MediaType?,
    genreName: String?,
    sortBy: CatalogSortOption,
    minRating: Double?,
  ): List<MediaItem> = emptyList()
}

private class FakeSettingsRepository(initial: UserSettings = UserSettings()) : SettingsRepository {
  private val flow = MutableStateFlow(initial)

  override fun observeSettings(): Flow<UserSettings> = flow

  override suspend fun setPreviewTvMode(enabled: Boolean) {
    flow.value = flow.value.copy(previewTvMode = enabled)
  }

  override suspend fun setShowSampleBadges(enabled: Boolean) {
    flow.value = flow.value.copy(showSampleBadges = enabled)
  }

  override suspend fun setHighContrastFocusRing(enabled: Boolean) {
    flow.value = flow.value.copy(highContrastFocusRing = enabled)
  }

  override suspend fun setPreferredMetadataLanguage(language: String) {
    flow.value = flow.value.copy(preferredMetadataLanguage = language)
  }

  override suspend fun setMedia3PlaceholderQuality(quality: String) {
    flow.value = flow.value.copy(media3PlaceholderQuality = quality)
  }

  override suspend fun ensureInitialized() = Unit
}
