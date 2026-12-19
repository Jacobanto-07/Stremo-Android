package com.example.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.designsystem.components.FeaturedHeroBanner
import com.example.designsystem.components.GenreFilterRow
import com.example.designsystem.components.MediaPosterCard
import com.example.designsystem.components.SectionHeader
import com.example.designsystem.components.StatusPill
import com.example.designsystem.components.StremoArtworkImage
import com.example.designsystem.components.StremoFocusCard
import com.example.designsystem.components.toDrawableRes
import com.example.designsystem.theme.StremoColors
import com.example.designsystem.theme.StremoTheme
import com.example.domain.model.MediaItem
import com.example.domain.repository.CatalogSyncState
import com.example.ui.player.PlayerViewModel

@Composable
fun HomeScreen(
  onOpenSearch: () -> Unit,
  onOpenMediaDetail: (String) -> Unit,
  onOpenMoviesSection: () -> Unit,
  onOpenSeriesSection: () -> Unit,
  onResumeMedia: (mediaId: String, seasonNumber: Int?, episodeNumber: Int?) -> Unit = { id, _, _ ->
    onOpenMediaDetail(id)
  },
  viewModel: HomeViewModel = hiltViewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val device = StremoTheme.device
  val tokens = StremoTheme.tokens
  val horizontalPadding = device.horizontalSafePadding
  val primaryHeroRequester = remember { FocusRequester() }

  when (val state = uiState) {
    HomeUiState.Loading -> {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = StremoColors.ElectricBlue)
      }
    }

    is HomeUiState.Error -> {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
          text = state.message,
          style = MaterialTheme.typography.bodyLarge,
          color = StremoColors.StatusError,
        )
      }
    }

    is HomeUiState.Success -> {
      LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("home_screen_list"),
        contentPadding =
          PaddingValues(
            top = if (device.useTvTenFootSizing) device.verticalSafePadding else 12.dp,
            bottom = if (device.useTvTenFootSizing) 36.dp else 28.dp,
          ),
        verticalArrangement = Arrangement.spacedBy(tokens.sectionSpacing),
      ) {
        // Search entry point + TMDB live / sample status
        item(key = "home_header") {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            HomeTopUtilityRow(
              syncState = state.syncState,
              showSampleBadges = state.showSampleBadges,
              onOpenSearch = onOpenSearch,
              onRefresh = viewModel::refreshCatalog,
              modifier = Modifier.padding(horizontal = horizontalPadding),
            )
            state.syncState.errorMessage?.let { configError ->
              Surface(
                shape = RoundedCornerShape(12.dp),
                color =
                  if (state.syncState.isTmdbConfigured) StremoColors.StatusErrorContainer
                  else StremoColors.SurfaceNavy,
                border =
                  BorderStroke(
                    1.dp,
                    if (state.syncState.isTmdbConfigured) StremoColors.StatusError.copy(alpha = 0.55f)
                    else StremoColors.StatusWarning.copy(alpha = 0.45f),
                  ),
                modifier =
                  Modifier.fillMaxWidth()
                    .padding(horizontal = horizontalPadding)
                    .testTag("home_tmdb_status_banner"),
              ) {
                Text(
                  text = configError,
                  style = MaterialTheme.typography.bodySmall,
                  color =
                    if (state.syncState.isTmdbConfigured) StremoColors.StatusError
                    else StremoColors.StatusWarning,
                  modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                )
              }
            }
          }
        }

        // Featured Hero Banner
        state.featuredItem?.let { featured ->
          item(key = "home_hero") {
            FeaturedHeroBanner(
              item = featured,
              showSampleBadge = state.showSampleBadges,
              onOpenDetails = { onOpenMediaDetail(featured.id) },
              onToggleLibrary = { viewModel.toggleLibrary(featured.id) },
              onToggleFavorite = { viewModel.toggleFavorite(featured.id) },
              primaryButtonFocusRequester = primaryHeroRequester,
              modifier = Modifier.padding(horizontal = horizontalPadding),
            )
          }
        }

        // Genre Browsing Chips
        item(key = "home_genres") {
          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionHeader(
              title = "Browse by Genre",
              subtitle =
                if (state.syncState.isUsingLiveTmdb) "Filter TMDB movies & series"
                else "Filter the sample catalog",
              modifier = Modifier.padding(horizontal = horizontalPadding),
            )
            GenreFilterRow(
              genres = state.genres,
              selectedGenre = state.selectedGenre,
              onSelectGenre = viewModel::selectGenre,
              contentPadding = PaddingValues(horizontal = horizontalPadding),
            )
          }
        }

        // Genre-filtered shelf when a specific genre is selected
        if (state.selectedGenre != "All" && state.genreFilteredItems.isNotEmpty()) {
          item(key = "home_genre_results") {
            MediaShelfSection(
              title = "${state.selectedGenre} Highlights",
              subtitle = "${state.genreFilteredItems.size} titles",
              items = state.genreFilteredItems,
              showSampleBadges = state.showSampleBadges,
              horizontalPadding = horizontalPadding,
              onItemClick = onOpenMediaDetail,
              onToggleLibrary = viewModel::toggleLibrary,
              onToggleFavorite = viewModel::toggleFavorite,
            )
          }
        }

        // Continue Watching (Room Resume History)
        if (state.continueWatching.isNotEmpty()) {
          item(key = "home_continue_watching") {
            ContinueWatchingShelf(
              entries = state.continueWatching,
              horizontalPadding = horizontalPadding,
              onResume = onResumeMedia,
            )
          }
        }

        // Recently Viewed from Room History
        if (state.recentlyViewed.isNotEmpty()) {
          item(key = "home_recently_viewed") {
            MediaShelfSection(
              title = "Recently Viewed",
              subtitle = "Your Room-persisted viewing history",
              items = state.recentlyViewed,
              showSampleBadges = state.showSampleBadges,
              horizontalPadding = horizontalPadding,
              onItemClick = onOpenMediaDetail,
              onToggleLibrary = viewModel::toggleLibrary,
              onToggleFavorite = viewModel::toggleFavorite,
            )
          }
        }

        // Trending Movies
        if (state.trendingMovies.isNotEmpty()) {
          item(key = "home_trending_movies") {
            MediaShelfSection(
              title = "Trending Movies",
              subtitle =
                if (state.syncState.isUsingLiveTmdb) "Weekly trending films on TMDB"
                else "Sample cinematic releases",
              items = state.trendingMovies,
              showSampleBadges = state.showSampleBadges,
              horizontalPadding = horizontalPadding,
              onItemClick = onOpenMediaDetail,
              onToggleLibrary = viewModel::toggleLibrary,
              onToggleFavorite = viewModel::toggleFavorite,
              actionLabel = "All Movies",
              onActionClick = onOpenMoviesSection,
            )
          }
        }

        // Trending Series
        if (state.trendingSeries.isNotEmpty()) {
          item(key = "home_trending_series") {
            MediaShelfSection(
              title = "Trending Series",
              subtitle = "Weekly trending television shows on TMDB",
              items = state.trendingSeries,
              showSampleBadges = state.showSampleBadges,
              horizontalPadding = horizontalPadding,
              onItemClick = onOpenMediaDetail,
              onToggleLibrary = viewModel::toggleLibrary,
              onToggleFavorite = viewModel::toggleFavorite,
              actionLabel = "All Series",
              onActionClick = onOpenSeriesSection,
            )
          }
        }

        // Popular Movies
        if (state.popularMovies.isNotEmpty()) {
          item(key = "home_popular_movies") {
            MediaShelfSection(
              title = "Popular Movies",
              subtitle = "Audience favorites worldwide",
              items = state.popularMovies,
              showSampleBadges = state.showSampleBadges,
              horizontalPadding = horizontalPadding,
              onItemClick = onOpenMediaDetail,
              onToggleLibrary = viewModel::toggleLibrary,
              onToggleFavorite = viewModel::toggleFavorite,
              actionLabel = "Browse",
              onActionClick = onOpenMoviesSection,
            )
          }
        }

        // Popular Series
        if (state.popularSeries.isNotEmpty()) {
          item(key = "home_popular_series") {
            MediaShelfSection(
              title = "Popular Series",
              subtitle = "Multi-season hits & ongoing shows",
              items = state.popularSeries,
              showSampleBadges = state.showSampleBadges,
              horizontalPadding = horizontalPadding,
              onItemClick = onOpenMediaDetail,
              onToggleLibrary = viewModel::toggleLibrary,
              onToggleFavorite = viewModel::toggleFavorite,
              actionLabel = "All Series",
              onActionClick = onOpenSeriesSection,
            )
          }
        }

        // Top Rated Movies
        if (state.topRatedMovies.isNotEmpty()) {
          item(key = "home_top_rated_movies") {
            MediaShelfSection(
              title = "Top Rated Movies",
              subtitle = "Highest rated feature films on TMDB",
              items = state.topRatedMovies,
              showSampleBadges = state.showSampleBadges,
              horizontalPadding = horizontalPadding,
              onItemClick = onOpenMediaDetail,
              onToggleLibrary = viewModel::toggleLibrary,
              onToggleFavorite = viewModel::toggleFavorite,
            )
          }
        }

        // Top Rated Series
        if (state.topRatedSeries.isNotEmpty()) {
          item(key = "home_top_rated_series") {
            MediaShelfSection(
              title = "Top Rated Series",
              subtitle = "Critically acclaimed TV series on TMDB",
              items = state.topRatedSeries,
              showSampleBadges = state.showSampleBadges,
              horizontalPadding = horizontalPadding,
              onItemClick = onOpenMediaDetail,
              onToggleLibrary = viewModel::toggleLibrary,
              onToggleFavorite = viewModel::toggleFavorite,
            )
          }
        }

        // Sample fallback shelf when offline/unconfigured
        if (!state.syncState.isUsingLiveTmdb && state.recentlyAdded.isNotEmpty()) {
          item(key = "home_recently_added") {
            MediaShelfSection(
              title = "Recently Added",
              subtitle = "Offline sample additions in local Room catalog",
              items = state.recentlyAdded,
              showSampleBadges = state.showSampleBadges,
              horizontalPadding = horizontalPadding,
              onItemClick = onOpenMediaDetail,
              onToggleLibrary = viewModel::toggleLibrary,
              onToggleFavorite = viewModel::toggleFavorite,
            )
          }
        }

        item(key = "home_tmdb_attribution") {
          Text(
            text = stringResource(R.string.tmdb_attribution),
            style = MaterialTheme.typography.bodySmall,
            color = StremoColors.TextMuted,
            modifier = Modifier.padding(horizontal = horizontalPadding),
          )
        }
      }
    }
  }
}

