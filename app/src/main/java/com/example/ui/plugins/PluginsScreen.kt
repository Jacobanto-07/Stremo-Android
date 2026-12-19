package com.example.ui.plugins

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.designsystem.components.SectionHeader
import com.example.designsystem.components.StatusPill
import com.example.designsystem.components.StremoActionButton
import com.example.designsystem.components.StremoFocusCard
import com.example.designsystem.theme.StremoColors
import com.example.designsystem.theme.StremoTheme
import com.example.domain.model.PluginCategory
import com.example.domain.model.PluginFilterTab

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PluginsScreen(
  onOpenPluginDetail: (String) -> Unit,
  viewModel: PluginsViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val device = StremoTheme.device
  val horizontalPadding = device.horizontalSafePadding
  var showAddRepoDialog by rememberSaveable { mutableStateOf(false) }

  if (state.isLoading) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      CircularProgressIndicator(color = StremoColors.ElectricBlue)
    }
    return
  }

  if (showAddRepoDialog) {
    AddRepositoryUrlDialog(
      isSubmitting = state.isAddingRepository,
      errorMessage = state.addRepoError,
      onDismiss = {
        viewModel.clearAddRepositoryError()
        showAddRepoDialog = false
      },
      onConfirmAdd = { rawUrl ->
        viewModel.addRepositoryByUrl(rawUrl) {
          showAddRepoDialog = false
        }
      },
    )
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize().focusGroup().focusRestorer().testTag("plugins_screen_list"),
    contentPadding =
      PaddingValues(
        start = horizontalPadding,
        end = horizontalPadding,
        top = if (device.useTvTenFootSizing) device.verticalSafePadding else 14.dp,
        bottom = 28.dp,
      ),
    verticalArrangement = Arrangement.spacedBy(20.dp),
  ) {
    item(key = "plugins_header") {
      Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SectionHeader(
          title = "Plugin Ecosystem",
          subtitle = "Authorized STREMO JSON manifests • Schema-verified provider manager",
        )

        // Metrics Summary Row
        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          PluginMetricTile(
            label = "Repositories",
            value = state.repositories.size.toString(),
            accent = StremoColors.ElectricBlue,
          )
          PluginMetricTile(
            label = "Installed",
            value = state.installedCount.toString(),
            accent = StremoColors.VioletBright,
          )
          PluginMetricTile(
            label = "Active",
            value = state.activeCount.toString(),
            accent = StremoColors.StatusActive,
          )
          PluginMetricTile(
            label = "Updates",
            value = state.updatesCount.toString(),
            accent =
              if (state.updatesCount > 0) StremoColors.StatusWarning else StremoColors.TextSecondary,
          )
        }

        // Security & Architecture Notice
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = StremoColors.SurfaceNavy,
          border = BorderStroke(1.dp, StremoColors.ElectricBlue.copy(alpha = 0.35f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Rounded.VerifiedUser,
              contentDescription = null,
              tint = StremoColors.ElectricBlue,
              modifier = Modifier.size(22.dp),
            )
            Text(
              text =
                "Declarative JSON manifests only — untrusted binaries are blocked and only authorized streaming providers supply dynamic catalogs, metadata, and Media3 playback sources.",
              style = MaterialTheme.typography.bodySmall,
              color = StremoColors.TextSecondary,
            )
          }
        }

        // Playback Sources Readiness Banner
        val configuredStreamProviders =
          state.allPlugins.count {
            com.example.domain.model.classifyPluginCapability(it) ==
              com.example.domain.model.ProviderPlaybackCapability.CONFIGURED_PROVIDER
          }
        val media3Adapter =
          state.allPlugins.firstOrNull { it.id == "plugin_media3_source_adapter" }
        Surface(
          shape = RoundedCornerShape(16.dp),
          color =
            if (configuredStreamProviders > 0) StremoColors.StatusActiveContainer
            else StremoColors.StatusWarningContainer,
          border =
            BorderStroke(
              1.dp,
              if (configuredStreamProviders > 0) StremoColors.StatusActive.copy(alpha = 0.45f)
              else StremoColors.StatusWarning.copy(alpha = 0.45f),
            ),
          modifier = Modifier.fillMaxWidth().testTag("plugins_playback_readiness_card"),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text(
              text =
                if (configuredStreamProviders > 0) {
                  "$configuredStreamProviders Authorized Stream Provider${if (configuredStreamProviders == 1) "" else "s"} Configured"
                } else {
                  "0 Playable Stream Endpoints Configured"
                },
              style = MaterialTheme.typography.titleSmall,
              color =
                if (configuredStreamProviders > 0) StremoColors.StatusActive
                else StremoColors.StatusWarning,
            )
            Text(
              text =
                if (configuredStreamProviders > 0) {
                  "Configured providers will be queried for HLS/DASH/MP4 playback sources. TMDB and Showcase Catalog supply metadata only."
                } else {
                  "Built-in plugins supply TMDB metadata, showcase entries, and availability checks only — no fake streams are bundled. Configure an authorized HTTPS endpoint and optional credentials to enable playback."
                },
              style = MaterialTheme.typography.bodySmall,
              color = StremoColors.TextPrimary,
            )
            if (media3Adapter != null) {
              StremoActionButton(
                onClick = { onOpenPluginDetail(media3Adapter.id) },
                isPrimary = configuredStreamProviders == 0,
                modifier = Modifier.testTag("configure_media3_provider_button"),
              ) {
                Text(
                  text =
                    if (configuredStreamProviders > 0) "Manage Media3 Provider Setup"
                    else "Configure Authorized Provider",
                  style = MaterialTheme.typography.labelLarge,
                  color = StremoColors.TextPrimary,
                  modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                )
              }
            }
          }
        }

        // Global Repository Actions
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.fillMaxWidth().focusGroup().focusRestorer(),
        ) {
          StremoActionButton(
            onClick = { viewModel.discoverAndRefreshAll() },
            isPrimary = true,
            enabled = !state.isSyncing,
            modifier = Modifier.testTag("discover_refresh_button"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              if (state.isSyncing) {
                CircularProgressIndicator(
                  modifier = Modifier.size(16.dp),
                  strokeWidth = 2.dp,
                  color = StremoColors.TextPrimary,
                )
              } else {
                Icon(
                  imageVector = Icons.Rounded.Sync,
                  contentDescription = null,
                  tint = StremoColors.TextPrimary,
                  modifier = Modifier.size(18.dp),
                )
              }
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = if (state.isSyncing) "Syncing Manifests…" else "Discover & Refresh",
                style = MaterialTheme.typography.labelLarge,
                color = StremoColors.TextPrimary,
              )
            }
          }

          StremoActionButton(
            onClick = { viewModel.syncAllProviderCatalogs() },
            isPrimary = false,
            enabled = !state.isSyncing,
            modifier = Modifier.testTag("sync_all_providers_button"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Rounded.Sync,
                contentDescription = null,
                tint = StremoColors.VioletBright,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "Sync Provider Catalogs",
                style = MaterialTheme.typography.labelLarge,
                color = StremoColors.TextPrimary,
              )
            }
          }

          StremoActionButton(
            onClick = {
              viewModel.clearAddRepositoryError()
              showAddRepoDialog = true
            },
            isPrimary = false,
            modifier = Modifier.testTag("add_repository_button"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Rounded.AddLink,
                contentDescription = null,
                tint = StremoColors.ElectricBlue,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "Add Repository URL",
                style = MaterialTheme.typography.labelLarge,
                color = StremoColors.ElectricBlue,
              )
            }
          }
        }

        // Action Feedback Banner
        AnimatedVisibility(visible = state.actionBanner != null) {
          state.actionBanner?.let { banner ->
            Surface(
              shape = RoundedCornerShape(14.dp),
              color =
                if (banner.isError) StremoColors.StatusErrorContainer
                else StremoColors.StatusActiveContainer,
              border =
                BorderStroke(
                  1.dp,
                  if (banner.isError) StremoColors.StatusError.copy(alpha = 0.6f)
                  else StremoColors.StatusActive.copy(alpha = 0.5f),
                ),
              modifier = Modifier.fillMaxWidth().testTag("plugins_action_banner"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(
                  imageVector =
                    if (banner.isError) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                  contentDescription = null,
                  tint = if (banner.isError) StremoColors.StatusError else StremoColors.StatusActive,
                  modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = banner.title,
                    style = MaterialTheme.typography.labelLarge,
                    color = StremoColors.TextPrimary,
                  )
                  Text(
                    text = banner.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = StremoColors.TextSecondary,
                  )
                }
                IconButton(onClick = { viewModel.dismissBanner() }) {
                  Icon(
                    imageVector = Icons.Rounded.Clear,
                    contentDescription = "Dismiss notification",
                    tint = StremoColors.TextSecondary,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
            }
          }
        }
      }
    }

    // Repositories Section
    item(key = "repositories_section") {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
          text = "Manifest Repositories (${state.repositories.size})",
          style = MaterialTheme.typography.titleLarge,
          color = StremoColors.TextPrimary,
        )
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          state.repositories.forEach { repo ->
            RepositoryManagementCard(
              repository = repo,
              connectivityResult = state.latestConnectivityByRepo[repo.id],
              isSyncing = state.isSyncing,
              onTestConnectivity = { viewModel.testRepositoryConnectivity(repo.id) },
              onRefresh = { viewModel.refreshRepository(repo.id) },
              onRemove = { viewModel.removeRepository(repo.id) },
              onToggleAutoDiscovery = { enabled ->
                viewModel.toggleRepositoryAutoDiscovery(repo.id, enabled)
              },
            )
          }
        }
      }
    }

    // Browse, Search & Filters
    item(key = "plugin_filters") {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
          text = "Browse Providers (${state.plugins.size})",
          style = MaterialTheme.typography.titleLarge,
          color = StremoColors.TextPrimary,
        )

        OutlinedTextField(
          value = state.searchQuery,
          onValueChange = { viewModel.updateSearchQuery(it) },
          placeholder = { Text("Search plugins, authors, capabilities…") },
          leadingIcon = {
            Icon(
              imageVector = Icons.Rounded.Search,
              contentDescription = null,
              tint = StremoColors.ElectricBlue,
            )
          },
          trailingIcon = {
            if (state.searchQuery.isNotEmpty()) {
              IconButton(
                onClick = { viewModel.updateSearchQuery("") },
                modifier = Modifier.testTag("clear_plugin_search"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Clear,
                  contentDescription = "Clear search",
                  tint = StremoColors.TextSecondary,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          },
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedContainerColor = StremoColors.SurfaceNavy,
              unfocusedContainerColor = StremoColors.SurfaceNavy,
              focusedBorderColor = StremoColors.ElectricBlue,
              unfocusedBorderColor = StremoColors.BorderSubtle,
              focusedTextColor = StremoColors.TextPrimary,
              unfocusedTextColor = StremoColors.TextPrimary,
              focusedPlaceholderColor = StremoColors.TextMuted,
              unfocusedPlaceholderColor = StremoColors.TextMuted,
            ),
          modifier = Modifier.fillMaxWidth().testTag("plugin_search_input"),
        )

        LazyRow(
          modifier = Modifier.fillMaxWidth().focusGroup().focusRestorer(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(PluginFilterTab.entries, key = { it.name }) { tab ->
            val label =
              if (tab == PluginFilterTab.UPDATES && state.updatesCount > 0) {
                "${tab.label} (${state.updatesCount})"
              } else {
                tab.label
              }
            FilterPillChip(
              label = label,
              selected = state.selectedFilterTab == tab,
              onClick = { viewModel.selectFilterTab(tab) },
              modifier = Modifier.testTag("plugin_filter_${tab.name.lowercase()}"),
            )
          }
        }

        LazyRow(
          modifier = Modifier.fillMaxWidth().focusGroup().focusRestorer(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          item(key = "cat_all") {
            FilterPillChip(
              label = "All Categories",
              selected = state.selectedCategory == null,
              onClick = { viewModel.selectCategory(null) },
              modifier = Modifier.testTag("plugin_category_all"),
            )
          }
          items(PluginCategory.entries, key = { it.name }) { category ->
            FilterPillChip(
              label = category.displayName,
              selected = state.selectedCategory == category,
              onClick = { viewModel.selectCategory(category) },
              modifier = Modifier.testTag("plugin_category_${category.name.lowercase()}"),
            )
          }
        }
      }
    }

    if (state.plugins.isEmpty()) {
      item(key = "plugins_empty") {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = StremoColors.SurfaceNavy,
          border = BorderStroke(1.dp, StremoColors.BorderSubtle),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Extension,
              contentDescription = null,
              tint = StremoColors.TextMuted,
              modifier = Modifier.size(32.dp),
            )
            Text(
              text = "No matching plugins",
              style = MaterialTheme.typography.titleMedium,
              color = StremoColors.TextPrimary,
            )
            Text(
              text = "Try clearing your search filter or refreshing your repositories.",
              style = MaterialTheme.typography.bodySmall,
              color = StremoColors.TextSecondary,
            )
          }
        }
      }
    } else {
      items(state.plugins, key = { it.id }) { plugin ->
        ProviderPluginCard(
          plugin = plugin,
          onOpenDetail = { onOpenPluginDetail(plugin.id) },
          onInstall = { viewModel.installPlugin(plugin.id) },
          onUpdate = { viewModel.updatePlugin(plugin.id) },
          onUninstall = { viewModel.uninstallPlugin(plugin.id) },
          onToggleEnabled = { viewModel.toggleEnabled(plugin.id) },
          onTestAvailability = { viewModel.testPluginAvailability(plugin.id) },
        )
      }
    }

    // Error Reports & Diagnostics Section
    if (state.errorReports.isNotEmpty()) {
      item(key = "error_reports_section") {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = StremoColors.SurfaceNavy,
          border = BorderStroke(1.dp, StremoColors.StatusError.copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth().testTag("plugin_error_logs_section"),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "Diagnostic Error Log (${state.errorReports.size})",
                style = MaterialTheme.typography.titleMedium,
                color = StremoColors.TextPrimary,
              )
              StremoActionButton(
                onClick = { viewModel.clearErrorLogs(null) },
                isPrimary = false,
                modifier = Modifier.testTag("clear_all_error_logs_button"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Icon(
                    imageVector = Icons.Rounded.DeleteSweep,
                    contentDescription = null,
                    tint = StremoColors.StatusError,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(
                    text = "Clear Log",
                    style = MaterialTheme.typography.labelMedium,
                    color = StremoColors.StatusError,
                  )
                }
              }
            }

            state.errorReports.take(5).forEach { report ->
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = StremoColors.MidnightNavy,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(10.dp),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalAlignment = Alignment.Top,
                ) {
                  StatusPill(
                    text = report.severity.label,
                    color = StremoColors.StatusError,
                    containerColor = StremoColors.StatusErrorContainer,
                  )
                  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                      text = report.source,
                      style = MaterialTheme.typography.labelMedium,
                      color = StremoColors.TextPrimary,
                    )
                    Text(
                      text = report.message,
                      style = MaterialTheme.typography.bodySmall,
                      color = StremoColors.TextSecondary,
                    )
                  }
                }
              }
            }
          }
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
  modifier: Modifier = Modifier,
) {
  StremoFocusCard(
    onClick = onClick,
    shape = RoundedCornerShape(999.dp),
    containerColor = if (selected) StremoColors.VioletDeep else StremoColors.SurfaceNavy,
    focusedContainerColor = if (selected) StremoColors.Violet else StremoColors.ElevatedNavy,
    unfocusedBorderColor = if (selected) StremoColors.ElectricBlue else StremoColors.BorderSubtle,
    modifier = modifier,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelLarge,
      color = if (selected) StremoColors.TextPrimary else StremoColors.TextSecondary,
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
    )
  }
}
