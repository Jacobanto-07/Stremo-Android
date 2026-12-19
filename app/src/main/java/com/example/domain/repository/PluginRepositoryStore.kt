package com.example.domain.repository

import com.example.domain.model.Plugin
import com.example.domain.model.PluginAvailabilityResult
import com.example.domain.model.PluginConfigurationController
import com.example.domain.model.PluginErrorReport
import com.example.domain.model.PluginErrorSeverity
import com.example.domain.model.PluginRepository
import com.example.domain.model.RepositoryConnectivityResult
import kotlinx.coroutines.flow.Flow

sealed interface AddRepositoryResult {
  data class Added(
    val repository: PluginRepository,
    val discoveredPlugins: Int,
  ) : AddRepositoryResult

  data class Rejected(val reason: String) : AddRepositoryResult
}

interface PluginRepositoryStore : PluginConfigurationController {
  fun observeRepositories(): Flow<List<PluginRepository>>
  fun observePlugins(): Flow<List<Plugin>>
  fun observePluginById(pluginId: String): Flow<Plugin?>
  fun observeErrorLogs(): Flow<List<PluginErrorReport>>
  fun observeErrorLogsForPlugin(pluginId: String): Flow<List<PluginErrorReport>>

  suspend fun installPlugin(pluginId: String)
  suspend fun updatePlugin(pluginId: String)
  suspend fun uninstallPlugin(pluginId: String)
  suspend fun toggleInstallState(pluginId: String)
  suspend fun toggleEnabledStatus(pluginId: String)

  suspend fun discoverAndRefreshAll(): Int
  suspend fun refreshRepository(repositoryId: String): RepositoryConnectivityResult
  suspend fun addRepositoryByUrl(rawUrl: String): AddRepositoryResult
  suspend fun removeRepository(repositoryId: String)
  suspend fun setRepositoryAutoDiscovery(repositoryId: String, enabled: Boolean) {}
  suspend fun testRepositoryConnectivity(repositoryId: String): RepositoryConnectivityResult
  suspend fun testPluginAvailability(pluginId: String): PluginAvailabilityResult

  suspend fun reportPluginError(
    pluginId: String?,
    repositoryId: String?,
    source: String,
    message: String,
    severity: PluginErrorSeverity = PluginErrorSeverity.ERROR,
  )

  suspend fun clearPluginErrors(pluginId: String? = null)
  suspend fun ensureSeeded()
}
