package com.example.ui.catalog

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.designsystem.components.GenreFilterRow
import com.example.designsystem.components.MediaGridCard
import com.example.designsystem.components.SampleCatalogueBadge
import com.example.designsystem.components.SectionHeader
import com.example.designsystem.components.StremoActionButton
import com.example.designsystem.components.StremoFocusCard
import com.example.designsystem.theme.StremoColors
import com.example.designsystem.theme.StremoTheme
import com.example.domain.model.CatalogCategoryFilter
import com.example.domain.model.CatalogSortOption
import com.example.domain.model.LibraryTab

enum class CatalogScreenMode(val title: String, val subtitle: String) {
  MOVIES("Movies", "Browse trending, popular & top-rated films"),
  SERIES("Series", "Explore trending, popular & top-rated shows"),
  LIBRARY("My Library", "Watchlist, Favorites & Recently Viewed persisted in Room"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CatalogGridScreen(
  mode: CatalogScreenMode,
  onOpenMediaDetail: (String) -> Unit,
  onExploreDiscover: () -> Unit = {},
  viewModel: CatalogViewModel = hiltViewModel(),
) {
  val stateFlow =
    when (mode) {
      CatalogScreenMode.MOVIES -> viewModel.moviesState
      CatalogScreenMode.SERIES -> viewModel.seriesState
      CatalogScreenMode.LIBRARY -> viewModel.libraryState
    }
  val state by stateFlow.collectAsStateWithLifecycle()
  val device = StremoTheme.device
  val tokens = StremoTheme.tokens
  val horizontalPadding = device.horizontalSafePadding

  if (state.isLoading) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      CircularProgressIndicator(color = StremoColors.ElectricBlue)
    }
    return
  }

  LazyVerticalGrid(
    columns = GridCells.Adaptive(minSize = device.gridMinCardWidth),
    modifier =
      Modifier.fillMaxSize()
        .focusGroup()
        .focusRestorer()
        .testTag("catalog_grid_${mode.name.lowercase()}"),
    contentPadding =
      PaddingValues(
        start = horizontalPadding,
        end = horizontalPadding,
        top = if (device.useTvTenFootSizing) device.verticalSafePadding else 14.dp,
        bottom = 28.dp,
      ),
    horizontalArrangement = Arrangement.spacedBy(tokens.itemSpacing),
    verticalArrangement = Arrangement.spacedBy(20.dp),
  ) {
    item(span = { GridItemSpan(maxLineSpan) }, key = "catalog_header") {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          SectionHeader(
            title = mode.title,
            subtitle = "${state.items.size} titles • ${mode.subtitle}",
            modifier = Modifier.weight(1f),
          )
          if (mode != CatalogScreenMode.LIBRARY) {
            if (state.syncState.isUsingLiveTmdb) {
              SampleCatalogueBadge(label = "TMDB LIVE")
            } else if (state.showSampleBadges) {
              SampleCatalogueBadge(label = "SAMPLE")
            }
          }
        }

        if (mode == CatalogScreenMode.LIBRARY) {
          LibraryTabsRow(
            selectedTab = state.selectedLibraryTab,
            watchlistCount = state.watchlistCount,
            favoritesCount = state.favoritesCount,
            historyCount = state.historyCount,
            onSelectTab = viewModel::selectLibraryTab,
            onClearHistory =
              if (state.selectedLibraryTab == LibraryTab.RECENTLY_VIEWED && state.historyCount > 0) {
                viewModel::clearRecentlyViewed
              } else {
                null
              },
          )
        } else {
          // Category filter row: All / Trending / Popular / Top Rated
          LazyRow(
            modifier = Modifier.fillMaxWidth().focusGroup().focusRestorer(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(CatalogCategoryFilter.entries, key = { it.name }) { category ->
              val selected = category == state.selectedCategory
              FilterPillChip(
                label = category.label,
                selected = selected,
                onClick = {
                  if (mode == CatalogScreenMode.MOVIES) viewModel.setMovieCategory(category)
                  else viewModel.setSeriesCategory(category)
                },
                testTag = "catalog_category_${category.name.lowercase()}",
              )
            }
          }

          // Sort chips row
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            CatalogSortOption.entries.forEach { sortOption ->
              val selected = sortOption == state.selectedSort
              FilterPillChip(
                label = "Sort: ${sortOption.label}",
                selected = selected,
                onClick = {
                  if (mode == CatalogScreenMode.MOVIES) viewModel.setMovieSort(sortOption)
                  else viewModel.setSeriesSort(sortOption)
                },
                testTag = "catalog_sort_${sortOption.name.lowercase()}",
              )
            }
          }

          if (state.genres.size > 1) {
            GenreFilterRow(
              genres = state.genres,
              selectedGenre = state.selectedGenre,
              onSelectGenre = { genre ->
                if (mode == CatalogScreenMode.MOVIES) viewModel.setMovieGenre(genre)
                else viewModel.setSeriesGenre(genre)
              },
              contentPadding = PaddingValues(0.dp),
            )
          }
        }
      }
    }

    if (state.items.isEmpty()) {
      item(span = { GridItemSpan(maxLineSpan) }, key = "catalog_empty") {
        EmptyCatalogStateCard(
          mode = mode,
          libraryTab = state.selectedLibraryTab,
          onExploreDiscover = onExploreDiscover,
        )
      }
    } else {
      items(state.items, key = { "${state.selectedLibraryTab.name}_${it.id}" }) { item ->
        MediaGridCard(
          item = item,
          showSampleBadge = state.showSampleBadges,
          onClick = { onOpenMediaDetail(item.id) },
          onToggleLibrary = { viewModel.toggleLibrary(item.id) },
          onToggleFavorite = { viewModel.toggleFavorite(item.id) },
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LibraryTabsRow(
  selectedTab: LibraryTab,
  watchlistCount: Int,
  favoritesCount: Int,
  historyCount: Int,
  onSelectTab: (LibraryTab) -> Unit,
  onClearHistory: (() -> Unit)?,
) {
  FlowRow(
    modifier = Modifier.fillMaxWidth().focusGroup().focusRestorer(),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    LibraryTab.entries.forEach { tab ->
      val count =
        when (tab) {
          LibraryTab.WATCHLIST -> watchlistCount
          LibraryTab.FAVORITES -> favoritesCount
          LibraryTab.RECENTLY_VIEWED -> historyCount
        }
      val selected = tab == selectedTab
      StremoFocusCard(
        onClick = { onSelectTab(tab) },
        shape = RoundedCornerShape(999.dp),
        containerColor = if (selected) StremoColors.VioletDeep else StremoColors.SurfaceNavy,
        focusedContainerColor = if (selected) StremoColors.Violet else StremoColors.ElevatedNavy,
        unfocusedBorderColor =
          if (selected) StremoColors.ElectricBlue else StremoColors.BorderSubtle,
        modifier = Modifier.testTag("library_tab_${tab.name.lowercase()}"),
      ) {
        Text(
          text = "${tab.label} ($count)",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
          color = if (selected) StremoColors.TextPrimary else StremoColors.TextSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        )
      }
    }

    if (onClearHistory != null) {
      StremoFocusCard(
        onClick = onClearHistory,
        shape = RoundedCornerShape(999.dp),
        containerColor = StremoColors.SurfaceNavy,
        focusedContainerColor = StremoColors.StatusErrorContainer,
        unfocusedBorderColor = StremoColors.StatusError.copy(alpha = 0.45f),
        modifier = Modifier.testTag("clear_history_button"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Outlined.DeleteSweep,
            contentDescription = null,
            tint = StremoColors.StatusError,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "Clear History",
            style = MaterialTheme.typography.labelLarge,
            color = StremoColors.StatusError,
            maxLines = 1,
          )
        }
      }
    }
  }
}

@Composable
private fun FilterPillChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  testTag: String,
) {
  StremoFocusCard(
    onClick = onClick,
    shape = RoundedCornerShape(999.dp),
    containerColor = if (selected) StremoColors.ElectricBlueDeep else StremoColors.SurfaceNavy,
    focusedContainerColor = StremoColors.ElevatedNavy,
    unfocusedBorderColor = if (selected) StremoColors.ElectricBlue else StremoColors.BorderSubtle,
    modifier = Modifier.testTag(testTag),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = if (selected) StremoColors.TextPrimary else StremoColors.TextSecondary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
    )
  }
}

