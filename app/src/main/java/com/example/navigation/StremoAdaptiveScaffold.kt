package com.example.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.designsystem.components.StremoEmblem
import com.example.designsystem.components.StremoLogo
import com.example.designsystem.theme.StremoColors
import com.example.designsystem.theme.StremoTheme
import com.example.platform.LocalDeviceAdaptation

/**
 * Adaptive root navigation shell:
 * - Android TV / Google TV / Fire TV / Tablets / Landscape (available width >= 560.dp):
 *   Left Navigation Rail with full D-pad focus group & restoration.
 * - Mobile Portrait (or narrow split-screen < 560.dp):
 *   Bottom NavigationBar (5 core media sections) + Top Brand Bar with 1-tap Search, Plugins, and Settings.
 */
@Composable
fun StremoAdaptiveScaffold(
  currentSection: TopLevelSection?,
  isTopLevelScreen: Boolean,
  onSelectSection: (TopLevelSection) -> Unit,
  onOpenSearch: () -> Unit,
  railFocusRequesters: Map<TopLevelSection, FocusRequester>,
  isFullBleedPlayer: Boolean = false,
  content: @Composable (Modifier) -> Unit,
) {
  if (isFullBleedPlayer) {
    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
      content(Modifier.fillMaxSize())
    }
    return
  }

  val device = StremoTheme.device

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val availableWidth = maxWidth
    val showSideRail =
      device.isHardwareTv || (device.useSideNavigation && availableWidth >= 560.dp)

    if (showSideRail) {
      Row(
        modifier =
          Modifier.fillMaxSize()
            .background(StremoColors.AtmosphereBackgroundBrush)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
      ) {
        if (isTopLevelScreen) {
          StremoTvNavigationRail(
            currentSection = currentSection ?: TopLevelSection.HOME,
            isTvLayout = device.useTvTenFootSizing,
            isHardwareTv = device.isHardwareTv,
            availableWidth = availableWidth,
            railFocusRequesters = railFocusRequesters,
            onSelectSection = onSelectSection,
          )
        }
        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
          content(Modifier.fillMaxSize())
        }
      }
    } else {
      // Ensure portrait mobile never applies TV side-rail padding/sizing even when TV Preview is toggled.
      val portraitSafeDevice =
        remember(device) {
          if (device.isHardwareTv) device
          else device.copy(isLandscape = false)
        }
      CompositionLocalProvider(LocalDeviceAdaptation provides portraitSafeDevice) {
        Scaffold(
          modifier = Modifier.fillMaxSize().background(StremoColors.Obsidian),
          containerColor = StremoColors.Obsidian,
          contentWindowInsets = WindowInsets(0, 0, 0, 0),
          topBar = {
            if (isTopLevelScreen) {
              StremoMobileTopBar(
                currentSection = currentSection,
                showTvPreviewBadge = device.previewTvMode && !device.isHardwareTv,
                onSelectSection = onSelectSection,
                onOpenSearch = onOpenSearch,
              )
            }
          },
          bottomBar = {
            if (isTopLevelScreen) {
              StremoMobileBottomBar(
                currentSection = currentSection,
                onSelectSection = onSelectSection,
              )
            }
          },
        ) { innerPadding ->
          Box(
            modifier =
              Modifier.fillMaxSize()
                .background(StremoColors.AtmosphereBackgroundBrush)
                .padding(innerPadding),
          ) {
            content(Modifier.fillMaxSize())
          }
        }
      }
    }
  }
}

