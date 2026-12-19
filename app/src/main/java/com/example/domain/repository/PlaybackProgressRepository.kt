package com.example.domain.repository

import com.example.domain.model.PlaybackProgress
import com.example.domain.model.StreamFormat
import kotlinx.coroutines.flow.Flow

interface PlaybackProgressRepository {
  fun observeProgress(progressKey: String): Flow<PlaybackProgress?>
  fun observeProgressForMedia(mediaId: String): Flow<List<PlaybackProgress>>
  fun observeResumeHistory(): Flow<List<PlaybackProgress>>
  suspend fun getProgressOnce(progressKey: String): PlaybackProgress?

  suspend fun saveProgress(
    mediaId: String,
    seasonNumber: Int?,
    episodeNumber: Int?,
    episodeTitle: String?,
    positionMs: Long,
    durationMs: Long,
    sourcePluginId: String?,
    sourcePluginName: String?,
    lastStreamUrl: String?,
    lastFormat: StreamFormat,
  )

  suspend fun markCompleted(
    mediaId: String,
    seasonNumber: Int?,
    episodeNumber: Int?,
    episodeTitle: String?,
    durationMs: Long,
  )

  suspend fun clearProgress(progressKey: String)

  companion object {
    fun buildProgressKey(mediaId: String, seasonNumber: Int?, episodeNumber: Int?): String =
      if (seasonNumber != null && episodeNumber != null) {
        "${mediaId}_s${seasonNumber}_e${episodeNumber}"
      } else {
        mediaId
      }
  }
}
