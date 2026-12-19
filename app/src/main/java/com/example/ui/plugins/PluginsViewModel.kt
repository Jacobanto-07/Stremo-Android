package com.example.ui.plugins

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.domain.model.Plugin
import com.example.domain.model.PluginAvailabilityResult
import com.example.domain.model.PluginCategory
import com.example.domain.model.PluginErrorReport
import com.example.domain.model.PluginErrorSeverity
import com.example.domain.model.PluginFilterTab
import com.example.domain.model.PluginInstallState
import com.example.domain.model.PluginRepository
import com.example.domain.model.ProviderAuthType
import com.example.domain.model.ProviderCatalogSyncSummary
import com.example.domain.model.ProviderConnectionValidationResult
import com.example.domain.model.ProviderCredentialSummary
import com.example.domain.model.ProviderCredentials
import com.example.domain.model.RepositoryConnectivityResult
import com.example.domain.repository.AddRepositoryResult
import com.example.domain.repository.PluginRepositoryStore
import com.example.provider.ProviderCredentialStore
import com.example.provider.ProviderIntegrationManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PluginActionBanner(
  val title: String,
  val message: String,
  val isError: Boolean = false,
)

data class PluginsUiState(
  val repositories: List<PluginRepository> = emptyList(),
  val allPlugins: List<Plugin> = emptyList(),
  val plugins: List<Plugin> = emptyList(),
  val errorReports: List<PluginErrorReport> = emptyList(),
  val selectedCategory: PluginCategory? = null,
  val selectedFilterTab: PluginFilterTab = PluginFilterTab.ALL,
  val searchQuery: String = "",
  val isLoading: Boolean = true,
  val isSyncing: Boolean = false,
  val isAddingRepository: Boolean = false,
  val addRepoError: String? = null,
  val actionBanner: PluginActionBanner? = null,
  val latestConnectivityByRepo: Map<String, RepositoryConnectivityResult> = emptyMap(),
  val latestAvailabilityByPlugin: Map<String, PluginAvailabilityResult> = emptyMap(),
  val latestSyncSummaryByPlugin: Map<String, ProviderCatalogSyncSummary> = emptyMap(),
  val syncingProviderIds: Set<String> = emptySet(),
  val latestValidationByPlugin: Map<String, ProviderConnectionValidationResult> = emptyMap(),
  val validatingProviderIds: Set<String> = emptySet(),
  val credentialSummariesByPlugin: Map<String, ProviderCredentialSummary> = emptyMap(),
) {
  val installedCount: Int
    get() = allPlugins.count { it.installState == PluginInstallState.INSTALLED }

  val activeCount: Int
    get() = allPlugins.count { it.status == com.example.domain.model.PluginStatus.ACTIVE }

  val updatesCount: Int
    get() = allPlugins.count { it.hasUpdate }
}

private data class PluginUiControls(
  val selectedCategory: PluginCategory? = null,
  val selectedFilterTab: PluginFilterTab = PluginFilterTab.ALL,
  val searchQuery: String = "",
  val isSyncing: Boolean = false,
  val isAddingRepository: Boolean = false,
  val addRepoError: String? = null,
  val actionBanner: PluginActionBanner? = null,
  val latestConnectivityByRepo: Map<String, RepositoryConnectivityResult> = emptyMap(),
  val latestAvailabilityByPlugin: Map<String, PluginAvailabilityResult> = emptyMap(),
  val latestSyncSummaryByPlugin: Map<String, ProviderCatalogSyncSummary> = emptyMap(),
  val syncingProviderIds: Set<String> = emptySet(),
  val latestValidationByPlugin: Map<String, ProviderConnectionValidationResult> = emptyMap(),
  val validatingProviderIds: Set<String> = emptySet(),
)

