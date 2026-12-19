package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.designsystem.theme.StremoTheme
import com.example.navigation.StremoAdaptiveScaffold
import com.example.navigation.StremoRoute
import com.example.navigation.TopLevelSection
import com.example.platform.rememberDeviceAdaptation
import com.example.ui.catalog.CatalogGridScreen
import com.example.ui.catalog.CatalogScreenMode
import com.example.ui.catalog.DiscoverScreen
import com.example.ui.catalog.MediaDetailScreen
import com.example.ui.home.HomeScreen
import com.example.ui.player.PlayerScreen
import com.example.ui.plugins.PluginDetailScreen
import com.example.ui.plugins.PluginsScreen
import com.example.provider.ProviderIntegrationManager
import com.example.ui.settings.SettingsScreen
import com.example.ui.settings.SettingsViewModel
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
  @Inject lateinit var providerIntegrationManager: ProviderIntegrationManager

  @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      val windowSizeClass = calculateWindowSizeClass(this)
      val settingsViewModel: SettingsViewModel = hiltViewModel()
      val settings by settingsViewModel.settingsState.collectAsStateWithLifecycle()
      val deviceAdaptation =
        rememberDeviceAdaptation(
          windowSizeClass = windowSizeClass,
          previewTvMode = settings.previewTvMode,
        )

      LaunchedEffect(Unit) {
        runCatching {
          providerIntegrationManager.runAutomaticUpdatesIfNeeded()
        }
      }

      StremoTheme(deviceAdaptation = deviceAdaptation) {
        StremoAppRoot()
      }
    }
  }
}

