package com.example.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.database.entity.PluginEntity
import com.example.database.entity.PluginErrorLogEntity
import com.example.database.entity.PluginRepositoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PluginDao {
  @Query("SELECT * FROM plugin_repositories ORDER BY isOfficialStremo DESC, isCustomAdded ASC, name ASC")
  fun observeRepositories(): Flow<List<PluginRepositoryEntity>>

  @Query("SELECT * FROM plugin_repositories ORDER BY isOfficialStremo DESC, isCustomAdded ASC, name ASC")
  suspend fun getAllRepositoriesOnce(): List<PluginRepositoryEntity>

  @Query("SELECT * FROM plugin_repositories WHERE id = :repoId LIMIT 1")
  suspend fun getRepositoryByIdOnce(repoId: String): PluginRepositoryEntity?

  @Query("SELECT * FROM plugin_repositories WHERE manifestUrl = :url LIMIT 1")
  suspend fun getRepositoryByUrlOnce(url: String): PluginRepositoryEntity?

  @Query("SELECT * FROM plugins ORDER BY name ASC")
  fun observePlugins(): Flow<List<PluginEntity>>

  @Query("SELECT * FROM plugins WHERE id = :pluginId LIMIT 1")
  fun observePluginById(pluginId: String): Flow<PluginEntity?>

  @Query("SELECT * FROM plugins WHERE id = :pluginId LIMIT 1")
  suspend fun getPluginByIdOnce(pluginId: String): PluginEntity?

  @Query("SELECT * FROM plugins WHERE repositoryId = :repoId")
  suspend fun getPluginsByRepositoryOnce(repoId: String): List<PluginEntity>

  @Query("SELECT COUNT(*) FROM plugins")
  suspend fun countPlugins(): Int

  @Query("SELECT COUNT(*) FROM plugin_repositories")
  suspend fun countRepositories(): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertRepositories(repositories: List<PluginRepositoryEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertPlugins(plugins: List<PluginEntity>)

  @Query("UPDATE plugins SET installState = :installState, status = :status WHERE id = :pluginId")
  suspend fun updatePluginState(pluginId: String, installState: String, status: String)

  @Query("UPDATE plugins SET configurationJson = :configJson WHERE id = :pluginId")
  suspend fun updateConfigurationJson(pluginId: String, configJson: String)

  @Query(
    """
    UPDATE plugins SET
      versionMajor = :major,
      versionMinor = :minor,
      versionPatch = :patch,
      preReleaseTag = :preReleaseTag,
      availableMajor = NULL,
      availableMinor = NULL,
      availablePatch = NULL,
      availablePreReleaseTag = NULL,
      status = :status,
      installState = :installState,
      configurationJson = :configJson,
      defaultConfigJson = :defaultConfigJson,
      lastErrorMessage = NULL
    WHERE id = :pluginId
    """
  )
  suspend fun applyPluginUpdate(
    pluginId: String,
    major: Int,
    minor: Int,
    patch: Int,
    preReleaseTag: String?,
    status: String,
    installState: String,
    configJson: String,
    defaultConfigJson: String,
  )

  @Query(
    """
    UPDATE plugins SET
      lastErrorMessage = :errorMessage,
      lastCheckedAtMillis = :checkedAtMillis,
      status = :status
    WHERE id = :pluginId
    """
  )
  suspend fun updatePluginAvailabilityResult(
    pluginId: String,
    errorMessage: String?,
    checkedAtMillis: Long,
    status: String,
  )

  @Query(
    """
    UPDATE plugin_repositories SET
      syncStatus = :syncStatus,
      lastSyncedAtMillis = :syncedAtMillis,
      lastLatencyMs = :latencyMs,
      lastErrorMessage = :errorMessage,
      pluginCount = :pluginCount
    WHERE id = :repoId
    """
  )
  suspend fun updateRepositorySyncState(
    repoId: String,
    syncStatus: String,
    syncedAtMillis: Long?,
    latencyMs: Long?,
    errorMessage: String?,
    pluginCount: Int,
  )

  @Query("UPDATE plugin_repositories SET isAutoDiscoveryEnabled = :enabled WHERE id = :repoId")
  suspend fun updateRepositoryAutoDiscovery(repoId: String, enabled: Boolean)

  @Query("DELETE FROM plugin_repositories WHERE id = :repoId")
  suspend fun deleteRepositoryById(repoId: String)

  @Query("DELETE FROM plugins WHERE repositoryId = :repoId")
  suspend fun deletePluginsByRepository(repoId: String)

  @Query("SELECT * FROM plugin_error_logs ORDER BY createdAtMillis DESC LIMIT 50")
  fun observeErrorLogs(): Flow<List<PluginErrorLogEntity>>

  @Query("SELECT * FROM plugin_error_logs WHERE pluginId = :pluginId ORDER BY createdAtMillis DESC LIMIT 30")
  fun observeErrorLogsForPlugin(pluginId: String): Flow<List<PluginErrorLogEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertErrorLog(log: PluginErrorLogEntity): Long

  @Query("DELETE FROM plugin_error_logs WHERE pluginId = :pluginId")
  suspend fun clearErrorLogsForPlugin(pluginId: String)

  @Query("DELETE FROM plugin_error_logs")
  suspend fun clearAllErrorLogs()
}
