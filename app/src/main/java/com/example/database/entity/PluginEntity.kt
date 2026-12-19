package com.example.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "plugins")
data class PluginEntity(
  @PrimaryKey val id: String,
  val name: String,
  val summary: String,
  val author: String,
  val versionMajor: Int,
  val versionMinor: Int,
  val versionPatch: Int,
  val preReleaseTag: String?,
  val category: String,
  val status: String,
  val installState: String,
  val repositoryId: String,
  val manifestSchemaVersion: String,
  val capabilitiesCsv: String,
  val configurationJson: String,
  val isPhase1Executable: Boolean,
  val defaultConfigJson: String = configurationJson,
  val availableMajor: Int? = null,
  val availableMinor: Int? = null,
  val availablePatch: Int? = null,
  val availablePreReleaseTag: String? = null,
  val logoUrl: String? = null,
  val accentColorHex: String? = null,
  val endpointUrl: String? = null,
  val authorizedIntegration: Boolean = true,
  val lastErrorMessage: String? = null,
  val lastCheckedAtMillis: Long? = null,
)
