package com.example.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "plugin_repositories")
data class PluginRepositoryEntity(
  @PrimaryKey val id: String,
  val name: String,
  val owner: String,
  val manifestUrl: String,
  val trustTier: String,
  val syncStatus: String,
  val schemaVersion: String,
  val description: String,
  val pluginCount: Int,
  val isOfficialStremo: Boolean,
  val isAutoDiscoveryEnabled: Boolean = true,
  val lastSyncedAtMillis: Long? = null,
  val lastLatencyMs: Long? = null,
  val lastErrorMessage: String? = null,
  val isCustomAdded: Boolean = false,
)
