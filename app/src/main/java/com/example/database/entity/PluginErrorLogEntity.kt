package com.example.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "plugin_error_logs")
data class PluginErrorLogEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val pluginId: String?,
  val repositoryId: String?,
  val source: String,
  val message: String,
  val severity: String,
  val createdAtMillis: Long,
)
