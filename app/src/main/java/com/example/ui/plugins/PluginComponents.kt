package com.example.ui.plugins

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SettingsApplications
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.designsystem.components.StatusPill
import com.example.designsystem.components.StremoActionButton
import com.example.designsystem.components.StremoFocusCard
import com.example.designsystem.theme.StremoColors
import com.example.domain.model.Plugin
import com.example.domain.model.PluginCategory
import com.example.domain.model.PluginInstallState
import com.example.domain.model.PluginRepository
import com.example.domain.model.PluginStatus
import com.example.domain.model.RepositoryConnectivityResult
import com.example.domain.model.RepositorySyncStatus

@Composable
fun PluginLogoBadge(
  plugin: Plugin,
  size: Dp = 48.dp,
  modifier: Modifier = Modifier,
) {
  val accentColor =
    remember(plugin.accentColorHex, plugin.category) {
      parseAccentHex(plugin.accentColorHex)
        ?: when (plugin.category) {
          PluginCategory.CATALOG_PROVIDER -> StremoColors.ElectricBlue
          PluginCategory.METADATA -> StremoColors.VioletBright
          PluginCategory.SUBTITLES -> StremoColors.StatusActive
          PluginCategory.STREAM_SOURCE -> StremoColors.StatusWarning
          PluginCategory.UTILITY -> StremoColors.CyanGlow
        }
    }
  val categoryIcon =
    when (plugin.category) {
      PluginCategory.CATALOG_PROVIDER -> Icons.Rounded.MovieFilter
      PluginCategory.METADATA -> Icons.Rounded.VerifiedUser
      PluginCategory.SUBTITLES -> Icons.Rounded.Subtitles
      PluginCategory.STREAM_SOURCE -> Icons.Rounded.Hub
      PluginCategory.UTILITY -> Icons.Rounded.SettingsApplications
    }

  Surface(
    shape = RoundedCornerShape(14.dp),
    color = StremoColors.MidnightNavy,
    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)),
    modifier = modifier.size(size),
  ) {
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(
            Brush.linearGradient(
              colors = listOf(accentColor.copy(alpha = 0.25f), StremoColors.ElevatedNavy),
            )
          ),
      contentAlignment = Alignment.Center,
    ) {
      if (!plugin.logoUrl.isNullOrBlank()) {
        AsyncImage(
          model = plugin.logoUrl,
          contentDescription = "${plugin.name} logo",
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(13.dp)),
        )
      } else {
        Icon(
          imageVector = categoryIcon,
          contentDescription = "${plugin.name} emblem",
          tint = accentColor,
          modifier = Modifier.size(size * 0.52f),
        )
      }
    }
  }
}

private fun parseAccentHex(hex: String?): Color? {
  if (hex.isNullOrBlank()) return null
  val cleaned = hex.trim().removePrefix("#")
  return runCatching {
    val value = cleaned.toLong(16)
    when (cleaned.length) {
      6 -> Color(0xFF000000L or value)
      8 -> Color(value)
      else -> null
    }
  }.getOrNull()
}

