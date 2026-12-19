package com.example.data.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.database.StremoDatabase
import com.example.database.dao.MediaDao
import com.example.database.dao.PlaybackDao
import com.example.database.dao.PluginDao
import com.example.database.dao.PreferencesDao
import com.example.database.dao.ProviderSourceDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
  val MIGRATION_1_2 =
    object : Migration(1, 2) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE media_items ADD COLUMN tmdbId INTEGER")
        db.execSQL("ALTER TABLE media_items ADD COLUMN releaseDate TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE media_items ADD COLUMN voteCount INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE media_items ADD COLUMN popularity REAL NOT NULL DEFAULT 0.0")
        db.execSQL("ALTER TABLE media_items ADD COLUMN castJson TEXT NOT NULL DEFAULT '[]'")
        db.execSQL("ALTER TABLE media_items ADD COLUMN posterUrl TEXT")
        db.execSQL("ALTER TABLE media_items ADD COLUMN backdropUrl TEXT")
        db.execSQL("ALTER TABLE media_items ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE media_items ADD COLUMN isInWatchlist INTEGER NOT NULL DEFAULT 0")
        db.execSQL("UPDATE media_items SET isInWatchlist = isInLibrary")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS recently_viewed (
            mediaId TEXT NOT NULL PRIMARY KEY,
            viewedAtMillis INTEGER NOT NULL,
            viewCount INTEGER NOT NULL DEFAULT 1
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS series_seasons (
            seriesId TEXT NOT NULL,
            seasonNumber INTEGER NOT NULL,
            name TEXT NOT NULL,
            overview TEXT NOT NULL,
            posterUrl TEXT,
            airDate TEXT NOT NULL,
            episodeCount INTEGER NOT NULL,
            PRIMARY KEY(seriesId, seasonNumber)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS series_episodes (
            id TEXT NOT NULL PRIMARY KEY,
            seriesId TEXT NOT NULL,
            seasonNumber INTEGER NOT NULL,
            episodeNumber INTEGER NOT NULL,
            name TEXT NOT NULL,
            overview TEXT NOT NULL,
            stillUrl TEXT,
            airDate TEXT NOT NULL,
            runtimeMinutes INTEGER NOT NULL,
            rating REAL NOT NULL
          )
          """.trimIndent()
        )
      }
    }

  val MIGRATION_2_3 =
    object : Migration(2, 3) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE plugins ADD COLUMN defaultConfigJson TEXT NOT NULL DEFAULT ''")
        db.execSQL("UPDATE plugins SET defaultConfigJson = configurationJson WHERE defaultConfigJson = ''")
        db.execSQL("ALTER TABLE plugins ADD COLUMN availableMajor INTEGER")
        db.execSQL("ALTER TABLE plugins ADD COLUMN availableMinor INTEGER")
        db.execSQL("ALTER TABLE plugins ADD COLUMN availablePatch INTEGER")
        db.execSQL("ALTER TABLE plugins ADD COLUMN availablePreReleaseTag TEXT")
        db.execSQL("ALTER TABLE plugins ADD COLUMN logoUrl TEXT")
        db.execSQL("ALTER TABLE plugins ADD COLUMN accentColorHex TEXT")
        db.execSQL("ALTER TABLE plugins ADD COLUMN endpointUrl TEXT")
        db.execSQL("ALTER TABLE plugins ADD COLUMN authorizedIntegration INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE plugins ADD COLUMN lastErrorMessage TEXT")
        db.execSQL("ALTER TABLE plugins ADD COLUMN lastCheckedAtMillis INTEGER")

        db.execSQL("ALTER TABLE plugin_repositories ADD COLUMN isAutoDiscoveryEnabled INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE plugin_repositories ADD COLUMN lastSyncedAtMillis INTEGER")
        db.execSQL("ALTER TABLE plugin_repositories ADD COLUMN lastLatencyMs INTEGER")
        db.execSQL("ALTER TABLE plugin_repositories ADD COLUMN lastErrorMessage TEXT")
        db.execSQL("ALTER TABLE plugin_repositories ADD COLUMN isCustomAdded INTEGER NOT NULL DEFAULT 0")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS plugin_error_logs (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            pluginId TEXT,
            repositoryId TEXT,
            source TEXT NOT NULL,
            message TEXT NOT NULL,
            severity TEXT NOT NULL,
            createdAtMillis INTEGER NOT NULL
          )
          """.trimIndent()
        )
      }
    }

  val MIGRATION_3_4 =
    object : Migration(3, 4) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS playback_progress (
            progressKey TEXT NOT NULL PRIMARY KEY,
            mediaId TEXT NOT NULL,
            seasonNumber INTEGER,
            episodeNumber INTEGER,
            episodeTitle TEXT,
            positionMs INTEGER NOT NULL,
            durationMs INTEGER NOT NULL,
            completed INTEGER NOT NULL DEFAULT 0,
            sourcePluginId TEXT,
            sourcePluginName TEXT,
            lastStreamUrl TEXT,
            lastFormat TEXT NOT NULL DEFAULT 'AUTO',
            updatedAtMillis INTEGER NOT NULL
          )
          """.trimIndent()
        )
      }
    }

  val MIGRATION_4_5 =
    object : Migration(4, 5) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS provider_sources (
            id TEXT NOT NULL PRIMARY KEY,
            mediaId TEXT NOT NULL,
            seasonNumber INTEGER,
            episodeNumber INTEGER,
            providerPluginId TEXT NOT NULL,
            providerName TEXT NOT NULL,
            label TEXT NOT NULL,
            streamUrl TEXT NOT NULL,
            format TEXT NOT NULL DEFAULT 'AUTO',
            qualityLabel TEXT NOT NULL DEFAULT 'Auto',
            audioLanguagesCsv TEXT NOT NULL DEFAULT '',
            subtitlesJson TEXT NOT NULL DEFAULT '[]',
            isAuthorized INTEGER NOT NULL DEFAULT 1,
            updatedAtMillis INTEGER NOT NULL DEFAULT 0
          )
          """.trimIndent()
        )
      }
    }

  @Provides
  @Singleton
  fun provideStremoDatabase(@ApplicationContext context: Context): StremoDatabase {
    return Room.databaseBuilder(
      context,
      StremoDatabase::class.java,
      "stremo_foundation.db",
    )
      .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
      .build()
  }

  @Provides fun provideMediaDao(db: StremoDatabase): MediaDao = db.mediaDao()

  @Provides fun providePluginDao(db: StremoDatabase): PluginDao = db.pluginDao()

  @Provides fun providePreferencesDao(db: StremoDatabase): PreferencesDao = db.preferencesDao()

  @Provides fun providePlaybackDao(db: StremoDatabase): PlaybackDao = db.playbackDao()

  @Provides fun provideProviderSourceDao(db: StremoDatabase): ProviderSourceDao = db.providerSourceDao()
}