@Composable
private fun StremoTvNavigationRail(
  currentSection: TopLevelSection,
  isTvLayout: Boolean,
  isHardwareTv: Boolean,
  availableWidth: Dp,
  railFocusRequesters: Map<TopLevelSection, FocusRequester>,
  onSelectSection: (TopLevelSection) -> Unit,
) {
  var isRailFocused by remember { mutableStateOf(false) }
  val isWideForExpandedRail = isHardwareTv || availableWidth >= 720.dp
  val expanded = isRailFocused || (isTvLayout && isWideForExpandedRail)

  val railWidth by
    animateDpAsState(
      targetValue =
        when {
          isHardwareTv && isRailFocused -> 228.dp
          isHardwareTv -> 196.dp
          isTvLayout && availableWidth >= 840.dp && isRailFocused -> 224.dp
          isTvLayout && availableWidth >= 840.dp -> 196.dp
          isTvLayout && availableWidth >= 720.dp && isRailFocused -> 200.dp
          isTvLayout && availableWidth >= 720.dp -> 184.dp
          isRailFocused -> 188.dp
          else -> 76.dp
        },
      label = "railWidth",
    )

  val selectedRequester = railFocusRequesters[currentSection] ?: FocusRequester.Default

  Surface(
    color = StremoColors.MidnightNavy.copy(alpha = 0.96f),
    border = BorderStroke(1.dp, StremoColors.BorderSubtle.copy(alpha = 0.7f)),
    modifier =
      Modifier.width(railWidth)
        .fillMaxHeight()
        .testTag("tv_navigation_rail")
        .onFocusChanged { isRailFocused = it.hasFocus }
        .focusProperties {
          onEnter = {
            selectedRequester.requestFocus()
          }
        }
        .focusGroup(),
  ) {
    Column(
      modifier =
        Modifier.fillMaxSize()
          .padding(
            vertical = if (isHardwareTv || availableWidth >= 840.dp) 24.dp else 14.dp,
            horizontal = if (expanded) 12.dp else 10.dp,
          )
          .verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Box(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp),
        contentAlignment = if (expanded) Alignment.CenterStart else Alignment.Center,
      ) {
        if (expanded) {
          StremoLogo(showTagline = isHardwareTv || availableWidth >= 840.dp, compact = false)
        } else {
          StremoEmblem(size = 32.dp)
        }
      }

      Spacer(modifier = Modifier.height(4.dp))

      TopLevelSection.entries.forEach { section ->
        val selected = section == currentSection
        val requester = railFocusRequesters[section] ?: FocusRequester.Default
        val interactionSource = remember { MutableInteractionSource() }
        val itemFocused by interactionSource.collectIsFocusedAsState()

        val bgColor by
          animateColorAsState(
            targetValue =
              when {
                itemFocused -> StremoColors.Violet
                selected -> StremoColors.ElevatedNavy
                else -> Color.Transparent
              },
            label = "railItemBg",
          )

        val border =
          when {
            itemFocused -> BorderStroke(2.dp, StremoColors.ElectricBlue)
            selected -> BorderStroke(1.dp, StremoColors.VioletBright.copy(alpha = 0.6f))
            else -> null
          }

        Surface(
          onClick = { onSelectSection(section) },
          shape = RoundedCornerShape(14.dp),
          color = bgColor,
          border = border,
          interactionSource = interactionSource,
          modifier =
            Modifier.fillMaxWidth()
              .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
              .focusRequester(requester)
              .testTag(section.testTag),
        ) {
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .padding(horizontal = if (expanded) 12.dp else 8.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement =
              if (expanded) Arrangement.Start else Arrangement.Center,
          ) {
            Icon(
              imageVector = if (selected) section.selectedIcon else section.unselectedIcon,
              contentDescription = section.label,
              tint =
                when {
                  itemFocused -> StremoColors.TextPrimary
                  selected -> StremoColors.ElectricBlue
                  else -> StremoColors.TextSecondary
                },
              modifier = Modifier.size(22.dp),
            )
            if (expanded) {
              Spacer(modifier = Modifier.width(12.dp))
              Text(
                text = section.label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (selected || itemFocused) FontWeight.Bold else FontWeight.Medium,
                color =
                  if (selected || itemFocused) StremoColors.TextPrimary
                  else StremoColors.TextSecondary,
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

@Composable
private fun StremoMobileTopBar(
  currentSection: TopLevelSection?,
  showTvPreviewBadge: Boolean,
  onSelectSection: (TopLevelSection) -> Unit,
  onOpenSearch: () -> Unit,
) {
  Surface(
    color = StremoColors.Obsidian.copy(alpha = 0.94f),
    tonalElevation = 2.dp,
    modifier = Modifier.fillMaxWidth().testTag("mobile_top_bar"),
  ) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .windowInsetsPadding(WindowInsets.statusBars)
          .padding(horizontal = 16.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        StremoLogo(
          showTagline = true,
          compact = false,
          modifier = Modifier.weight(1f, fill = false),
        )
        if (showTvPreviewBadge) {
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = StremoColors.VioletDeep.copy(alpha = 0.75f),
            border = BorderStroke(1.dp, StremoColors.ElectricBlue.copy(alpha = 0.65f)),
            modifier = Modifier.testTag("tv_preview_badge"),
          ) {
            Text(
              text = "TV",
              style = MaterialTheme.typography.labelSmall,
              color = StremoColors.ElectricBlue,
              maxLines = 1,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            )
          }
        }
      }

      Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(
          onClick = onOpenSearch,
          modifier = Modifier.testTag("top_search_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = "Search catalog",
            tint = StremoColors.TextPrimary,
            modifier = Modifier.size(22.dp),
          )
        }

        IconButton(
          onClick = { onSelectSection(TopLevelSection.PLUGINS) },
          modifier = Modifier.testTag(TopLevelSection.PLUGINS.testTag),
        ) {
          val isPlugins = currentSection == TopLevelSection.PLUGINS
          Icon(
            imageVector =
              if (isPlugins) TopLevelSection.PLUGINS.selectedIcon
              else TopLevelSection.PLUGINS.unselectedIcon,
            contentDescription = TopLevelSection.PLUGINS.label,
            tint = if (isPlugins) StremoColors.ElectricBlue else StremoColors.TextSecondary,
            modifier = Modifier.size(22.dp),
          )
        }

        IconButton(
          onClick = { onSelectSection(TopLevelSection.SETTINGS) },
          modifier = Modifier.testTag(TopLevelSection.SETTINGS.testTag),
        ) {
          val isSettings = currentSection == TopLevelSection.SETTINGS
          Icon(
            imageVector =
              if (isSettings) TopLevelSection.SETTINGS.selectedIcon
              else TopLevelSection.SETTINGS.unselectedIcon,
            contentDescription = TopLevelSection.SETTINGS.label,
            tint = if (isSettings) StremoColors.ElectricBlue else StremoColors.TextSecondary,
            modifier = Modifier.size(22.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun StremoMobileBottomBar(
  currentSection: TopLevelSection?,
  onSelectSection: (TopLevelSection) -> Unit,
) {
  NavigationBar(
    containerColor = StremoColors.MidnightNavy,
    contentColor = StremoColors.TextPrimary,
    tonalElevation = 6.dp,
    windowInsets = NavigationBarDefaults.windowInsets,
    modifier = Modifier.testTag("mobile_bottom_bar"),
  ) {
    TopLevelSection.mobileBottomDestinations.forEach { section ->
      val selected = section == currentSection
      NavigationBarItem(
        selected = selected,
        onClick = { onSelectSection(section) },
        icon = {
          Icon(
            imageVector = if (selected) section.selectedIcon else section.unselectedIcon,
            contentDescription = section.label,
          )
        },
        label = {
          Text(
            text = section.shortLabel,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        },
        colors =
          NavigationBarItemDefaults.colors(
            selectedIconColor = StremoColors.ElectricBlue,
            selectedTextColor = StremoColors.TextPrimary,
            indicatorColor = StremoColors.VioletDeep.copy(alpha = 0.65f),
            unselectedIconColor = StremoColors.TextMuted,
            unselectedTextColor = StremoColors.TextMuted,
          ),
        modifier = Modifier.testTag(section.testTag),
      )
    }
  }
}