@HiltViewModel
class PluginsViewModel private constructor(
  private val pluginStore: PluginRepositoryStore,
  private val providerIntegrationManager: ProviderIntegrationManager?,
  private val credentialStore: ProviderCredentialStore?,
  @Suppress("UNUSED_PARAMETER") internalMarker: Boolean,
) : ViewModel() {

  @Inject
  constructor(
    pluginStore: PluginRepositoryStore,
    providerIntegrationManager: ProviderIntegrationManager,
    credentialStore: ProviderCredentialStore,
  ) : this(
    pluginStore = pluginStore,
    providerIntegrationManager = providerIntegrationManager,
    credentialStore = credentialStore,
    internalMarker = true,
  )

  constructor(
    pluginStore: PluginRepositoryStore,
    providerIntegrationManager: ProviderIntegrationManager,
  ) : this(
    pluginStore = pluginStore,
    providerIntegrationManager = providerIntegrationManager,
    credentialStore = null,
    internalMarker = false,
  )

  constructor(
    pluginStore: PluginRepositoryStore,
  ) : this(
    pluginStore = pluginStore,
    providerIntegrationManager = null,
    credentialStore = null,
    internalMarker = false,
  )

  private val controlsFlow = MutableStateFlow(PluginUiControls())

  init {
    viewModelScope.launch {
      pluginStore.ensureSeeded()
    }
  }

  val uiState =
    combine(
      pluginStore.observeRepositories(),
      pluginStore.observePlugins(),
      pluginStore.observeErrorLogs(),
      credentialStore?.observeAllSummaries() ?: flowOf(emptyMap()),
      controlsFlow,
    ) { repos, allPlugins, errorLogs, credSummaries, controls ->
      val query = controls.searchQuery.trim().lowercase()
      val filtered =
        allPlugins.filter { plugin ->
          val matchesTab =
            when (controls.selectedFilterTab) {
              PluginFilterTab.ALL -> true
              PluginFilterTab.INSTALLED -> plugin.installState == PluginInstallState.INSTALLED
              PluginFilterTab.UPDATES -> plugin.hasUpdate
              PluginFilterTab.AVAILABLE -> plugin.installState == PluginInstallState.NOT_INSTALLED
            }
          val matchesCategory =
            controls.selectedCategory == null || plugin.category == controls.selectedCategory
          val matchesSearch =
            query.isEmpty() ||
              plugin.name.lowercase().contains(query) ||
              plugin.author.lowercase().contains(query) ||
              plugin.summary.lowercase().contains(query) ||
              plugin.capabilities.any { it.lowercase().contains(query) }
          matchesTab && matchesCategory && matchesSearch
        }

      PluginsUiState(
        repositories = repos,
        allPlugins = allPlugins,
        plugins = filtered,
        errorReports = errorLogs,
        selectedCategory = controls.selectedCategory,
        selectedFilterTab = controls.selectedFilterTab,
        searchQuery = controls.searchQuery,
        isLoading = false,
        isSyncing = controls.isSyncing,
        isAddingRepository = controls.isAddingRepository,
        addRepoError = controls.addRepoError,
        actionBanner = controls.actionBanner,
        latestConnectivityByRepo = controls.latestConnectivityByRepo,
        latestAvailabilityByPlugin = controls.latestAvailabilityByPlugin,
        latestSyncSummaryByPlugin = controls.latestSyncSummaryByPlugin,
        syncingProviderIds = controls.syncingProviderIds,
        latestValidationByPlugin = controls.latestValidationByPlugin,
        validatingProviderIds = controls.validatingProviderIds,
        credentialSummariesByPlugin = credSummaries,
      )
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = PluginsUiState(),
    )

  fun selectCategory(category: PluginCategory?) {
    controlsFlow.update { it.copy(selectedCategory = category) }
  }

  fun selectFilterTab(tab: PluginFilterTab) {
    controlsFlow.update { it.copy(selectedFilterTab = tab) }
  }

  fun updateSearchQuery(query: String) {
    controlsFlow.update { it.copy(searchQuery = query) }
  }

  fun dismissBanner() {
    controlsFlow.update { it.copy(actionBanner = null) }
  }

  fun clearAddRepositoryError() {
    controlsFlow.update { it.copy(addRepoError = null) }
  }

  fun discoverAndRefreshAll() {
    viewModelScope.launch {
      controlsFlow.update { it.copy(isSyncing = true, actionBanner = null) }
      val discovered = runCatching { pluginStore.discoverAndRefreshAll() }.getOrElse { error ->
        controlsFlow.update {
          it.copy(
            isSyncing = false,
            actionBanner =
              PluginActionBanner(
                title = "Discovery Failed",
                message = error.localizedMessage ?: "Unable to refresh repositories.",
                isError = true,
              ),
          )
        }
        return@launch
      }
      controlsFlow.update {
        it.copy(
          isSyncing = false,
          actionBanner =
            PluginActionBanner(
              title = "Repositories Refreshed",
              message =
                if (discovered > 0) "Discovered $discovered new authorized plugins and checked updates."
                else "All authorized repositories synced and manifest schemas verified.",
              isError = false,
            ),
        )
      }
    }
  }

  fun refreshRepository(repositoryId: String) {
    viewModelScope.launch {
      controlsFlow.update { it.copy(isSyncing = true) }
      val result = pluginStore.refreshRepository(repositoryId)
      controlsFlow.update {
        it.copy(
          isSyncing = false,
          latestConnectivityByRepo = it.latestConnectivityByRepo + (repositoryId to result),
          actionBanner =
            PluginActionBanner(
              title = if (result.isManifestValid) "Repository Synced" else "Repository Sync Failed",
              message = result.message,
              isError = !result.isManifestValid,
            ),
        )
      }
    }
  }

  fun testRepositoryConnectivity(repositoryId: String) {
    viewModelScope.launch {
      controlsFlow.update { it.copy(isSyncing = true) }
      val result = pluginStore.testRepositoryConnectivity(repositoryId)
      controlsFlow.update {
        it.copy(
          isSyncing = false,
          latestConnectivityByRepo = it.latestConnectivityByRepo + (repositoryId to result),
          actionBanner =
            PluginActionBanner(
              title =
                if (result.isReachable && result.isManifestValid) "Connectivity Passed"
                else "Connectivity Issue",
              message = result.message,
              isError = !(result.isReachable && result.isManifestValid),
            ),
        )
      }
    }
  }

  fun addRepositoryByUrl(rawUrl: String, onSuccess: () -> Unit = {}) {
    viewModelScope.launch {
      controlsFlow.update { it.copy(isAddingRepository = true, addRepoError = null) }
      when (val result = pluginStore.addRepositoryByUrl(rawUrl)) {
        is AddRepositoryResult.Added -> {
          controlsFlow.update {
            it.copy(
              isAddingRepository = false,
              addRepoError = null,
              actionBanner =
                PluginActionBanner(
                  title = "Repository Added",
                  message =
                    "Added '${result.repository.name}' (${result.repository.pluginCount} authorized plugins).",
                  isError = false,
                ),
            )
          }
          onSuccess()
        }
        is AddRepositoryResult.Rejected -> {
          controlsFlow.update {
            it.copy(
              isAddingRepository = false,
              addRepoError = result.reason,
            )
          }
        }
      }
    }
  }

  fun removeRepository(repositoryId: String) {
    viewModelScope.launch {
      pluginStore.removeRepository(repositoryId)
      controlsFlow.update {
        it.copy(
          actionBanner =
            PluginActionBanner(
              title = "Repository Removed",
              message = "Custom repository and its manifest entries were removed.",
              isError = false,
            ),
        )
      }
    }
  }

  fun installPlugin(pluginId: String) {
    viewModelScope.launch { pluginStore.installPlugin(pluginId) }
  }

  fun updatePlugin(pluginId: String) {
    viewModelScope.launch {
      pluginStore.updatePlugin(pluginId)
      controlsFlow.update {
        it.copy(
          actionBanner =
            PluginActionBanner(
              title = "Plugin Updated",
              message = "Manifest contract upgraded to latest verified version.",
              isError = false,
            ),
        )
      }
    }
  }

  fun uninstallPlugin(pluginId: String) {
    viewModelScope.launch { pluginStore.uninstallPlugin(pluginId) }
  }

  fun toggleInstall(pluginId: String) {
    viewModelScope.launch { pluginStore.toggleInstallState(pluginId) }
  }

  fun toggleEnabled(pluginId: String) {
    viewModelScope.launch { pluginStore.toggleEnabledStatus(pluginId) }
  }

  fun testPluginAvailability(pluginId: String) {
    viewModelScope.launch {
      val result = pluginStore.testPluginAvailability(pluginId)
      controlsFlow.update {
        it.copy(
          latestAvailabilityByPlugin = it.latestAvailabilityByPlugin + (pluginId to result),
          actionBanner =
            PluginActionBanner(
              title =
                if (result.isAvailable) "Plugin Endpoint Available"
                else "Plugin Availability Error",
              message = result.message,
              isError = !result.isAvailable,
            ),
        )
      }
    }
  }

  fun observePlugin(pluginId: String): Flow<Plugin?> = pluginStore.observePluginById(pluginId)

  fun observePluginErrors(pluginId: String): Flow<List<PluginErrorReport>> =
    pluginStore.observeErrorLogsForPlugin(pluginId)

  fun updateBooleanConfig(pluginId: String, key: String, value: Boolean) {
    viewModelScope.launch { pluginStore.updateBooleanField(pluginId, key, value) }
  }

  fun updateSelectConfig(pluginId: String, key: String, option: String) {
    viewModelScope.launch { pluginStore.updateSelectField(pluginId, key, option) }
  }

  fun updateTextConfig(pluginId: String, key: String, value: String) {
    viewModelScope.launch { pluginStore.updateTextField(pluginId, key, value) }
  }

  fun resetConfig(pluginId: String) {
    viewModelScope.launch { pluginStore.resetConfiguration(pluginId) }
  }

  fun reportDiagnosticError(pluginId: String?, repositoryId: String?, message: String) {
    val trimmed = message.trim()
    if (trimmed.isEmpty()) return
    viewModelScope.launch {
      pluginStore.reportPluginError(
        pluginId = pluginId,
        repositoryId = repositoryId,
        source = "User Diagnostic Report",
        message = trimmed,
        severity = PluginErrorSeverity.WARNING,
      )
      controlsFlow.update {
        it.copy(
          actionBanner =
            PluginActionBanner(
              title = "Error Report Logged",
              message = "Diagnostic note saved to STREMO plugin error log.",
              isError = false,
            ),
        )
      }
    }
  }

  fun toggleRepositoryAutoDiscovery(repositoryId: String, enabled: Boolean) {
    viewModelScope.launch {
      pluginStore.setRepositoryAutoDiscovery(repositoryId, enabled)
    }
  }

  fun syncProviderCatalog(pluginId: String) {
    val manager = providerIntegrationManager ?: return
    viewModelScope.launch {
      controlsFlow.update {
        it.copy(syncingProviderIds = it.syncingProviderIds + pluginId, actionBanner = null)
      }
      val summary = manager.syncSingleProvider(pluginId)
      controlsFlow.update {
        it.copy(
          syncingProviderIds = it.syncingProviderIds - pluginId,
          latestSyncSummaryByPlugin = it.latestSyncSummaryByPlugin + (pluginId to summary),
          actionBanner =
            if (summary.isSuccess) {
              PluginActionBanner(
                title = "Catalog Synced: ${summary.providerName}",
                message =
                  "Imported ${summary.moviesImported} movies, ${summary.seriesImported} series, ${summary.episodesImported} episodes, and ${summary.sourcesImported} authorized sources.",
                isError = false,
              )
            } else {
              PluginActionBanner(
                title = "Catalog Sync Failed",
                message = summary.errorMessage ?: "Unable to sync provider catalog.",
                isError = true,
              )
            },
        )
      }
    }
  }

  fun syncAllProviderCatalogs() {
    val manager = providerIntegrationManager ?: return
    viewModelScope.launch {
      controlsFlow.update { it.copy(isSyncing = true, actionBanner = null) }
      val summaries = manager.syncAllEnabledProviders()
      val updatedMap = summaries.associateBy { it.providerId }
      val okCount = summaries.count { it.isSuccess }
      val failCount = summaries.size - okCount
      val totalTitles = summaries.sumOf { it.totalTitlesImported }
      val totalSources = summaries.sumOf { it.sourcesImported }
      controlsFlow.update {
        it.copy(
          isSyncing = false,
          latestSyncSummaryByPlugin = it.latestSyncSummaryByPlugin + updatedMap,
          actionBanner =
            if (summaries.isEmpty()) {
              PluginActionBanner(
                title = "No Provider Feeds Configured",
                message = "Configure an Authorized Catalog Feed URL on an active provider plugin to import titles and sources.",
                isError = false,
              )
            } else {
              PluginActionBanner(
                title = if (failCount > 0) "Provider Sync Completed with Errors" else "Provider Catalogs Synced",
                message =
                  "$okCount succeeded, $failCount failed • $totalTitles titles & $totalSources authorized sources imported.",
                isError = failCount > 0 && okCount == 0,
              )
            },
        )
      }
    }
  }

  fun saveAndValidateProviderConnection(
    pluginId: String,
    catalogEndpointUrl: String,
    streamEndpointUrl: String,
    authType: ProviderAuthType,
    headerName: String,
    username: String,
    secretInput: String,
  ) {
    viewModelScope.launch {
      controlsFlow.update {
        it.copy(
          validatingProviderIds = it.validatingProviderIds + pluginId,
          actionBanner = null,
        )
      }

      val cleanCatalog = catalogEndpointUrl.trim()
      val cleanStream = streamEndpointUrl.trim()
      if (cleanCatalog.isNotEmpty()) {
        pluginStore.updateTextField(pluginId, "catalog_endpoint_url", cleanCatalog)
      } else {
        pluginStore.updateTextField(pluginId, "catalog_endpoint_url", "")
      }
      if (cleanStream.isNotEmpty()) {
        pluginStore.updateTextField(pluginId, "authorized_stream_endpoint", cleanStream)
      } else {
        pluginStore.updateTextField(pluginId, "authorized_stream_endpoint", "")
      }

      val effectiveCredentials: ProviderCredentials? =
        when {
          authType == ProviderAuthType.NONE -> {
            credentialStore?.clearCredentials(pluginId)
            ProviderCredentials(authType = ProviderAuthType.NONE)
          }
          secretInput.isNotBlank() -> {
            val newCred =
              ProviderCredentials(
                authType = authType,
                headerName = headerName.trim().ifBlank { ProviderCredentials.DEFAULT_API_KEY_HEADER },
                username = username.trim(),
                secret = secretInput.trim(),
              )
            credentialStore?.saveCredentials(pluginId, newCred)
            newCred
          }
          else -> credentialStore?.getCredentials(pluginId)
        }

      val manager = providerIntegrationManager
      val result =
        if (manager != null) {
          manager.validateAndTestProvider(
            pluginId = pluginId,
            catalogEndpointUrl = cleanCatalog.ifBlank { null },
            streamEndpointUrl = cleanStream.ifBlank { null },
            overrideCredentials = effectiveCredentials,
          )
        } else {
          ProviderConnectionValidationResult(
            pluginId = pluginId,
            checkedEndpoint = cleanCatalog.ifBlank { cleanStream },
            httpsValid = (cleanCatalog.ifBlank { cleanStream }).startsWith("https://"),
            isReachable = false,
            summaryMessage = "Saved configuration. Provider validator is unavailable in this environment.",
            isSuccess = false,
          )
        }

      controlsFlow.update {
        it.copy(
          validatingProviderIds = it.validatingProviderIds - pluginId,
          latestValidationByPlugin = it.latestValidationByPlugin + (pluginId to result),
          actionBanner =
            PluginActionBanner(
              title =
                if (result.isSuccess) "Provider Connection Validated"
                else if (result.isAuthError) "Provider Authorization Failed"
                else "Provider Validation Issue",
              message = result.summaryMessage,
              isError = !result.isSuccess,
            ),
        )
      }
    }
  }

  fun clearProviderCredentials(pluginId: String) {
    credentialStore?.clearCredentials(pluginId)
    controlsFlow.update {
      it.copy(
        actionBanner =
          PluginActionBanner(
            title = "Credentials Cleared",
            message = "Stored authorization credentials removed from device secure storage.",
            isError = false,
          ),
      )
    }
  }

  fun clearErrorLogs(pluginId: String? = null) {
    viewModelScope.launch { pluginStore.clearPluginErrors(pluginId) }
  }
}
