package com.example.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.example.database.dao.MediaDao
import com.example.database.dao.PlaybackDao
import com.example.database.dao.PluginDao
import com.example.database.dao.PreferencesDao
import com.example.database.dao.ProviderSourceDao
import com.example.database.entity.MediaEntity
import com.example.database.entity.PlaybackProgressEntity
import com.example.database.entity.PluginEntity
import com.example.database.entity.PluginErrorLogEntity
import com.example.database.entity.PluginRepositoryEntity
import com.example.database.entity.ProviderSourceEntity
import com.example.database.entity.RecentlyViewedEntity
import com.example.database.entity.SeriesEpisodeEntity
import com.example.database.entity.SeriesSeasonEntity
import com.example.database.entity.UserPreferenceEntity

@Database(
  entities = [
    MediaEntity::class,
    RecentlyViewedEntity::class,
    SeriesSeasonEntity::class,
    SeriesEpisodeEntity::class,
    PluginEntity::class,
    PluginRepositoryEntity::class,
    PluginErrorLogEntity::class,
    UserPreferenceEntity::class,
    PlaybackProgressEntity::class,
    ProviderSourceEntity::class,
  ],
  version = 5,
  exportSchema = false,
)
abstract class StremoDatabase : RoomDatabase() {
  abstract fun mediaDao(): MediaDao
  abstract fun pluginDao(): PluginDao
  abstract fun preferencesDao(): PreferencesDao
  abstract fun playbackDao(): PlaybackDao
  abstract fun providerSourceDao(): ProviderSourceDao
}
