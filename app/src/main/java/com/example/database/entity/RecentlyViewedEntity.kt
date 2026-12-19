package com.example.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "recently_viewed")
data class RecentlyViewedEntity(
  @PrimaryKey val mediaId: String,
  val viewedAtMillis: Long,
  val viewCount: Int = 1,
)