@Composable
private fun HomeTopUtilityRow(
  syncState: CatalogSyncState,
  showSampleBadges: Boolean,
  onOpenSearch: () -> Unit,
  onRefresh: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    StremoFocusCard(
      onClick = onOpenSearch,
      shape = RoundedCornerShape(999.dp),
      containerColor = StremoColors.SurfaceNavy.copy(alpha = 0.92f),
      focusedContainerColor = StremoColors.ElevatedNavy,
      unfocusedBorderColor = StremoColors.BorderSubtle,
      focusScale = 1.02f,
      modifier = Modifier.weight(1f).testTag("home_search_entry"),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Rounded.Search,
          contentDescription = "Search",
          tint = StremoColors.ElectricBlue,
          modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
          text = stringResource(R.string.search_hint),
          style = MaterialTheme.typography.bodyMedium,
          color = StremoColors.TextSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    if (StremoTheme.device.useTvTenFootSizing || StremoTheme.device.useSideNavigation) {
      when {
        syncState.isSyncing -> {
          StatusPill(
            text = "SYNCING TMDB…",
            color = StremoColors.ElectricBlue,
            containerColor = StremoColors.SurfaceNavy,
          )
        }
        syncState.isUsingLiveTmdb -> {
          StatusPill(
            text = stringResource(R.string.tmdb_live_badge),
            color = StremoColors.StatusActive,
            containerColor = StremoColors.SurfaceNavy,
          )
        }
        showSampleBadges -> {
          StatusPill(
            text =
              if (syncState.isTmdbConfigured) "OFFLINE SAMPLE"
              else stringResource(R.string.tmdb_key_missing_badge),
            color = StremoColors.StatusWarning,
            containerColor = StremoColors.SurfaceNavy,
          )
        }
      }
    }

    if (!StremoTheme.device.isHardwareTv && syncState.isTmdbConfigured) {
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = StremoColors.SurfaceNavy,
        border = BorderStroke(1.dp, StremoColors.BorderSubtle),
      ) {
        IconButton(
          onClick = onRefresh,
          modifier = Modifier.testTag("home_refresh_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = "Refresh TMDB catalog",
            tint = StremoColors.ElectricBlue,
          )
        }
      }
    }
  }
}