@Composable
private fun StremoAppRoot() {
  val navController = rememberNavController()
  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentDestination = backStackEntry?.destination

  val railFocusRequesters = remember {
    TopLevelSection.entries.associateWith { FocusRequester() }
  }

  val currentSection: TopLevelSection? =
    when {
      currentDestination?.hasRoute<StremoRoute.Home>() == true -> TopLevelSection.HOME
      currentDestination?.hasRoute<StremoRoute.Movies>() == true -> TopLevelSection.MOVIES
      currentDestination?.hasRoute<StremoRoute.Series>() == true -> TopLevelSection.SERIES
      currentDestination?.hasRoute<StremoRoute.Discover>() == true -> TopLevelSection.DISCOVER
      currentDestination?.hasRoute<StremoRoute.MyLibrary>() == true -> TopLevelSection.MY_LIBRARY
      currentDestination?.hasRoute<StremoRoute.Plugins>() == true -> TopLevelSection.PLUGINS
      currentDestination?.hasRoute<StremoRoute.Settings>() == true -> TopLevelSection.SETTINGS
      else -> null
    }

  val isTopLevelScreen = currentSection != null
  val isPlayerScreen = currentDestination?.hasRoute<StremoRoute.Player>() == true

  val navigateTopLevel: (TopLevelSection) -> Unit = { section ->
    navController.navigate(section.route) {
      popUpTo(navController.graph.findStartDestination().id) {
        saveState = true
      }
      launchSingleTop = true
      restoreState = true
    }
  }

  val launchPlayer: (String, Int?, Int?, Boolean, String?, String?) -> Unit =
    { mediaId, seasonNumber, episodeNumber, resumeFromSaved, streamUrl, subtitleUrl ->
      runCatching {
        navController.navigate(
          StremoRoute.Player(
            mediaId = mediaId,
            seasonNumber = seasonNumber,
            episodeNumber = episodeNumber,
            streamUrl = streamUrl,
            subtitleUrl = subtitleUrl,
            resumeFromSaved = resumeFromSaved,
          )
        )
      }
    }

  StremoAdaptiveScaffold(
    currentSection = currentSection,
    isTopLevelScreen = isTopLevelScreen,
    onSelectSection = navigateTopLevel,
    onOpenSearch = { navigateTopLevel(TopLevelSection.DISCOVER) },
    railFocusRequesters = railFocusRequesters,
    isFullBleedPlayer = isPlayerScreen,
  ) { modifier ->
    NavHost(
      navController = navController,
      startDestination = StremoRoute.Home,
      modifier = modifier,
      enterTransition = { fadeIn(animationSpec = tween(220)) },
      exitTransition = { fadeOut(animationSpec = tween(180)) },
      popEnterTransition = { fadeIn(animationSpec = tween(220)) },
      popExitTransition = { fadeOut(animationSpec = tween(180)) },
    ) {
      composable<StremoRoute.Home> {
        HomeScreen(
          onOpenSearch = { navigateTopLevel(TopLevelSection.DISCOVER) },
          onOpenMediaDetail = { id -> navController.navigate(StremoRoute.MediaDetail(id)) },
          onResumeMedia = { id, season, ep -> launchPlayer(id, season, ep, true, null, null) },
          onOpenMoviesSection = { navigateTopLevel(TopLevelSection.MOVIES) },
          onOpenSeriesSection = { navigateTopLevel(TopLevelSection.SERIES) },
        )
      }

      composable<StremoRoute.Movies> {
        CatalogGridScreen(
          mode = CatalogScreenMode.MOVIES,
          onOpenMediaDetail = { id -> navController.navigate(StremoRoute.MediaDetail(id)) },
        )
      }

      composable<StremoRoute.Series> {
        CatalogGridScreen(
          mode = CatalogScreenMode.SERIES,
          onOpenMediaDetail = { id -> navController.navigate(StremoRoute.MediaDetail(id)) },
        )
      }

      composable<StremoRoute.Discover> { entry ->
        val route = entry.toRoute<StremoRoute.Discover>()
        DiscoverScreen(
          initialQuery = route.initialQuery,
          onOpenMediaDetail = { id -> navController.navigate(StremoRoute.MediaDetail(id)) },
        )
      }

      composable<StremoRoute.MyLibrary> {
        CatalogGridScreen(
          mode = CatalogScreenMode.LIBRARY,
          onOpenMediaDetail = { id -> navController.navigate(StremoRoute.MediaDetail(id)) },
          onExploreDiscover = { navigateTopLevel(TopLevelSection.DISCOVER) },
        )
      }

      composable<StremoRoute.Plugins> {
        PluginsScreen(
          onOpenPluginDetail = { id -> navController.navigate(StremoRoute.PluginDetail(id)) },
        )
      }

      composable<StremoRoute.Settings> {
        SettingsScreen()
      }

      composable<StremoRoute.MediaDetail> { entry ->
        val route = entry.toRoute<StremoRoute.MediaDetail>()
        MediaDetailScreen(
          mediaId = route.mediaId,
          onNavigateBack = { navController.popBackStack() },
          onPlayMedia = { id, s, e, resume -> launchPlayer(id, s, e, resume, null, null) },
          onPlaySource = { id, s, e, streamUrl, subtitleUrl, resume ->
            launchPlayer(id, s, e, resume, streamUrl, subtitleUrl)
          },
          onOpenPlugins = { navigateTopLevel(TopLevelSection.PLUGINS) },
        )
      }

      composable<StremoRoute.PluginDetail> { entry ->
        val route = entry.toRoute<StremoRoute.PluginDetail>()
        PluginDetailScreen(
          pluginId = route.pluginId,
          onNavigateBack = { navController.popBackStack() },
        )
      }

      composable<StremoRoute.Player> { entry ->
        val route = entry.toRoute<StremoRoute.Player>()
        PlayerScreen(
          mediaId = route.mediaId,
          seasonNumber = route.seasonNumber,
          episodeNumber = route.episodeNumber,
          initialStreamUrl = route.streamUrl,
          initialSubtitleUrl = route.subtitleUrl,
          resumeFromSaved = route.resumeFromSaved,
          onNavigateBack = { navController.popBackStack() },
          onOpenPlugins = {
            navController.popBackStack()
            navigateTopLevel(TopLevelSection.PLUGINS)
          },
        )
      }
    }
  }
}
