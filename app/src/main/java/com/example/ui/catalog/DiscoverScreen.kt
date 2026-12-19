package com.example.ui.catalog

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.designsystem.components.MediaGridCard
import com.example.designsystem.components.SampleCatalogueBadge
import com.example.designsystem.components.SectionHeader
import com.example.designsystem.components.StremoFocusCard
import com.example.designsystem.theme.StremoColors
import com.example.designsystem.theme.StremoTheme
import com.example.domain.model.CatalogSortOption
import com.example.domain.model.MediaType

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiscoverScreen(
  initialQuery: String = "",
  onOpenMediaDetail: (String) -> Unit,
  viewModel: CatalogViewModel = hiltViewModel(),
) {
  val state by viewModel.discoverState.collectAsStateWithLifecycle()
  val device = StremoTheme.device
  val tokens = StremoTheme.tokens
  val horizontalPadding = device.horizontalSafePadding
  val keyboardController = LocalSoftwareKeyboardController.current

  LaunchedEffect(initialQuery) {
    if (initialQuery.isNotBlank() && state.query.isBlank()) {
      viewModel.updateSearchQuery(initialQuery)
    }
  }

  LazyVerticalGrid(
    columns = GridCells.Adaptive(minSize = device.gridMinCardWidth),
    modifier =
      Modifier.fillMaxSize()
        .focusGroup()
        .focusRestorer()
        .testTag("discover_screen_grid"),
    contentPadding =
      PaddingValues(
        start = horizontalPadding,
        end = horizontalPadding,
        top = if (device.useTvTenFootSizing) device.verticalSafePadding else 14.dp,
        bottom = 28.dp,
      ),
    horizontalArrangement = Arrangement.spacedBy(tokens.itemSpacing),
    verticalArrangement = Arrangement.spacedBy(18.dp),
  ) {
    item(span = { GridItemSpan(maxLineSpan) }, key = "discover_header") {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          SectionHeader(
            title = "Discover",
            subtitle =
              if (state.syncState.isUsingLiveTmdb) "Live TMDB search, genre, rating & sort filters"
              else "Search titles, cast, or filter the sample catalog",
            modifier = Modifier.weight(1f),
          )
          if (state.syncState.isUsingLiveTmdb) {
            SampleCatalogueBadge(label = "TMDB LIVE")
          } else if (state.showSampleBadges) {
            SampleCatalogueBadge(label = "LOCAL SAMPLE")
          }
        }

        OutlinedTextField(
          value = state.query,
          onValueChange = viewModel::updateSearchQuery,
          singleLine = true,
          placeholder = {
            Text(
              text = stringResource(R.string.search_hint),
              color = StremoColors.TextMuted,
            )
          },
          leadingIcon = {
            Icon(
              imageVector = Icons.Rounded.Search,
              contentDescription = "Search",
              tint = StremoColors.ElectricBlue,
            )
          },
          trailingIcon = {
            Row(verticalAlignment = Alignment.CenterVertically) {
              if (state.isSearchingRemote) {
                CircularProgressIndicator(
                  color = StremoColors.ElectricBlue,
                  strokeWidth = 2.dp,
                  modifier = Modifier.size(18.dp),
                )
              }
              if (state.query.isNotEmpty()) {
                IconButton(
                  onClick = { viewModel.updateSearchQuery("") },
                  modifier = Modifier.testTag("clear_search_button"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Clear,
                    contentDescription = "Clear search",
                    tint = StremoColors.TextSecondary,
                  )
                }
              }
            }
          },
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
          keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() }),
          shape = RoundedCornerShape(16.dp),
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedContainerColor = StremoColors.ElevatedNavy,
              unfocusedContainerColor = StremoColors.SurfaceNavy,
              focusedBorderColor = StremoColors.ElectricBlue,
              unfocusedBorderColor = StremoColors.BorderSubtle,
              focusedTextColor = StremoColors.TextPrimary,
              unfocusedTextColor = StremoColors.TextPrimary,
              cursorColor = StremoColors.ElectricBlue,
            ),
          modifier = Modifier.fillMaxWidth().testTag("discover_search_input"),
        )

        // Type + Rating + Sort Filter Chips (D-pad & touch friendly)
        FlowRow(
          modifier = Modifier.fillMaxWidth().focusGroup().focusRestorer(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          DiscoverFilterChip(
            label = "All Types",
            selected = state.selectedType == null,
            onClick = { viewModel.setDiscoverType(null) },
            testTag = "discover_type_all",
          )
          DiscoverFilterChip(
            label = "Movies",
            selected = state.selectedType == MediaType.MOVIE,
            onClick = { viewModel.setDiscoverType(MediaType.MOVIE) },
            testTag = "discover_type_movie",
          )
          DiscoverFilterChip(
            label = "TV Series",
            selected = state.selectedType == MediaType.SERIES,
            onClick = { viewModel.setDiscoverType(MediaType.SERIES) },
            testTag = "discover_type_series",
          )
          DiscoverFilterChip(
            label = "7.0+ Rated",
            selected = state.minRating == 7.0,
            onClick = {
              viewModel.setDiscoverMinRating(if (state.minRating == 7.0) null else 7.0)
            },
            testTag = "discover_rating_7",
          )
          DiscoverFilterChip(
            label = "8.0+ Rated",
            selected = state.minRating == 8.0,
            onClick = {
              viewModel.setDiscoverMinRating(if (state.minRating == 8.0) null else 8.0)
            },
            testTag = "discover_rating_8",
          )
          listOf(
            CatalogSortOption.POPULARITY,
            CatalogSortOption.TOP_RATED,
            CatalogSortOption.NEWEST,
          ).forEach { sortOption ->
            DiscoverFilterChip(
              label = "Sort: ${sortOption.label}",
              selected = state.selectedSort == sortOption,
              onClick = { viewModel.setDiscoverSort(sortOption) },
              testTag = "discover_sort_${sortOption.name.lowercase()}",
            )
          }
        }
      }
    }

    // Quick Genre Explorer Cards (TV D-pad & Mobile friendly)
    if (state.genreCards.isNotEmpty()) {
      item(span = { GridItemSpan(maxLineSpan) }, key = "discover_genres") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = "Explore by Genre",
            style = MaterialTheme.typography.titleMedium,
            color = StremoColors.TextSecondary,
          )
          LazyRow(
            modifier = Modifier.fillMaxWidth().focusGroup().focusRestorer(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            items(state.genreCards, key = { it.name }) { category ->
              val isSelected = state.selectedGenre.equals(category.name, ignoreCase = true)
              StremoFocusCard(
                onClick = {
                  viewModel.setDiscoverGenre(if (isSelected) "All" else category.name)
                },
                shape = RoundedCornerShape(16.dp),
                containerColor =
                  if (isSelected) StremoColors.VioletDeep else StremoColors.SurfaceNavy,
                focusedContainerColor = StremoColors.ElevatedNavy,
                unfocusedBorderColor =
                  if (isSelected) StremoColors.ElectricBlue else StremoColors.BorderSubtle,
                modifier = Modifier.testTag("discover_genre_${category.name.lowercase()}"),
              ) {
                Column(
                  modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Text(
                    text = category.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = StremoColors.TextPrimary,
                  )
                  Text(
                    text = category.tagline,
                    style = MaterialTheme.typography.labelSmall,
                    color =
                      if (isSelected) StremoColors.ElectricBlue else StremoColors.TextMuted,
                  )
                }
              }
            }
          }
        }
      }
    }

    item(span = { GridItemSpan(maxLineSpan) }, key = "results_count") {
      val heading =
        if (state.query.isBlank()) "Catalog Results (${state.results.size})"
        else "Results for \"${state.query}\" (${state.results.size})"
      Text(
        text = heading,
        style = MaterialTheme.typography.titleMedium,
        color = StremoColors.TextPrimary,
      )
    }

    if (state.results.isEmpty()) {
      item(span = { GridItemSpan(maxLineSpan) }, key = "discover_empty") {
        Surface(
          modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
          shape = RoundedCornerShape(18.dp),
          color = StremoColors.SurfaceNavy,
          border = BorderStroke(1.dp, StremoColors.BorderSubtle),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.TravelExplore,
              contentDescription = null,
              tint = StremoColors.VioletBright,
              modifier = Modifier.size(40.dp),
            )
            Text(
              text = "No Titles Matched",
              style = MaterialTheme.typography.titleLarge,
              color = StremoColors.TextPrimary,
            )
            Text(
              text = "Try searching another title, genre, or relaxing the rating/type filter.",
              style = MaterialTheme.typography.bodyMedium,
              color = StremoColors.TextSecondary,
            )
          }
        }
      }
    } else {
      items(state.results, key = { it.id }) { item ->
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

@Composable
private fun DiscoverFilterChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  testTag: String,
) {
  StremoFocusCard(
    onClick = onClick,
    shape = RoundedCornerShape(999.dp),
    containerColor = if (selected) StremoColors.VioletDeep else StremoColors.SurfaceNavy,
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
      modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
    )
  }
}