@Composable
private fun MediaShelfSection(
  title: String,
  subtitle: String,
  items: List<MediaItem>,
  showSampleBadges: Boolean,
  horizontalPadding: Dp,
  onItemClick: (String) -> Unit,
  onToggleLibrary: (String) -> Unit,
  onToggleFavorite: (String) -> Unit,
  actionLabel: String? = null,
  onActionClick: (() -> Unit)? = null,
) {
  val tokens = StremoTheme.tokens

  Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    SectionHeader(
      title = title,
      subtitle = subtitle,
      modifier = Modifier.padding(horizontal = horizontalPadding),
      trailingContent =
        if (actionLabel != null && onActionClick != null) {
          {
            StremoFocusCard(
              onClick = onActionClick,
              shape = RoundedCornerShape(999.dp),
              containerColor = StremoColors.SurfaceNavy,
              focusedContainerColor = StremoColors.VioletDeep,
            ) {
              Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelLarge,
                color = StremoColors.ElectricBlue,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
              )
            }
          }
        } else {
          null
        },
    )

    LazyRow(
      modifier = Modifier.fillMaxWidth().focusGroup().focusRestorer(),
      contentPadding = PaddingValues(horizontal = horizontalPadding),
      horizontalArrangement = Arrangement.spacedBy(tokens.itemSpacing),
    ) {
      items(items, key = { it.id }) { media ->
        MediaPosterCard(
          item = media,
          showSampleBadge = showSampleBadges,
          onClick = { onItemClick(media.id) },
          onToggleLibrary = { onToggleLibrary(media.id) },
          onToggleFavorite = { onToggleFavorite(media.id) },
        )
      }
    }
  }
}

