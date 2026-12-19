package com.example.data.repository

import com.example.data.mapper.EntityMappers
import com.example.data.mapper.EntityMappers.toDomain
import com.example.data.seed.SamplePluginData
import com.example.database.dao.PluginDao
import com.example.database.entity.PluginEntity
import com.example.database.entity.PluginErrorLogEntity
import com.example.database.entity.PluginRepositoryEntity
import com.example.domain.model.Plugin
import com.example.domain.model.PluginAvailabilityResult
import com.example.domain.model.PluginCategory
import com.example.domain.model.PluginConfigField
import com.example.domain.model.PluginConfiguration
import com.example.domain.model.PluginErrorReport
import com.example.domain.model.PluginErrorSeverity
import com.example.domain.model.PluginInstallState
import com.example.domain.model.PluginRepository
import com.example.domain.model.PluginStatus
import com.example.domain.model.PluginVersion
import com.example.domain.model.RepositoryConnectivityResult
import com.example.domain.model.RepositorySyncStatus
import com.example.domain.model.RepositoryTrustTier
import com.example.domain.model.StremoPluginManifestEntry
import com.example.domain.model.StremoRepositoryManifest
import com.example.domain.repository.AddRepositoryResult
import com.example.domain.repository.PluginRepositoryStore
import com.example.plugin.ManifestFetchResult
import com.example.plugin.PluginManifestClient
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Singleton
class PluginRepositoryStoreImpl @Inject constructor(
  private val pluginDao: PluginDao,
  private val manifestClient: PluginManifestClient,
) : PluginRepositoryStore {
  private val seedMutex = Mutex()
  private val syncMutex = Mutex()

  override fun observeRepositories(): Flow<List<PluginRepository>> =
    pluginDao.observeRepositories().map { list -> list.map { it.toDomain() } }

  override fun observePlugins(): Flow<List<Plugin>> =
    pluginDao.observePlugins().map { list -> list.map { it.toDomain() } }

  override fun observePluginById(pluginId: String): Flow<Plugin?> =
    pluginDao.observePluginById(pluginId).map { it?.toDomain() }

  override fun observeErrorLogs(): Flow<List<PluginErrorReport>> =
    pluginDao.observeErrorLogs().map { list -> list.map { it.toDomain() } }

  override fun observeErrorLogsForPlugin(pluginId: String): Flow<List<PluginErrorReport>> =
    pluginDao.observeErrorLogsForPlugin(pluginId).map { list -> list.map { it.toDomain() } }

  override suspend fun installPlugin(pluginId: String) {
    val entity = pluginDao.getPluginByIdOnce(pluginId) ?: return
    if (!entity.authorizedIntegration) {
      reportPluginError(
        pluginId = pluginId,
        repositoryId = entity.repositoryId,
        source = "Policy Guard",
        message = "Blocked install of '${entity.name}': only authorized integrations are allowed.",
        severity = PluginErrorSeverity.CRITICAL,
      )
      return
    }
    val nextStatus =
      if (entity.status == PluginStatus.PHASE_LOCKED.name) PluginStatus.PHASE_LOCKED.name
      else PluginStatus.ACTIVE.name
    pluginDao.updatePluginState(
      pluginId = pluginId,
      installState = PluginInstallState.INSTALLED.name,
      status = nextStatus,
    )
  }

  override suspend fun updatePlugin(pluginId: String) {
    val entity = pluginDao.getPluginByIdOnce(pluginId) ?: return
    val availMajor = entity.availableMajor ?: return
    val availMinor = entity.availableMinor ?: return
    val availPatch = entity.availablePatch ?: return

    val updatedConfigJson =
      mergeConfigFields(
        existingConfigJson = entity.configurationJson,
        defaultConfigJson = entity.defaultConfigJson,
        pluginId = pluginId,
      )
    val nextStatus =
      if (entity.status == PluginStatus.DISABLED.name) PluginStatus.DISABLED.name
      else if (entity.status == PluginStatus.PHASE_LOCKED.name) PluginStatus.PHASE_LOCKED.name
      else PluginStatus.ACTIVE.name

    pluginDao.applyPluginUpdate(
      pluginId = pluginId,
      major = availMajor,
      minor = availMinor,
      patch = availPatch,
      preReleaseTag = entity.availablePreReleaseTag,
      status = nextStatus,
      installState = PluginInstallState.INSTALLED.name,
      configJson = updatedConfigJson,
      defaultConfigJson = entity.defaultConfigJson,
    )
  }

  override suspend fun uninstallPlugin(pluginId: String) {
    val entity = pluginDao.getPluginByIdOnce(pluginId) ?: return
    val nextStatus =
      if (entity.status == PluginStatus.PHASE_LOCKED.name) PluginStatus.PHASE_LOCKED.name
      else PluginStatus.AVAILABLE.name
    pluginDao.updatePluginState(
      pluginId = pluginId,
      installState = PluginInstallState.NOT_INSTALLED.name,
      status = nextStatus,
    )
  }

  override suspend fun toggleInstallState(pluginId: String) {
    val entity = pluginDao.getPluginByIdOnce(pluginId) ?: return
    val currentInstall =
      runCatching { PluginInstallState.valueOf(entity.installState) }
        .getOrDefault(PluginInstallState.NOT_INSTALLED)
    if (currentInstall == PluginInstallState.INSTALLED) {
      uninstallPlugin(pluginId)
    } else {
      installPlugin(pluginId)
    }
  }

  override suspend fun toggleEnabledStatus(pluginId: String) {
    val entity = pluginDao.getPluginByIdOnce(pluginId) ?: return
    val currentInstall =
      runCatching { PluginInstallState.valueOf(entity.installState) }
        .getOrDefault(PluginInstallState.NOT_INSTALLED)
    if (currentInstall != PluginInstallState.INSTALLED) return

    val currentStatus =
      runCatching { PluginStatus.valueOf(entity.status) }.getOrDefault(PluginStatus.DISABLED)
    val nextStatus =
      when (currentStatus) {
        PluginStatus.ACTIVE -> PluginStatus.DISABLED
        PluginStatus.DISABLED,
        PluginStatus.UPDATE_AVAILABLE,
        PluginStatus.ERROR -> PluginStatus.ACTIVE
        else -> currentStatus
      }
    pluginDao.updatePluginState(
      pluginId = pluginId,
      installState = currentInstall.name,
      status = nextStatus.name,
    )
  }

  override suspend fun updateBooleanField(pluginId: String, key: String, value: Boolean) {
    val domain = pluginDao.getPluginByIdOnce(pluginId)?.toDomain() ?: return
    val updatedFields =
      domain.configuration.fields.map { field ->
        if (field is PluginConfigField.ToggleField && field.key == key) {
          field.copy(enabled = value)
        } else {
          field
        }
      }
    val updatedJson = EntityMappers.encodeConfig(domain.configuration.copy(fields = updatedFields))
    pluginDao.updateConfigurationJson(pluginId, updatedJson)
  }

  override suspend fun updateSelectField(pluginId: String, key: String, option: String) {
    val domain = pluginDao.getPluginByIdOnce(pluginId)?.toDomain() ?: return
    val updatedFields =
      domain.configuration.fields.map { field ->
        if (field is PluginConfigField.SelectField && field.key == key && option in field.options) {
          field.copy(selectedOption = option)
        } else {
          field
        }
      }
    val updatedJson = EntityMappers.encodeConfig(domain.configuration.copy(fields = updatedFields))
    pluginDao.updateConfigurationJson(pluginId, updatedJson)
  }

  override suspend fun updateTextField(pluginId: String, key: String, value: String) {
    val domain = pluginDao.getPluginByIdOnce(pluginId)?.toDomain() ?: return
    val updatedFields =
      domain.configuration.fields.map { field ->
        if (field is PluginConfigField.TextField && field.key == key) {
          field.copy(value = value)
        } else {
          field
        }
      }
    val updatedJson = EntityMappers.encodeConfig(domain.configuration.copy(fields = updatedFields))
    pluginDao.updateConfigurationJson(pluginId, updatedJson)
  }

  override suspend fun resetConfiguration(pluginId: String) {
    val entity = pluginDao.getPluginByIdOnce(pluginId) ?: return
    val fallbackJson =
      entity.defaultConfigJson.ifBlank {
        SamplePluginData.createSeedPlugins().firstOrNull { it.id == pluginId }?.configurationJson
          ?: return
      }
    pluginDao.updateConfigurationJson(pluginId, fallbackJson)
  }

  override suspend fun discoverAndRefreshAll(): Int =
    syncMutex.withLock {
      ensureSeededInternal()
      val repos = pluginDao.getAllRepositoriesOnce()
      var totalDiscovered = 0

      // Ensure bundled official & partner manifests are discovered automatically
      val defaultUrls =
        listOf(
          SamplePluginData.OFFICIAL_MANIFEST_ASSET_URL,
          SamplePluginData.PARTNERS_MANIFEST_ASSET_URL,
        )
      defaultUrls.forEach { assetUrl ->
        if (repos.none { it.manifestUrl == assetUrl }) {
          val fetchResult = manifestClient.fetchAndValidateManifest(assetUrl)
          if (fetchResult is ManifestFetchResult.Success) {
            totalDiscovered += persistManifest(fetchResult, isCustom = false, existingRepo = null)
          }
        }
      }

      pluginDao.getAllRepositoriesOnce().filter { it.isAutoDiscoveryEnabled }.forEach { repo ->
        val result = syncRepositoryInternal(repo)
        if (result.isManifestValid) {
          totalDiscovered += result.discoveredPluginCount
        }
      }
      totalDiscovered
    }

  override suspend fun refreshRepository(repositoryId: String): RepositoryConnectivityResult =
    syncMutex.withLock {
      val repo = pluginDao.getRepositoryByIdOnce(repositoryId)
        ?: return@withLock RepositoryConnectivityResult(
          repositoryId = repositoryId,
          manifestUrl = "",
          isReachable = false,
          isManifestValid = false,
          latencyMs = 0L,
          httpStatusCode = null,
          discoveredPluginCount = 0,
          availablePluginCount = 0,
          message = "Repository not found.",
          checkedAtMillis = System.currentTimeMillis(),
        )
      syncRepositoryInternal(repo)
    }

  override suspend fun addRepositoryByUrl(rawUrl: String): AddRepositoryResult =
    syncMutex.withLock {
      val fetchResult = manifestClient.fetchAndValidateManifest(rawUrl)
      val now = System.currentTimeMillis()
      when (fetchResult) {
        is ManifestFetchResult.Failure -> {
          reportPluginErrorInternal(
            pluginId = null,
            repositoryId = null,
            source = "Add Repository",
            message = "Rejected '${fetchResult.normalizedUrl}': ${fetchResult.reason}",
            severity = PluginErrorSeverity.CRITICAL,
            timestamp = now,
          )
          AddRepositoryResult.Rejected(fetchResult.reason)
        }
        is ManifestFetchResult.Success -> {
          val existingByUrl = pluginDao.getRepositoryByUrlOnce(fetchResult.normalizedUrl)
          val existingById = pluginDao.getRepositoryByIdOnce(fetchResult.manifest.repositoryId)
          val targetRepo = existingByUrl ?: existingById
          val isOfficial = targetRepo?.isOfficialStremo ?: false
          val count =
            persistManifest(
              fetchResult = fetchResult,
              isCustom = !(targetRepo != null && !targetRepo.isCustomAdded),
              existingRepo = targetRepo,
              isOfficialOverride = isOfficial,
            )
          val savedRepo =
            pluginDao.getRepositoryByIdOnce(fetchResult.manifest.repositoryId)?.toDomain()
              ?: return@withLock AddRepositoryResult.Rejected("Failed to persist repository.")
          AddRepositoryResult.Added(repository = savedRepo, discoveredPlugins = count)
        }
      }
    }

  override suspend fun removeRepository(repositoryId: String) {
    syncMutex.withLock {
      val repo = pluginDao.getRepositoryByIdOnce(repositoryId) ?: return@withLock
      if (repo.isOfficialStremo) return@withLock
      pluginDao.deletePluginsByRepository(repositoryId)
      pluginDao.deleteRepositoryById(repositoryId)
    }
  }

  override suspend fun setRepositoryAutoDiscovery(repositoryId: String, enabled: Boolean) {
    pluginDao.updateRepositoryAutoDiscovery(repositoryId, enabled)
  }

  override suspend fun testRepositoryConnectivity(repositoryId: String): RepositoryConnectivityResult =
    syncMutex.withLock {
      val repo = pluginDao.getRepositoryByIdOnce(repositoryId)
        ?: return@withLock RepositoryConnectivityResult(
          repositoryId = repositoryId,
          manifestUrl = "",
          isReachable = false,
          isManifestValid = false,
          latencyMs = 0L,
          httpStatusCode = null,
          discoveredPluginCount = 0,
          availablePluginCount = 0,
          message = "Repository not found.",
          checkedAtMillis = System.currentTimeMillis(),
        )
      syncRepositoryInternal(repo)
    }

  override suspend fun testPluginAvailability(pluginId: String): PluginAvailabilityResult {
    val entity = pluginDao.getPluginByIdOnce(pluginId)
      ?: return PluginAvailabilityResult(
        pluginId = pluginId,
        isAvailable = false,
        latencyMs = 0L,
        statusCode = null,
        message = "Plugin '$pluginId' not found.",
        checkedAtMillis = System.currentTimeMillis(),
      )
    val now = System.currentTimeMillis()
    val check = manifestClient.checkEndpointAvailability(entity.endpointUrl)

    val currentInstall =
      runCatching { PluginInstallState.valueOf(entity.installState) }
        .getOrDefault(PluginInstallState.NOT_INSTALLED)
    val nextStatus =
      when {
        !check.isAvailable -> PluginStatus.ERROR.name
        entity.status == PluginStatus.PHASE_LOCKED.name -> PluginStatus.PHASE_LOCKED.name
        entity.availableMajor != null && currentInstall == PluginInstallState.INSTALLED ->
          PluginStatus.UPDATE_AVAILABLE.name
        currentInstall == PluginInstallState.INSTALLED && entity.status == PluginStatus.ERROR.name ->
          PluginStatus.ACTIVE.name
        currentInstall == PluginInstallState.NOT_INSTALLED && entity.status == PluginStatus.ERROR.name ->
          PluginStatus.AVAILABLE.name
        else -> entity.status
      }

    pluginDao.updatePluginAvailabilityResult(
      pluginId = pluginId,
      errorMessage = if (check.isAvailable) null else check.message,
      checkedAtMillis = now,
      status = nextStatus,
    )

    if (!check.isAvailable) {
      reportPluginErrorInternal(
        pluginId = pluginId,
        repositoryId = entity.repositoryId,
        source = "Availability Probe",
        message = check.message,
        severity = PluginErrorSeverity.ERROR,
        timestamp = now,
      )
    }

    return PluginAvailabilityResult(
      pluginId = pluginId,
      isAvailable = check.isAvailable,
      latencyMs = check.latencyMs,
      statusCode = check.statusCode,
      message = check.message,
      checkedAtMillis = now,
    )
  }

  override suspend fun reportPluginError(
    pluginId: String?,
    repositoryId: String?,
    source: String,
    message: String,
    severity: PluginErrorSeverity,
  ) {
    reportPluginErrorInternal(
      pluginId = pluginId,
      repositoryId = repositoryId,
      source = source,
      message = message,
      severity = severity,
      timestamp = System.currentTimeMillis(),
    )
  }

  override suspend fun clearPluginErrors(pluginId: String?) {
    if (pluginId == null) {
      pluginDao.clearAllErrorLogs()
    } else {
      pluginDao.clearErrorLogsForPlugin(pluginId)
      val entity = pluginDao.getPluginByIdOnce(pluginId)
      if (entity != null) {
        val currentInstall =
          runCatching { PluginInstallState.valueOf(entity.installState) }
            .getOrDefault(PluginInstallState.NOT_INSTALLED)
        val recoveredStatus =
          if (entity.status == PluginStatus.ERROR.name) {
            if (currentInstall == PluginInstallState.INSTALLED) PluginStatus.ACTIVE.name
            else PluginStatus.AVAILABLE.name
          } else {
            entity.status
          }
        pluginDao.updatePluginAvailabilityResult(
          pluginId = pluginId,
          errorMessage = null,
          checkedAtMillis = System.currentTimeMillis(),
          status = recoveredStatus,
        )
      }
    }
  }

  override suspend fun ensureSeeded() {
    seedMutex.withLock {
      ensureSeededInternal()
    }
  }

  private suspend fun ensureSeededInternal() {
    if (pluginDao.countRepositories() == 0) {
      pluginDao.insertRepositories(SamplePluginData.createSeedRepositories())
    }
    if (pluginDao.countPlugins() == 0) {
      pluginDao.insertPlugins(SamplePluginData.createSeedPlugins())
    }
  }

  private suspend fun syncRepositoryInternal(repo: PluginRepositoryEntity): RepositoryConnectivityResult {
    val now = System.currentTimeMillis()
    val fetchResult = manifestClient.fetchAndValidateManifest(repo.manifestUrl)
    return when (fetchResult) {
      is ManifestFetchResult.Success -> {
        val pluginCount =
          persistManifest(
            fetchResult = fetchResult,
            isCustom = repo.isCustomAdded,
            existingRepo = repo,
          )
        RepositoryConnectivityResult(
          repositoryId = repo.id,
          manifestUrl = fetchResult.normalizedUrl,
          isReachable = true,
          isManifestValid = true,
          latencyMs = fetchResult.latencyMs,
          httpStatusCode = fetchResult.httpStatusCode,
          discoveredPluginCount = pluginCount,
          availablePluginCount = fetchResult.manifest.plugins.size,
          message =
            "Verified ${fetchResult.manifest.plugins.size} authorized plugins (${fetchResult.latencyMs}ms).",
          checkedAtMillis = now,
        )
      }
      is ManifestFetchResult.Failure -> {
        val nextSyncStatus =
          if (fetchResult.isNetworkError) RepositorySyncStatus.OFFLINE.name
          else RepositorySyncStatus.VALIDATION_ERROR.name
        pluginDao.updateRepositorySyncState(
          repoId = repo.id,
          syncStatus = nextSyncStatus,
          syncedAtMillis = now,
          latencyMs = fetchResult.latencyMs,
          errorMessage = fetchResult.reason,
          pluginCount = repo.pluginCount,
        )
        reportPluginErrorInternal(
          pluginId = null,
          repositoryId = repo.id,
          source = "Repository Sync (${repo.name})",
          message = fetchResult.reason,
          severity =
            if (fetchResult.isNetworkError) PluginErrorSeverity.WARNING
            else PluginErrorSeverity.ERROR,
          timestamp = now,
        )
        RepositoryConnectivityResult(
          repositoryId = repo.id,
          manifestUrl = fetchResult.normalizedUrl,
          isReachable = !fetchResult.isNetworkError,
          isManifestValid = false,
          latencyMs = fetchResult.latencyMs,
          httpStatusCode = fetchResult.httpStatusCode,
          discoveredPluginCount = 0,
          availablePluginCount = 0,
          message = fetchResult.reason,
          checkedAtMillis = now,
        )
      }
    }
  }

  private suspend fun persistManifest(
    fetchResult: ManifestFetchResult.Success,
    isCustom: Boolean,
    existingRepo: PluginRepositoryEntity?,
    isOfficialOverride: Boolean = existingRepo?.isOfficialStremo ?: false,
  ): Int {
    val now = System.currentTimeMillis()
    val manifest = fetchResult.manifest
    val repoId = existingRepo?.id ?: manifest.repositoryId
    val parsedTier =
      runCatching { RepositoryTrustTier.valueOf(manifest.trustTier) }
        .getOrDefault(
          if (isCustom) RepositoryTrustTier.COMMUNITY_STAGED
          else RepositoryTrustTier.VERIFIED_PARTNER
        )
    val repoEntity =
      PluginRepositoryEntity(
        id = repoId,
        name = manifest.name.ifBlank { existingRepo?.name ?: manifest.repositoryId },
        owner = manifest.publisher,
        manifestUrl = fetchResult.normalizedUrl,
        trustTier =
          if (isOfficialOverride) RepositoryTrustTier.OFFICIAL_STREMO.name else parsedTier.name,
        syncStatus = RepositorySyncStatus.SYNCED.name,
        schemaVersion = manifest.schemaVersion,
        description =
          manifest.description.ifBlank {
            existingRepo?.description ?: "Validated STREMO JSON plugin repository."
          },
        pluginCount = manifest.plugins.size,
        isOfficialStremo = isOfficialOverride,
        isAutoDiscoveryEnabled = existingRepo?.isAutoDiscoveryEnabled ?: true,
        lastSyncedAtMillis = now,
        lastLatencyMs = fetchResult.latencyMs,
        lastErrorMessage = null,
        isCustomAdded = isCustom,
      )
    pluginDao.insertRepositories(listOf(repoEntity))

    val existingById = pluginDao.getPluginsByRepositoryOnce(repoId).associateBy { it.id }
    val mergedEntities =
      manifest.plugins.map { entry ->
        mergeManifestEntry(
          manifest = manifest,
          repoId = repoId,
          entry = entry,
          existing = existingById[entry.id] ?: pluginDao.getPluginByIdOnce(entry.id),
        )
      }
    pluginDao.insertPlugins(mergedEntities)
    return mergedEntities.count { existingById[it.id] == null }
  }

  private fun mergeManifestEntry(
    manifest: StremoRepositoryManifest,
    repoId: String,
    entry: StremoPluginManifestEntry,
    existing: PluginEntity?,
  ): PluginEntity {
    val defaultConfigJson =
      EntityMappers.encodeConfig(entry.defaultConfig.copy(pluginId = entry.id))

    if (existing == null) {
      val initialStatus =
        if (entry.playbackDeferred) PluginStatus.PHASE_LOCKED.name else PluginStatus.AVAILABLE.name
      return PluginEntity(
        id = entry.id,
        name = entry.name,
        summary = entry.summary,
        author = entry.author,
        versionMajor = entry.version.major,
        versionMinor = entry.version.minor,
        versionPatch = entry.version.patch,
        preReleaseTag = entry.version.preReleaseTag,
        category =
          runCatching { PluginCategory.valueOf(entry.category).name }
            .getOrDefault(PluginCategory.UTILITY.name),
        status = initialStatus,
        installState = PluginInstallState.NOT_INSTALLED.name,
        repositoryId = repoId,
        manifestSchemaVersion = manifest.schemaVersion,
        capabilitiesCsv = entry.capabilities.joinToString("|"),
        configurationJson = defaultConfigJson,
        defaultConfigJson = defaultConfigJson,
        isPhase1Executable = false,
        availableMajor = null,
        availableMinor = null,
        availablePatch = null,
        availablePreReleaseTag = null,
        logoUrl = entry.logoUrl,
        accentColorHex = entry.accentColorHex,
        endpointUrl = entry.endpointUrl,
        authorizedIntegration = entry.authorizedIntegration,
      )
    }

    val currentInstall =
      runCatching { PluginInstallState.valueOf(existing.installState) }
        .getOrDefault(PluginInstallState.NOT_INSTALLED)
    val installedVersion =
      PluginVersion(
        major = existing.versionMajor,
        minor = existing.versionMinor,
        patch = existing.versionPatch,
        preReleaseTag = existing.preReleaseTag,
      )
    val hasNewerVersion = entry.version > installedVersion

    return if (currentInstall == PluginInstallState.INSTALLED) {
      val nextStatus =
        when {
          hasNewerVersion -> PluginStatus.UPDATE_AVAILABLE.name
          existing.status == PluginStatus.DISABLED.name -> PluginStatus.DISABLED.name
          entry.playbackDeferred -> PluginStatus.PHASE_LOCKED.name
          else -> PluginStatus.ACTIVE.name
        }
      existing.copy(
        name = entry.name,
        summary = entry.summary,
        author = entry.author,
        category =
          runCatching { PluginCategory.valueOf(entry.category).name }
            .getOrDefault(existing.category),
        status = nextStatus,
        manifestSchemaVersion = manifest.schemaVersion,
        capabilitiesCsv = entry.capabilities.joinToString("|"),
        defaultConfigJson = defaultConfigJson,
        availableMajor = if (hasNewerVersion) entry.version.major else null,
        availableMinor = if (hasNewerVersion) entry.version.minor else null,
        availablePatch = if (hasNewerVersion) entry.version.patch else null,
        availablePreReleaseTag = if (hasNewerVersion) entry.version.preReleaseTag else null,
        logoUrl = entry.logoUrl ?: existing.logoUrl,
        accentColorHex = entry.accentColorHex ?: existing.accentColorHex,
        endpointUrl = entry.endpointUrl ?: existing.endpointUrl,
        authorizedIntegration = entry.authorizedIntegration,
      )
    } else {
      // Not installed yet: adopt latest manifest version & defaults cleanly
      val nextStatus =
        if (entry.playbackDeferred) PluginStatus.PHASE_LOCKED.name else PluginStatus.AVAILABLE.name
      existing.copy(
        name = entry.name,
        summary = entry.summary,
        author = entry.author,
        versionMajor = entry.version.major,
        versionMinor = entry.version.minor,
        versionPatch = entry.version.patch,
        preReleaseTag = entry.version.preReleaseTag,
        category =
          runCatching { PluginCategory.valueOf(entry.category).name }
            .getOrDefault(existing.category),
        status = nextStatus,
        manifestSchemaVersion = manifest.schemaVersion,
        capabilitiesCsv = entry.capabilities.joinToString("|"),
        configurationJson =
          mergeConfigFields(
            existingConfigJson = existing.configurationJson,
            defaultConfigJson = defaultConfigJson,
            pluginId = entry.id,
          ),
        defaultConfigJson = defaultConfigJson,
        availableMajor = null,
        availableMinor = null,
        availablePatch = null,
        availablePreReleaseTag = null,
        logoUrl = entry.logoUrl ?: existing.logoUrl,
        accentColorHex = entry.accentColorHex ?: existing.accentColorHex,
        endpointUrl = entry.endpointUrl ?: existing.endpointUrl,
        authorizedIntegration = entry.authorizedIntegration,
      )
    }
  }

  private fun mergeConfigFields(
    existingConfigJson: String,
    defaultConfigJson: String,
    pluginId: String,
  ): String {
    val existing =
      runCatching { EntityMappers.json.decodeFromString<PluginConfiguration>(existingConfigJson) }
        .getOrNull()
    val defaults =
      runCatching { EntityMappers.json.decodeFromString<PluginConfiguration>(defaultConfigJson) }
        .getOrNull() ?: return existingConfigJson
    if (existing == null) return defaultConfigJson

    val existingMap = existing.fields.associateBy { it.key }
    val mergedFields =
      defaults.fields.map { defaultField ->
        val prev = existingMap[defaultField.key]
        when {
          defaultField is PluginConfigField.ToggleField && prev is PluginConfigField.ToggleField ->
            defaultField.copy(enabled = prev.enabled)
          defaultField is PluginConfigField.SelectField &&
            prev is PluginConfigField.SelectField &&
            prev.selectedOption in defaultField.options ->
            defaultField.copy(selectedOption = prev.selectedOption)
          defaultField is PluginConfigField.TextField && prev is PluginConfigField.TextField ->
            defaultField.copy(value = prev.value)
          else -> defaultField
        }
      }
    return EntityMappers.encodeConfig(defaults.copy(pluginId = pluginId, fields = mergedFields))
  }

  private suspend fun reportPluginErrorInternal(
    pluginId: String?,
    repositoryId: String?,
    source: String,
    message: String,
    severity: PluginErrorSeverity,
    timestamp: Long,
  ) {
    pluginDao.insertErrorLog(
      PluginErrorLogEntity(
        pluginId = pluginId,
        repositoryId = repositoryId,
        source = source,
        message = message,
        severity = severity.name,
        createdAtMillis = timestamp,
      )
    )
  }
}