@Composable
fun PluginMetricTile(
  label: String,
  value: String,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = StremoColors.SurfaceNavy,
    border = BorderStroke(1.dp, StremoColors.BorderSubtle),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = value,
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        color = accent,
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = StremoColors.TextSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RepositoryManagementCard(
  repository: PluginRepository,
  connectivityResult: RepositoryConnectivityResult?,
  isSyncing: Boolean,
  onTestConnectivity: () -> Unit,
  onRefresh: () -> Unit,
  onRemove: () -> Unit,
  onToggleAutoDiscovery: (Boolean) -> Unit = {},
) {
  val syncColor =
    when (repository.syncStatus) {
      RepositorySyncStatus.SYNCED,
      RepositorySyncStatus.SCHEMA_READY -> StremoColors.StatusActive
      RepositorySyncStatus.SYNCING,
      RepositorySyncStatus.SYNC_DEFERRED -> StremoColors.ElectricBlue
      RepositorySyncStatus.OFFLINE -> StremoColors.StatusWarning
      RepositorySyncStatus.VALIDATION_ERROR -> StremoColors.StatusError
    }

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = StremoColors.SurfaceNavy,
    border =
      BorderStroke(
        1.dp,
        if (repository.lastErrorMessage != null) StremoColors.StatusError.copy(alpha = 0.6f)
        else if (repository.isOfficialStremo) StremoColors.VioletBright.copy(alpha = 0.5f)
        else StremoColors.BorderSubtle,
      ),
    modifier = Modifier.fillMaxWidth().testTag("repository_card_${repository.id}"),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Rounded.Hub,
          contentDescription = null,
          tint = StremoColors.ElectricBlue,
          modifier = Modifier.size(22.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = repository.name,
            style = MaterialTheme.typography.titleMedium,
            color = StremoColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "${repository.owner} • ${repository.pluginCount} plugins • Schema v${repository.schemaVersion}",
            style = MaterialTheme.typography.labelSmall,
            color = StremoColors.TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        StatusPill(
          text = repository.trustTier.label,
          color =
            if (repository.isOfficialStremo) StremoColors.ElectricBlue else StremoColors.VioletBright,
          containerColor = StremoColors.ElevatedNavy,
        )
      }

      Text(
        text = repository.description,
        style = MaterialTheme.typography.bodySmall,
        color = StremoColors.TextSecondary,
      )

      Text(
        text = repository.manifestUrl,
        style = MaterialTheme.typography.labelSmall,
        color = StremoColors.TextMuted,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        val latencySuffix = repository.lastLatencyMs?.let { " • ${it}ms" }.orEmpty()
        StatusPill(
          text = "${repository.syncStatus.label}$latencySuffix",
          color = syncColor,
          containerColor = StremoColors.MidnightNavy,
        )
        if (repository.isAutoDiscoveryEnabled) {
          StatusPill(
            text = "Auto-Update On",
            color = StremoColors.ElectricBlue,
            containerColor = StremoColors.MidnightNavy,
          )
        } else {
          StatusPill(
            text = "Manual Update",
            color = StremoColors.TextMuted,
            containerColor = StremoColors.MidnightNavy,
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
          Text(
            text = "Automatic Repository Updates",
            style = MaterialTheme.typography.labelLarge,
            color = StremoColors.TextPrimary,
          )
          Text(
            text = "Automatically refresh manifests and check updates on launch.",
            style = MaterialTheme.typography.labelSmall,
            color = StremoColors.TextMuted,
          )
        }
        Switch(
          checked = repository.isAutoDiscoveryEnabled,
          onCheckedChange = onToggleAutoDiscovery,
          colors =
            SwitchDefaults.colors(
              checkedThumbColor = StremoColors.Obsidian,
              checkedTrackColor = StremoColors.ElectricBlue,
              uncheckedThumbColor = StremoColors.TextSecondary,
              uncheckedTrackColor = StremoColors.ElevatedNavy,
            ),
          modifier = Modifier.testTag("repo_auto_update_${repository.id}"),
        )
      }

      val diagMessage = connectivityResult?.message ?: repository.lastErrorMessage
      if (!diagMessage.isNullOrBlank()) {
        val isErr = repository.lastErrorMessage != null || (connectivityResult != null && !connectivityResult.isManifestValid)
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = if (isErr) StremoColors.StatusErrorContainer else StremoColors.StatusActiveContainer,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = if (isErr) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
              contentDescription = null,
              tint = if (isErr) StremoColors.StatusError else StremoColors.StatusActive,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = diagMessage,
              style = MaterialTheme.typography.labelSmall,
              color = if (isErr) StremoColors.StatusError else StremoColors.StatusActive,
            )
          }
        }
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        StremoActionButton(
          onClick = onTestConnectivity,
          isPrimary = false,
          enabled = !isSyncing,
          modifier = Modifier.testTag("test_repo_${repository.id}"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Rounded.NetworkCheck,
              contentDescription = null,
              tint = StremoColors.ElectricBlue,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = "Test Connectivity",
              style = MaterialTheme.typography.labelMedium,
              color = StremoColors.TextPrimary,
            )
          }
        }

        StremoActionButton(
          onClick = onRefresh,
          isPrimary = false,
          enabled = !isSyncing,
          modifier = Modifier.testTag("refresh_repo_${repository.id}"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Rounded.Refresh,
              contentDescription = null,
              tint = StremoColors.VioletBright,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = "Refresh",
              style = MaterialTheme.typography.labelMedium,
              color = StremoColors.TextPrimary,
            )
          }
        }

        if (!repository.isOfficialStremo) {
          StremoActionButton(
            onClick = onRemove,
            isPrimary = false,
            enabled = !isSyncing,
            modifier = Modifier.testTag("remove_repo_${repository.id}"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = null,
                tint = StremoColors.StatusError,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "Remove",
                style = MaterialTheme.typography.labelMedium,
                color = StremoColors.StatusError,
              )
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProviderPluginCard(
  plugin: Plugin,
  onOpenDetail: () -> Unit,
  onInstall: () -> Unit,
  onUpdate: () -> Unit,
  onUninstall: () -> Unit,
  onToggleEnabled: () -> Unit,
  onTestAvailability: () -> Unit,
) {
  val (statusColor, statusBg) =
    when (plugin.status) {
      PluginStatus.ACTIVE -> StremoColors.StatusActive to StremoColors.StatusActiveContainer
      PluginStatus.AVAILABLE -> StremoColors.ElectricBlue to StremoColors.ElevatedNavy
      PluginStatus.UPDATE_AVAILABLE -> StremoColors.StatusWarning to StremoColors.StatusWarningContainer
      PluginStatus.PHASE_LOCKED -> StremoColors.VioletBright to StremoColors.ElevatedNavy
      PluginStatus.DISABLED -> StremoColors.TextMuted to StremoColors.SurfaceNavy
      PluginStatus.ERROR -> StremoColors.StatusError to StremoColors.StatusErrorContainer
    }

  StremoFocusCard(
    onClick = onOpenDetail,
    shape = RoundedCornerShape(18.dp),
    containerColor = StremoColors.SurfaceNavy,
    focusedContainerColor = StremoColors.ElevatedNavy,
    focusScale = 1.015f,
    modifier = Modifier.fillMaxWidth().testTag("plugin_card_${plugin.id}"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
      ) {
        PluginLogoBadge(plugin = plugin, size = 48.dp)

        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
          Text(
            text = plugin.name,
            style = MaterialTheme.typography.titleMedium,
            color = StremoColors.TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
          val versionLine =
            if (plugin.hasUpdate && plugin.availableVersion != null) {
              "${plugin.author} • ${plugin.version.formatted} → ${plugin.availableVersion.formatted}"
            } else {
              "${plugin.author} • ${plugin.version.formatted} • ${plugin.category.displayName}"
            }
          Text(
            text = versionLine,
            style = MaterialTheme.typography.labelSmall,
            color = if (plugin.hasUpdate) StremoColors.StatusWarning else StremoColors.TextMuted,
          )
        }

        StatusPill(text = plugin.status.label, color = statusColor, containerColor = statusBg)
      }

      Text(
        text = plugin.summary,
        style = MaterialTheme.typography.bodyMedium,
        color = StremoColors.TextSecondary,
      )

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        StatusPill(
          text = plugin.installState.label,
          color =
            if (plugin.installState == PluginInstallState.INSTALLED) StremoColors.StatusActive
            else StremoColors.TextSecondary,
          containerColor = StremoColors.MidnightNavy,
        )
        if (plugin.authorizedIntegration) {
          StatusPill(
            text = "Authorized",
            color = StremoColors.ElectricBlue,
            containerColor = StremoColors.MidnightNavy,
          )
        }
        val playbackCap = com.example.domain.model.classifyPluginCapability(plugin)
        StatusPill(
          text = playbackCap.badgeLabel,
          color =
            when (playbackCap) {
              com.example.domain.model.ProviderPlaybackCapability.CONFIGURED_PROVIDER ->
                StremoColors.StatusActive
              com.example.domain.model.ProviderPlaybackCapability.METADATA_ONLY,
              com.example.domain.model.ProviderPlaybackCapability.AVAILABILITY_INDEX ->
                StremoColors.StatusWarning
              else -> StremoColors.ElectricBlue
            },
          containerColor = StremoColors.MidnightNavy,
        )
        plugin.capabilities.forEach { cap ->
          StatusPill(
            text = cap,
            color = StremoColors.VioletBright,
            containerColor = StremoColors.MidnightNavy,
          )
        }
      }

      if (!plugin.lastErrorMessage.isNullOrBlank()) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = StremoColors.StatusErrorContainer,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Rounded.ErrorOutline,
              contentDescription = null,
              tint = StremoColors.StatusError,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = plugin.lastErrorMessage,
              style = MaterialTheme.typography.labelSmall,
              color = StremoColors.StatusError,
            )
          }
        }
      }

      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        StremoActionButton(
          onClick = onOpenDetail,
          isPrimary = true,
          modifier = Modifier.testTag("plugin_configure_${plugin.id}"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Rounded.Tune,
              contentDescription = null,
              tint = StremoColors.TextPrimary,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = "Settings & Details",
              style = MaterialTheme.typography.labelLarge,
              color = StremoColors.TextPrimary,
              maxLines = 1,
            )
          }
        }

        if (plugin.hasUpdate) {
          StremoActionButton(
            onClick = onUpdate,
            isPrimary = false,
            modifier = Modifier.testTag("plugin_update_${plugin.id}"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Rounded.SystemUpdateAlt,
                contentDescription = null,
                tint = StremoColors.StatusWarning,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "Update",
                style = MaterialTheme.typography.labelLarge,
                color = StremoColors.StatusWarning,
                maxLines = 1,
              )
            }
          }
        }

        if (plugin.installState == PluginInstallState.INSTALLED) {
          if (plugin.status != PluginStatus.PHASE_LOCKED) {
            StremoActionButton(
              onClick = onToggleEnabled,
              isPrimary = false,
              modifier = Modifier.testTag("plugin_toggle_enable_${plugin.id}"),
            ) {
              Text(
                text = if (plugin.status == PluginStatus.ACTIVE) "Disable" else "Enable",
                style = MaterialTheme.typography.labelLarge,
                color = StremoColors.TextPrimary,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
              )
            }
          }
          StremoActionButton(
            onClick = onUninstall,
            isPrimary = false,
            modifier = Modifier.testTag("plugin_uninstall_${plugin.id}"),
          ) {
            Text(
              text = "Uninstall",
              style = MaterialTheme.typography.labelLarge,
              color = StremoColors.StatusError,
              maxLines = 1,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            )
          }
        } else {
          StremoActionButton(
            onClick = onInstall,
            isPrimary = false,
            modifier = Modifier.testTag("plugin_install_${plugin.id}"),
          ) {
            Text(
              text = "Install",
              style = MaterialTheme.typography.labelLarge,
              color = StremoColors.ElectricBlue,
              maxLines = 1,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            )
          }
        }

        StremoActionButton(
          onClick = onTestAvailability,
          isPrimary = false,
          modifier = Modifier.testTag("plugin_test_${plugin.id}"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Rounded.CloudDone,
              contentDescription = null,
              tint = StremoColors.ElectricBlue,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = "Test",
              style = MaterialTheme.typography.labelLarge,
              color = StremoColors.TextSecondary,
              maxLines = 1,
            )
          }
        }
      }
    }
  }
}

