package com.example.ui.plugins

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdateAlt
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
import com.example.domain.model.PluginConfigField
import com.example.domain.model.PluginInstallState
import com.example.domain.model.PluginStatus

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PluginDetailScreen(
  pluginId: String,
  onNavigateBack: () -> Unit,
  viewModel: PluginsViewModel = hiltViewModel(),
) {
  val plugin by viewModel.observePlugin(pluginId).collectAsStateWithLifecycle(initialValue = null)
  val pluginErrors by
    viewModel.observePluginErrors(pluginId).collectAsStateWithLifecycle(initialValue = emptyList())
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val device = StremoTheme.device
  val horizontalPadding = device.horizontalSafePadding

  val item = plugin
  if (item == null) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      CircularProgressIndicator(color = StremoColors.ElectricBlue)
    }
    return
  }

  val availabilityCheck = uiState.latestAvailabilityByPlugin[item.id]
  val syncSummary = uiState.latestSyncSummaryByPlugin[item.id]
  val validationResult = uiState.latestValidationByPlugin[item.id]
  val credentialSummary = uiState.credentialSummariesByPlugin[item.id]
  val isValidatingProvider = item.id in uiState.validatingProviderIds
  val isSyncingProvider = item.id in uiState.syncingProviderIds
  val isProviderPlugin =
    item.category == PluginCategory.CATALOG_PROVIDER || item.category == PluginCategory.STREAM_SOURCE
  var diagnosticNote by remember(item.id) { mutableStateOf("") }

  Column(
    modifier =
      Modifier.fillMaxSize()
        .background(StremoColors.AtmosphereBackgroundBrush)
        .verticalScroll(rememberScrollState())
        .windowInsetsPadding(WindowInsets.statusBars)
        .windowInsetsPadding(WindowInsets.navigationBars)
        .padding(horizontal = horizontalPadding, vertical = 18.dp)
        .focusGroup()
        .focusRestorer()
        .testTag("plugin_detail_screen"),
    verticalArrangement = Arrangement.spacedBy(20.dp),
  ) {
    // Header Row with Logo + Back
    Row(
      modifier = Modifier.fillMaxWidth().widthIn(max = 900.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      if (!device.isHardwareTv) {
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = StremoColors.SurfaceNavy,
          border = BorderStroke(1.dp, StremoColors.BorderSubtle),
        ) {
          IconButton(
            onClick = onNavigateBack,
            modifier = Modifier.testTag("plugin_detail_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = "Navigate back",
              tint = StremoColors.TextPrimary,
            )
          }
        }
      }
      PluginLogoBadge(plugin = item, size = 56.dp)
      val versionSummary =
        if (item.hasUpdate && item.availableVersion != null) {
          "${item.author} • ${item.version.formatted} → ${item.availableVersion.formatted} • Schema v${item.manifestSchemaVersion}"
        } else {
          "${item.author} • ${item.version.formatted} • Schema v${item.manifestSchemaVersion}"
        }
      SectionHeader(
        title = item.name,
        subtitle = versionSummary,
        modifier = Modifier.weight(1f),
      )
    }

    // Overview & Lifecycle Controls Card
    Surface(
      shape = RoundedCornerShape(18.dp),
      color = StremoColors.SurfaceNavy,
      border = BorderStroke(1.dp, StremoColors.BorderSubtle),
      modifier = Modifier.fillMaxWidth().widthIn(max = 900.dp),
    ) {
      Column(
        modifier = Modifier.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Text(
          text = item.summary,
          style = MaterialTheme.typography.bodyLarge,
          color = StremoColors.TextSecondary,
        )

        if (!item.endpointUrl.isNullOrBlank()) {
          Text(
            text = "Endpoint: ${item.endpointUrl}",
            style = MaterialTheme.typography.labelSmall,
            color = StremoColors.TextMuted,
          )
        }

        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          StatusPill(
            text = "Category: ${item.category.displayName}",
            color = StremoColors.ElectricBlue,
            containerColor = StremoColors.MidnightNavy,
          )
          StatusPill(
            text = "Status: ${item.status.label}",
            color = StremoColors.VioletBright,
            containerColor = StremoColors.MidnightNavy,
          )
          StatusPill(
            text = "Install: ${item.installState.label}",
            color = StremoColors.StatusActive,
            containerColor = StremoColors.MidnightNavy,
          )
          if (item.authorizedIntegration) {
            StatusPill(
              text = "Authorized Contract",
              color = StremoColors.ElectricBlue,
              containerColor = StremoColors.MidnightNavy,
            )
          }
        }

        // Lifecycle Action Buttons
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.fillMaxWidth().focusGroup().focusRestorer(),
        ) {
          if (item.hasUpdate) {
            StremoActionButton(
              onClick = { viewModel.updatePlugin(item.id) },
              isPrimary = true,
              modifier = Modifier.testTag("detail_update_button"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  imageVector = Icons.Rounded.SystemUpdateAlt,
                  contentDescription = null,
                  tint = StremoColors.TextPrimary,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = "Update to ${item.availableVersion?.formatted}",
                  style = MaterialTheme.typography.labelLarge,
                  color = StremoColors.TextPrimary,
                )
              }
            }
          }

          if (item.installState == PluginInstallState.INSTALLED) {
            if (item.status != PluginStatus.PHASE_LOCKED) {
              StremoActionButton(
                onClick = { viewModel.toggleEnabled(item.id) },
                isPrimary = !item.hasUpdate,
                modifier = Modifier.testTag("detail_enable_toggle"),
              ) {
                Text(
                  text = if (item.status == PluginStatus.ACTIVE) "Disable Plugin" else "Enable Plugin",
                  style = MaterialTheme.typography.labelLarge,
                  color = StremoColors.TextPrimary,
                  modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
              }
            }

            StremoActionButton(
              onClick = { viewModel.uninstallPlugin(item.id) },
              isPrimary = false,
              modifier = Modifier.testTag("detail_install_toggle"),
            ) {
              Text(
                text = "Uninstall",
                style = MaterialTheme.typography.labelLarge,
                color = StremoColors.StatusError,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
              )
            }
          } else {
            StremoActionButton(
              onClick = { viewModel.installPlugin(item.id) },
              isPrimary = true,
              modifier = Modifier.testTag("detail_install_toggle"),
            ) {
              Text(
                text = "Install Plugin",
                style = MaterialTheme.typography.labelLarge,
                color = StremoColors.TextPrimary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
              )
            }
          }

          StremoActionButton(
            onClick = { viewModel.testPluginAvailability(item.id) },
            isPrimary = false,
            modifier = Modifier.testTag("detail_test_availability"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Rounded.CloudDone,
                contentDescription = null,
                tint = StremoColors.ElectricBlue,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "Test Availability",
                style = MaterialTheme.typography.labelLarge,
                color = StremoColors.ElectricBlue,
              )
            }
          }

          if (isProviderPlugin) {
            StremoActionButton(
              onClick = { viewModel.syncProviderCatalog(item.id) },
              isPrimary = false,
              enabled = !isSyncingProvider,
              modifier = Modifier.testTag("detail_sync_catalog_button"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                if (isSyncingProvider) {
                  CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = StremoColors.VioletBright,
                  )
                } else {
                  Icon(
                    imageVector = Icons.Rounded.Sync,
                    contentDescription = null,
                    tint = StremoColors.VioletBright,
                    modifier = Modifier.size(18.dp),
                  )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = if (isSyncingProvider) "Syncing Catalog…" else "Sync Catalog",
                  style = MaterialTheme.typography.labelLarge,
                  color = StremoColors.TextPrimary,
                )
              }
            }
          }
        }

        if (syncSummary != null) {
          val isSyncErr = !syncSummary.isSuccess
          Surface(
            shape = RoundedCornerShape(12.dp),
            color =
              if (isSyncErr) StremoColors.StatusErrorContainer
              else StremoColors.StatusActiveContainer,
            modifier = Modifier.fillMaxWidth().testTag("detail_sync_catalog_result"),
          ) {
            Row(
              modifier = Modifier.padding(12.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector =
                  if (isSyncErr) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = if (isSyncErr) StremoColors.StatusError else StremoColors.StatusActive,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text =
                  syncSummary.errorMessage
                    ?: "Imported ${syncSummary.moviesImported} movies, ${syncSummary.seriesImported} series, ${syncSummary.episodesImported} episodes, ${syncSummary.sourcesImported} sources.",
                style = MaterialTheme.typography.bodySmall,
                color = if (isSyncErr) StremoColors.StatusError else StremoColors.StatusActive,
              )
            }
          }
        }

        val probeMessage = availabilityCheck?.message ?: item.lastErrorMessage
        if (!probeMessage.isNullOrBlank()) {
          val isProbeError =
            (availabilityCheck != null && !availabilityCheck.isAvailable) ||
              (availabilityCheck == null && item.lastErrorMessage != null)
          Surface(
            shape = RoundedCornerShape(12.dp),
            color =
              if (isProbeError) StremoColors.StatusErrorContainer
              else StremoColors.StatusActiveContainer,
            modifier = Modifier.fillMaxWidth().testTag("detail_availability_result"),
          ) {
            Row(
              modifier = Modifier.padding(12.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector =
                  if (isProbeError) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = if (isProbeError) StremoColors.StatusError else StremoColors.StatusActive,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = probeMessage,
                style = MaterialTheme.typography.bodySmall,
                color = if (isProbeError) StremoColors.StatusError else StremoColors.StatusActive,
              )
            }
          }
        }
      }
    }

    if (isProviderPlugin) {
      ProviderSetupCard(
        plugin = item,
        credentialSummary = credentialSummary,
        validationResult = validationResult,
        isValidating = isValidatingProvider,
        onSaveAndValidate = { catalogUrl, streamUrl, authType, headerName, username, secret ->
          viewModel.saveAndValidateProviderConnection(
            pluginId = item.id,
            catalogEndpointUrl = catalogUrl,
            streamEndpointUrl = streamUrl,
            authType = authType,
            headerName = headerName,
            username = username,
            secretInput = secret,
          )
        },
        onClearCredentials = { viewModel.clearProviderCredentials(item.id) },
      )
    }

    // Plugin Settings Section
    Column(
      modifier = Modifier.fillMaxWidth().widthIn(max = 900.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = "Plugin Settings",
        style = MaterialTheme.typography.titleLarge,
        color = StremoColors.TextPrimary,
      )
      Text(
        text = "Declarative configuration persisted locally in Room.",
        style = MaterialTheme.typography.bodySmall,
        color = StremoColors.TextMuted,
      )

      item.configuration.fields.forEach { field ->
        when (field) {
          is PluginConfigField.ToggleField -> {
            StremoFocusCard(
              onClick = { viewModel.updateBooleanConfig(item.id, field.key, !field.enabled) },
              shape = RoundedCornerShape(16.dp),
              containerColor = StremoColors.SurfaceNavy,
              focusedContainerColor = StremoColors.ElevatedNavy,
              focusScale = 1.01f,
              modifier = Modifier.fillMaxWidth().testTag("plugin_toggle_${field.key}"),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(
                  modifier = Modifier.weight(1f).padding(end = 12.dp),
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Text(
                    text = field.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = StremoColors.TextPrimary,
                  )
                  Text(
                    text = field.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = StremoColors.TextSecondary,
                  )
                }
                Switch(
                  checked = field.enabled,
                  onCheckedChange = { checked ->
                    viewModel.updateBooleanConfig(item.id, field.key, checked)
                  },
                  colors =
                    SwitchDefaults.colors(
                      checkedThumbColor = StremoColors.Obsidian,
                      checkedTrackColor = StremoColors.ElectricBlue,
                      uncheckedThumbColor = StremoColors.TextSecondary,
                      uncheckedTrackColor = StremoColors.ElevatedNavy,
                    ),
                )
              }
            }
          }

          is PluginConfigField.SelectField -> {
            Surface(
              shape = RoundedCornerShape(16.dp),
              color = StremoColors.SurfaceNavy,
              border = BorderStroke(1.dp, StremoColors.BorderSubtle),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Text(
                  text = field.label,
                  style = MaterialTheme.typography.titleSmall,
                  color = StremoColors.TextPrimary,
                )
                Text(
                  text = field.description,
                  style = MaterialTheme.typography.bodySmall,
                  color = StremoColors.TextSecondary,
                )
                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  field.options.forEach { option ->
                    val selected = option == field.selectedOption
                    StremoFocusCard(
                      onClick = { viewModel.updateSelectConfig(item.id, field.key, option) },
                      shape = RoundedCornerShape(999.dp),
                      containerColor =
                        if (selected) StremoColors.VioletDeep else StremoColors.MidnightNavy,
                      focusedContainerColor =
                        if (selected) StremoColors.Violet else StremoColors.ElevatedNavy,
                      unfocusedBorderColor =
                        if (selected) StremoColors.ElectricBlue else StremoColors.BorderSubtle,
                    ) {
                      Text(
                        text = option,
                        style = MaterialTheme.typography.labelLarge,
                        color =
                          if (selected) StremoColors.TextPrimary else StremoColors.TextSecondary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                      )
                    }
                  }
                }
              }
            }
          }

          is PluginConfigField.TextField -> {
            var draftText by remember(field.key, field.value) { mutableStateOf(field.value) }
            Surface(
              shape = RoundedCornerShape(16.dp),
              color = StremoColors.SurfaceNavy,
              border = BorderStroke(1.dp, StremoColors.BorderSubtle),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Text(
                  text = field.label,
                  style = MaterialTheme.typography.titleSmall,
                  color = StremoColors.TextPrimary,
                )
                Text(
                  text = field.description,
                  style = MaterialTheme.typography.bodySmall,
                  color = StremoColors.TextSecondary,
                )
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  OutlinedTextField(
                    value = draftText,
                    onValueChange = { draftText = it },
                    placeholder = { Text(field.placeholder) },
                    singleLine = true,
                    colors =
                      OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = StremoColors.ElectricBlue,
                        unfocusedBorderColor = StremoColors.BorderSubtle,
                        focusedTextColor = StremoColors.TextPrimary,
                        unfocusedTextColor = StremoColors.TextPrimary,
                      ),
                    modifier = Modifier.weight(1f).testTag("plugin_text_input_${field.key}"),
                  )
                  StremoActionButton(
                    onClick = { viewModel.updateTextConfig(item.id, field.key, draftText.trim()) },
                    isPrimary = false,
                    modifier = Modifier.testTag("plugin_text_save_${field.key}"),
                  ) {
                    Row(
                      modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Icon(
                        imageVector = Icons.Rounded.Save,
                        contentDescription = null,
                        tint = StremoColors.ElectricBlue,
                        modifier = Modifier.size(16.dp),
                      )
                      Spacer(modifier = Modifier.width(6.dp))
                      Text(
                        text = "Save",
                        style = MaterialTheme.typography.labelLarge,
                        color = StremoColors.TextPrimary,
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }

      StremoActionButton(
        onClick = { viewModel.resetConfig(item.id) },
        isPrimary = false,
        modifier = Modifier.testTag("plugin_reset_config"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Rounded.RestartAlt,
            contentDescription = null,
            tint = StremoColors.ElectricBlue,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "Reset Schema Defaults",
            style = MaterialTheme.typography.labelLarge,
            color = StremoColors.TextPrimary,
          )
        }
      }
    }

    // Error Reporting & Diagnostics Section
    Surface(
      shape = RoundedCornerShape(18.dp),
      color = StremoColors.SurfaceNavy,
      border = BorderStroke(1.dp, StremoColors.BorderSubtle),
      modifier = Modifier.fillMaxWidth().widthIn(max = 900.dp).testTag("plugin_error_reporting_card"),
    ) {
      Column(
        modifier = Modifier.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.BugReport,
              contentDescription = null,
              tint = StremoColors.StatusWarning,
            )
            Text(
              text = "Error Reporting & Diagnostics",
              style = MaterialTheme.typography.titleMedium,
              color = StremoColors.TextPrimary,
            )
          }
          if (pluginErrors.isNotEmpty()) {
            StremoActionButton(
              onClick = { viewModel.clearErrorLogs(item.id) },
              isPrimary = false,
              modifier = Modifier.testTag("plugin_clear_errors_button"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  imageVector = Icons.Rounded.DeleteSweep,
                  contentDescription = null,
                  tint = StremoColors.StatusError,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                  text = "Clear (${pluginErrors.size})",
                  style = MaterialTheme.typography.labelMedium,
                  color = StremoColors.StatusError,
                )
              }
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedTextField(
            value = diagnosticNote,
            onValueChange = { diagnosticNote = it },
            placeholder = { Text("Report manifest, availability, or config issue…") },
            singleLine = true,
            colors =
              OutlinedTextFieldDefaults.colors(
                focusedBorderColor = StremoColors.ElectricBlue,
                unfocusedBorderColor = StremoColors.BorderSubtle,
                focusedTextColor = StremoColors.TextPrimary,
                unfocusedTextColor = StremoColors.TextPrimary,
              ),
            modifier = Modifier.weight(1f).testTag("plugin_error_report_input"),
          )
          StremoActionButton(
            onClick = {
              viewModel.reportDiagnosticError(item.id, item.repositoryId, diagnosticNote)
              diagnosticNote = ""
            },
            isPrimary = false,
            enabled = diagnosticNote.isNotBlank(),
            modifier = Modifier.testTag("plugin_report_error_button"),
          ) {
            Text(
              text = "Report Issue",
              style = MaterialTheme.typography.labelLarge,
              color = StremoColors.StatusWarning,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            )
          }
        }

        if (pluginErrors.isEmpty()) {
          Text(
            text = "No errors recorded for this plugin.",
            style = MaterialTheme.typography.bodySmall,
            color = StremoColors.TextMuted,
          )
        } else {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            pluginErrors.forEach { err ->
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = StremoColors.MidnightNavy,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(10.dp),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  StatusPill(
                    text = err.severity.label,
                    color = StremoColors.StatusError,
                    containerColor = StremoColors.StatusErrorContainer,
                  )
                  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                      text = err.source,
                      style = MaterialTheme.typography.labelMedium,
                      color = StremoColors.TextPrimary,
                    )
                    Text(
                      text = err.message,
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
