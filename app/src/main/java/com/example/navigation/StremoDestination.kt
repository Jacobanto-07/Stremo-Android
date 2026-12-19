package com.example.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.serialization.Serializable

@Serializable sealed interface StremoRoute {
  @Serializable data object Home : StremoRoute

  @Serializable data object Movies : StremoRoute

  @Serializable data object Series : StremoRoute

  @Serializable data class Discover(val initialQuery: String = "") : StremoRoute

  @Serializable data object MyLibrary : StremoRoute

  @Serializable data object Plugins : StremoRoute

  @Serializable data object Settings : StremoRoute

  @Serializable data class MediaDetail(val mediaId: String) : StremoRoute

  @Serializable data class PluginDetail(val pluginId: String) : StremoRoute

  @Serializable
  data class Player(
    val mediaId: String,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val streamUrl: String? = null,
    val subtitleUrl: String? = null,
    val resumeFromSaved: Boolean = true,
  ) : StremoRoute
}

enum class TopLevelSection(
  val route: StremoRoute,
  val label: String,
  val shortLabel: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String,
  val showInMobileBottomBar: Boolean,
) {
  HOME(
    route = StremoRoute.Home,
    label = "Home",
    shortLabel = "Home",
    selectedIcon = Icons.Rounded.Home,
    unselectedIcon = Icons.Outlined.Home,
    testTag = "nav_home",
    showInMobileBottomBar = true,
  ),
  MOVIES(
    route = StremoRoute.Movies,
    label = "Movies",
    shortLabel = "Movies",
    selectedIcon = Icons.Rounded.Movie,
    unselectedIcon = Icons.Outlined.Movie,
    testTag = "nav_movies",
    showInMobileBottomBar = true,
  ),
  SERIES(
    route = StremoRoute.Series,
    label = "Series",
    shortLabel = "Series",
    selectedIcon = Icons.Rounded.Tv,
    unselectedIcon = Icons.Outlined.Tv,
    testTag = "nav_series",
    showInMobileBottomBar = true,
  ),
  DISCOVER(
    route = StremoRoute.Discover(),
    label = "Discover",
    shortLabel = "Discover",
    selectedIcon = Icons.Rounded.Explore,
    unselectedIcon = Icons.Outlined.Explore,
    testTag = "nav_discover",
    showInMobileBottomBar = true,
  ),
  MY_LIBRARY(
    route = StremoRoute.MyLibrary,
    label = "My Library",
    shortLabel = "Library",
    selectedIcon = Icons.Rounded.Bookmark,
    unselectedIcon = Icons.Outlined.BookmarkBorder,
    testTag = "nav_library",
    showInMobileBottomBar = true,
  ),
  PLUGINS(
    route = StremoRoute.Plugins,
    label = "Plugins",
    shortLabel = "Plugins",
    selectedIcon = Icons.Rounded.Extension,
    unselectedIcon = Icons.Outlined.Extension,
    testTag = "nav_plugins",
    showInMobileBottomBar = false,
  ),
  SETTINGS(
    route = StremoRoute.Settings,
    label = "Settings",
    shortLabel = "Settings",
    selectedIcon = Icons.Rounded.Settings,
    unselectedIcon = Icons.Outlined.Settings,
    testTag = "nav_settings",
    showInMobileBottomBar = false,
  );

  companion object {
    val mobileBottomDestinations: List<TopLevelSection> = entries.filter { it.showInMobileBottomBar }
  }
}