@Composable
fun AddRepositoryUrlDialog(
  isSubmitting: Boolean,
  errorMessage: String?,
  onDismiss: () -> Unit,
  onConfirmAdd: (String) -> Unit,
) {
  var urlInput by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = StremoColors.SurfaceNavy,
    titleContentColor = StremoColors.TextPrimary,
    textContentColor = StremoColors.TextSecondary,
    modifier = Modifier.testTag("add_repository_dialog"),
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.AddLink,
          contentDescription = null,
          tint = StremoColors.ElectricBlue,
        )
        Text(
          text = "Add Plugin Repository URL",
          style = MaterialTheme.typography.titleLarge,
        )
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
          text =
            "Enter an HTTPS STREMO JSON manifest URL. Manifests are schema-validated and restricted to authorized integrations without executing binary code.",
          style = MaterialTheme.typography.bodySmall,
          color = StremoColors.TextSecondary,
        )
        OutlinedTextField(
          value = urlInput,
          onValueChange = { urlInput = it },
          label = { Text("HTTPS Manifest URL") },
          placeholder = { Text("https://manifests.example.com/stremo-repo.json") },
          singleLine = true,
          isError = !errorMessage.isNullOrBlank(),
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedBorderColor = StremoColors.ElectricBlue,
              unfocusedBorderColor = StremoColors.BorderSubtle,
              focusedTextColor = StremoColors.TextPrimary,
              unfocusedTextColor = StremoColors.TextPrimary,
              focusedLabelColor = StremoColors.ElectricBlue,
              unfocusedLabelColor = StremoColors.TextMuted,
            ),
          modifier = Modifier.fillMaxWidth().testTag("add_repository_url_input"),
        )
        if (!errorMessage.isNullOrBlank()) {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = StremoColors.StatusErrorContainer,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(10.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = null,
                tint = StremoColors.StatusError,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = errorMessage,
                style = MaterialTheme.typography.labelSmall,
                color = StremoColors.StatusError,
              )
            }
          }
        }
      }
    },
    confirmButton = {
      StremoActionButton(
        onClick = { onConfirmAdd(urlInput) },
        isPrimary = true,
        enabled = !isSubmitting && urlInput.isNotBlank(),
        modifier = Modifier.testTag("confirm_add_repository_button"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (isSubmitting) {
            CircularProgressIndicator(
              modifier = Modifier.size(16.dp),
              strokeWidth = 2.dp,
              color = StremoColors.TextPrimary,
            )
            Spacer(modifier = Modifier.width(8.dp))
          }
          Text(
            text = if (isSubmitting) "Validating…" else "Validate & Add",
            style = MaterialTheme.typography.labelLarge,
            color = StremoColors.TextPrimary,
          )
        }
      }
    },
    dismissButton = {
      StremoActionButton(
        onClick = onDismiss,
        isPrimary = false,
        enabled = !isSubmitting,
        modifier = Modifier.testTag("cancel_add_repository_button"),
      ) {
        Text(
          text = "Cancel",
          style = MaterialTheme.typography.labelLarge,
          color = StremoColors.TextSecondary,
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        )
      }
    },
  )
}