@Composable
private fun ContinueWatchingShelf(
  entries: List<ContinueWatchingEntry>,
  horizontalPadding: Dp,
  onResume: (mediaId: String, seasonNumber: Int?, episodeNumber: Int?) -> Unit,
) {
  val tokens = StremoTheme.tokens
  Column(
    verticalArrangement = Arrangement.spacedBy(14.dp),
    modifier = Modifier.testTag("home_continue_watching_shelf"),
  ) {
    SectionHeader(
      title = "Continue Watching",
      subtitle = "Resume playback from your saved Room position",
      modifier = Modifier.padding(horizontal = horizontalPadding),
    )
    LazyRow(
      modifier = Modifier.fillMaxWidth().focusGroup().focusRestorer(),
      contentPadding = PaddingValues(horizontal = horizontalPadding),
      horizontalArrangement = Arrangement.spacedBy(tokens.itemSpacing),
    ) {
      items(entries, key = { it.progress.progressKey }) { entry ->
        val progress = entry.progress
        val media = entry.media
        StremoFocusCard(
          onClick = { onResume(media.id, progress.seasonNumber, progress.episodeNumber) },
          shape = RoundedCornerShape(16.dp),
          containerColor = StremoColors.SurfaceNavy,
          focusedContainerColor = StremoColors.ElevatedNavy,
          modifier =
            Modifier.width(if (StremoTheme.device.useTvTenFootSizing) 268.dp else 232.dp)
              .testTag("continue_card_${progress.progressKey}"),
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            Box(
              modifier =
                Modifier.fillMaxWidth()
                  .aspectRatio(16f / 9f)
                  .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                  .background(StremoColors.MidnightNavy),
            ) {
              StremoArtworkImage(
                imageUrl = media.backdropUrl ?: media.posterUrl,
                fallbackRes = media.artworkKey.toDrawableRes(),
                contentDescription = "Resume ${media.title}",
                modifier = Modifier.fillMaxSize(),
              )
              Surface(
                shape = RoundedCornerShape(999.dp),
                color = StremoColors.Obsidian.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, StremoColors.ElectricBlue.copy(alpha = 0.7f)),
                modifier = Modifier.align(Alignment.Center),
              ) {
                Icon(
                  imageVector = Icons.Rounded.PlayArrow,
                  contentDescription = "Resume",
                  tint = StremoColors.ElectricBlue,
                  modifier = Modifier.padding(10.dp).size(22.dp),
                )
              }
              Surface(
                shape = RoundedCornerShape(6.dp),
                color = StremoColors.Obsidian.copy(alpha = 0.85f),
                modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
              ) {
                Text(
                  text =
                    if (progress.seasonNumber != null && progress.episodeNumber != null) {
                      "S${progress.seasonNumber}E${progress.episodeNumber} • ${PlayerViewModel.formatTimestamp(progress.positionMs)}"
                    } else {
                      PlayerViewModel.formatTimestamp(progress.positionMs)
                    },
                  style = MaterialTheme.typography.labelSmall,
                  color = StremoColors.ElectricBlue,
                  modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                )
              }
              if (progress.progressFraction > 0f) {
                LinearProgressIndicator(
                  progress = { progress.progressFraction },
                  color = StremoColors.ElectricBlue,
                  trackColor = StremoColors.Obsidian.copy(alpha = 0.65f),
                  modifier = Modifier.fillMaxWidth().height(4.dp).align(Alignment.BottomCenter),
                )
              }
            }
            Column(
              modifier = Modifier.padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              Text(
                text = media.title,
                style = MaterialTheme.typography.titleSmall,
                color = StremoColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = progress.episodeTitle ?: progress.sourcePluginName ?: "Authorized Stream",
                style = MaterialTheme.typography.bodySmall,
                color = StremoColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }
    }
  }
}
