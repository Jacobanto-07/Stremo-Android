package com.example.ui.plugins

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.designsystem.components.StatusPill
import com.example.designsystem.components.StremoActionButton
import com.example.designsystem.components.StremoFocusCard
import com.example.designsystem.theme.StremoColors
import com.example.domain.model.Plugin
import com.example.domain.model.PluginConfigField
import com.example.domain.model.ProviderAuthType
import com.example.domain.model.ProviderConnectionValidationResult
import com.example.domain.model.ProviderCredentialSummary
import com.example.domain.model.ProviderCredentials
import com.example.domain.model.ProviderPlaybackCapability
import com.example.domain.model.classifyPluginCapability

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProviderSetupCard(
  plugin: Plugin,
  credentialSummary: ProviderCredentialSummary?,
  validationResult: ProviderConnectionValidationResult?,
  isValidating: Boolean,
  onSaveAndValidate: (
    catalogEndpointUrl: String,
    streamEndpointUrl: String,
    authType: ProviderAuthType,
    headerName: String,
    username: String,
    secretInput: String,
  ) -> Unit,
  onClearCredentials: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val capability = remember(plugin) { classifyPluginCapability(plugin) }
  val isMetadataOnly =
    plugin.id == "plugin_tmdb_official_catalog" ||
      plugin.endpointUrl?.contains("api.themoviedb.org") == true

  val initialCatalogUrl =
    remember(plugin.id, plugin.configuration.fields) {
      plugin.configuration.fields
        .filterIsInstance<PluginConfigField.TextField>()
        .firstOrNull { it.key == "catalog_endpoint_url" || it.key == "catalog_feed_url" }
        ?.value.orEmpty()
    }
  val initialStreamUrl =
    remember(plugin.id, plugin.configuration.fields) {
      plugin.configuration.fields
        .filterIsInstance<PluginConfigField.TextField>()
        .firstOrNull {
          it.key == "authorized_stream_endpoint" ||
            it.key == "stream_url" ||
            it.key == "resolver_endpoint"
        }
        ?.value.orEmpty()
    }

  var catalogUrl by remember(plugin.id, initialCatalogUrl) { mutableStateOf(initialCatalogUrl) }
  var streamUrl by remember(plugin.id, initialStreamUrl) { mutableStateOf(initialStreamUrl) }
  var authType by remember(plugin.id, credentialSummary?.authType) {
    mutableStateOf(credentialSummary?.authType ?: ProviderAuthType.NONE)
  }
  var headerName by remember(plugin.id, credentialSummary?.headerName) {
    mutableStateOf(credentialSummary?.headerName ?: ProviderCredentials.DEFAULT_API_KEY_HEADER)
  }
  var username by remember(plugin.id, credentialSummary?.usernameHint) {
    mutableStateOf(credentialSummary?.usernameHint.orEmpty())
  }
  var secretInput by remember(plugin.id) { mutableStateOf("") }
  var showSecret by remember(plugin.id) { mutableStateOf(false) }

  Surface(
    shape = RoundedCornerShape(18.dp),
    color = StremoColors.SurfaceNavy,
    border =
      BorderStroke(
        1.dp,
        if (validationResult?.isSuccess == true) StremoColors.StatusActive.copy(alpha = 0.6f)
        else StremoColors.ElectricBlue.copy(alpha = 0.45f),
      ),
    modifier = modifier.fillMaxWidth().widthIn(max = 900.dp).testTag("provider_setup_card"),
  ) {
    Column(
      modifier = Modifier.padding(18.dp).focusGroup().focusRestorer(),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = Icons.Rounded.Link,
            contentDescription = null,
            tint = StremoColors.ElectricBlue,
            modifier = Modifier.size(22.dp),
          )
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = "Authorized Provider Connection Setup",
              style = MaterialTheme.typography.titleMedium,
              color = StremoColors.TextPrimary,
            )
            Text(
              text = capability.explanation,
              style = MaterialTheme.typography.bodySmall,
              color = StremoColors.TextSecondary,
            )
          }
        }
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        StatusPill(
          text = capability.badgeLabel,
          color =
            when (capability) {
              ProviderPlaybackCapability.CONFIGURED_PROVIDER -> StremoColors.StatusActive
              ProviderPlaybackCapability.METADATA_ONLY,
              ProviderPlaybackCapability.AVAILABILITY_INDEX -> StremoColors.StatusWarning
              else -> StremoColors.ElectricBlue
            },
          containerColor = StremoColors.MidnightNavy,
        )
        if (credentialSummary?.hasSecret == true) {
          StatusPill(
            text = "Encrypted ${credentialSummary.authType.label} Stored",
            color = StremoColors.StatusActive,
            containerColor = StremoColors.StatusActiveContainer,
          )
        } else {
          StatusPill(
            text = "No Stored Credentials",
            color = StremoColors.TextMuted,
            containerColor = StremoColors.MidnightNavy,
          )
        }
      }

      if (isMetadataOnly) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = StremoColors.StatusWarningContainer,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Rounded.Security,
              contentDescription = null,
              tint = StremoColors.StatusWarning,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text =
                "TMDB provides titles, posters, ratings, and episode metadata only. Configure an authorized streaming endpoint on Media3 Playback Adapter to supply playable HLS, DASH, or MP4 sources.",
              style = MaterialTheme.typography.bodySmall,
              color = StremoColors.StatusWarning,
            )
          }
        }
      } else {
        OutlinedTextField(
          value = catalogUrl,
          onValueChange = { catalogUrl = it },
          label = { Text("Authorized Catalog Feed URL (HTTPS JSON)") },
          placeholder = { Text("https://provider.example/catalog.json") },
          singleLine = true,
          colors = providerInputColors(),
          modifier = Modifier.fillMaxWidth().testTag("provider_catalog_url_input"),
        )

        OutlinedTextField(
          value = streamUrl,
          onValueChange = { streamUrl = it },
          label = { Text("Authorized Stream / Resolver URL (HLS, DASH, MP4, or JSON)") },
          placeholder = { Text("https://provider.example/resolve.json or .../master.m3u8") },
          singleLine = true,
          colors = providerInputColors(),
          modifier = Modifier.fillMaxWidth().testTag("provider_stream_url_input"),
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Key,
              contentDescription = null,
              tint = StremoColors.ElectricBlue,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = "Authentication Method (Encrypted with Android Keystore)",
              style = MaterialTheme.typography.labelLarge,
              color = StremoColors.TextPrimary,
            )
          }
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            ProviderAuthType.entries.forEach { option ->
              val selected = option == authType
              StremoFocusCard(
                onClick = { authType = option },
                shape = RoundedCornerShape(999.dp),
                containerColor = if (selected) StremoColors.VioletDeep else StremoColors.MidnightNavy,
                focusedContainerColor = if (selected) StremoColors.Violet else StremoColors.ElevatedNavy,
                unfocusedBorderColor =
                  if (selected) StremoColors.ElectricBlue else StremoColors.BorderSubtle,
                modifier = Modifier.testTag("provider_auth_chip_${option.name.lowercase()}"),
              ) {
                Text(
                  text = option.label,
                  style = MaterialTheme.typography.labelMedium,
                  color = if (selected) StremoColors.TextPrimary else StremoColors.TextSecondary,
                  modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                )
              }
            }
          }
          Text(
            text = authType.description,
            style = MaterialTheme.typography.labelSmall,
            color = StremoColors.TextMuted,
          )
        }

        if (authType == ProviderAuthType.API_KEY_HEADER) {
          OutlinedTextField(
            value = headerName,
            onValueChange = { headerName = it },
            label = { Text("Header Name") },
            placeholder = { Text("X-API-Key") },
            singleLine = true,
            colors = providerInputColors(),
            modifier = Modifier.fillMaxWidth().testTag("provider_auth_header_name_input"),
          )
        }

        if (authType == ProviderAuthType.BASIC_AUTH) {
          OutlinedTextField(
            value = username,
            onValueChange = { username = it },
            label = { Text("Username") },
            placeholder = { Text("Authorized account username") },
            singleLine = true,
            colors = providerInputColors(),
            modifier = Modifier.fillMaxWidth().testTag("provider_auth_username_input"),
          )
        }

        if (authType != ProviderAuthType.NONE) {
          val secretLabel =
            when (authType) {
              ProviderAuthType.BEARER_TOKEN ->
                if (credentialSummary?.hasSecret == true) "Bearer Token (leave blank to keep stored)"
                else "Bearer Token"
              ProviderAuthType.API_KEY_HEADER ->
                if (credentialSummary?.hasSecret == true) "API Key (leave blank to keep stored)"
                else "API Key"
              ProviderAuthType.BASIC_AUTH ->
                if (credentialSummary?.hasSecret == true) "Password / Secret (leave blank to keep stored)"
                else "Password / Secret"
              ProviderAuthType.NONE -> ""
            }
          OutlinedTextField(
            value = secretInput,
            onValueChange = { secretInput = it },
            label = { Text(secretLabel) },
            placeholder = { Text("Stored encrypted locally; excluded from backups") },
            singleLine = true,
            visualTransformation =
              if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
              IconButton(
                onClick = { showSecret = !showSecret },
                modifier = Modifier.testTag("provider_auth_toggle_visibility"),
              ) {
                Icon(
                  imageVector =
                    if (showSecret) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                  contentDescription = if (showSecret) "Hide credential" else "Show credential",
                  tint = StremoColors.TextSecondary,
                )
              }
            },
            colors = providerInputColors(),
            modifier = Modifier.fillMaxWidth().testTag("provider_auth_secret_input"),
          )
        }

        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          StremoActionButton(
            onClick = {
              onSaveAndValidate(
                catalogUrl,
                streamUrl,
                authType,
                headerName,
                username,
                secretInput,
              )
              secretInput = ""
            },
            isPrimary = true,
            enabled = !isValidating,
            modifier = Modifier.testTag("provider_validate_button"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              if (isValidating) {
                CircularProgressIndicator(
                  modifier = Modifier.size(16.dp),
                  strokeWidth = 2.dp,
                  color = StremoColors.TextPrimary,
                )
              } else {
                Icon(
                  imageVector = Icons.Rounded.VerifiedUser,
                  contentDescription = null,
                  tint = StremoColors.TextPrimary,
                  modifier = Modifier.size(18.dp),
                )
              }
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = if (isValidating) "Validating…" else "Save & Validate Connection",
                style = MaterialTheme.typography.labelLarge,
                color = StremoColors.TextPrimary,
              )
            }
          }

          if (credentialSummary?.hasSecret == true) {
            StremoActionButton(
              onClick = {
                secretInput = ""
                onClearCredentials()
              },
              isPrimary = false,
              modifier = Modifier.testTag("provider_clear_credentials_button"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  imageVector = Icons.Rounded.DeleteOutline,
                  contentDescription = null,
                  tint = StremoColors.StatusError,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = "Clear Credentials",
                  style = MaterialTheme.typography.labelLarge,
                  color = StremoColors.StatusError,
                )
              }
            }
          }
        }
      }

      if (validationResult != null) {
        val ok = validationResult.isSuccess
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = if (ok) StremoColors.StatusActiveContainer else StremoColors.StatusErrorContainer,
          modifier = Modifier.fillMaxWidth().testTag("provider_validation_result"),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = if (ok) StremoColors.StatusActive else StremoColors.StatusError,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text =
                  if (ok) "Connection Verified • ${validationResult.formatBreakdown}"
                  else if (validationResult.isAuthError) "Authorization Failed"
                  else "Connection Validation Issue",
                style = MaterialTheme.typography.titleSmall,
                color = if (ok) StremoColors.StatusActive else StremoColors.StatusError,
              )
            }
            Text(
              text = validationResult.summaryMessage,
              style = MaterialTheme.typography.bodySmall,
              color = if (ok) StremoColors.StatusActive else StremoColors.TextPrimary,
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              StatusPill(
                text = if (validationResult.httpsValid) "HTTPS Valid" else "HTTPS Required",
                color =
                  if (validationResult.httpsValid) StremoColors.StatusActive
                  else StremoColors.StatusError,
                containerColor = StremoColors.MidnightNavy,
              )
              StatusPill(
                text =
                  if (validationResult.isReachable) {
                    "Reachable${validationResult.latencyMs?.let { " (${it}ms)" }.orEmpty()}"
                  } else {
                    "Unreachable"
                  },
                color =
                  if (validationResult.isReachable) StremoColors.ElectricBlue
                  else StremoColors.StatusWarning,
                containerColor = StremoColors.MidnightNavy,
              )
              StatusPill(
                text = "Auth: ${validationResult.authStatusLabel}",
                color =
                  if (validationResult.isAuthError) StremoColors.StatusError
                  else StremoColors.TextSecondary,
                containerColor = StremoColors.MidnightNavy,
              )
              if (validationResult.playableSourceCount > 0) {
                StatusPill(
                  text = "${validationResult.playableSourceCount} Playable",
                  color = StremoColors.StatusActive,
                  containerColor = StremoColors.MidnightNavy,
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun providerInputColors() =
  OutlinedTextFieldDefaults.colors(
    focusedBorderColor = StremoColors.ElectricBlue,
    unfocusedBorderColor = StremoColors.BorderSubtle,
    focusedTextColor = StremoColors.TextPrimary,
    unfocusedTextColor = StremoColors.TextPrimary,
  )