@Composable
private fun EmptyCatalogStateCard(
  mode: CatalogScreenMode,
  libraryTab: LibraryTab,
  onExploreDiscover: () -> Unit,
) {
  val icon =
    when {
      mode == CatalogScreenMode.LIBRARY && libraryTab == LibraryTab.FAVORITES ->
        Icons.Outlined.FavoriteBorder
      mode == CatalogScreenMode.LIBRARY && libraryTab == LibraryTab.RECENTLY_VIEWED ->
        Icons.Outlined.History
      else -> Icons.Outlined.BookmarkBorder
    }

  val title =
    when {
      mode == CatalogScreenMode.LIBRARY && libraryTab == LibraryTab.WATCHLIST ->
        "Your Watchlist is Empty"
      mode == CatalogScreenMode.LIBRARY && libraryTab == LibraryTab.FAVORITES ->
        "No Favorites Saved Yet"
      mode == CatalogScreenMode.LIBRARY && libraryTab == LibraryTab.RECENTLY_VIEWED ->
        "No Recently Viewed Titles"
      else -> "No Matching Titles"
    }

  val body =
    when {
      mode == CatalogScreenMode.LIBRARY && libraryTab == LibraryTab.WATCHLIST ->
        "Tap the bookmark icon on any movie or series to add it to your Room-backed Watchlist."
      mode == CatalogScreenMode.LIBRARY && libraryTab == LibraryTab.FAVORITES ->
        "Tap the heart icon on any card or detail page to mark favorites."
      mode == CatalogScreenMode.LIBRARY && libraryTab == LibraryTab.RECENTLY_VIEWED ->
        "Titles you open from Home, Movies, Series, or Discover automatically appear here."
      else -> "Try selecting a different category, sort, or genre filter above."
    }

  Surface(
    modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
    shape = RoundedCornerShape(20.dp),
    color = StremoColors.SurfaceNavy,
    border = BorderStroke(1.dp, StremoColors.BorderSubtle),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(32.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = StremoColors.ElectricBlue,
        modifier = Modifier.size(44.dp),
      )
      Text(
        text = title,
        style = MaterialTheme.typography.headlineSmall,
        color = StremoColors.TextPrimary,
        textAlign = TextAlign.Center,
      )
      Text(
        text = body,
        style = MaterialTheme.typography.bodyMedium,
        color = StremoColors.TextSecondary,
        textAlign = TextAlign.Center,
      )
      if (mode == CatalogScreenMode.LIBRARY) {
        Spacer(modifier = Modifier.height(4.dp))
        StremoActionButton(
          onClick = onExploreDiscover,
          isPrimary = true,
        ) {
          Text(
            text = "Explore Discover",
            style = MaterialTheme.typography.labelLarge,
            color = StremoColors.TextPrimary,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
          )
        }
      }
    }
  }
}
