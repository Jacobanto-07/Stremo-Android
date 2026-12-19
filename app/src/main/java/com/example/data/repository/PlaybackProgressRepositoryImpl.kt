package com.example.data.repository

import com.example.data.mapper.EntityMappers.toDomain
import com.example.database.dao.PlaybackDao
import com.example.database.entity.PlaybackProgressEntity
import com.example.domain.model.PlaybackProgress
import com.example.domain.model.StreamFormat
import com.example.domain.repository.PlaybackProgressRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class PlaybackProgressRepositoryImpl @Inject constructor(
  private val playbackDao: PlaybackDao,
) : PlaybackProgressRepository {

  override fun observeProgress(progressKey: String): Flow<PlaybackProgress?> =
    playbackDao.observeProgress(progressKey).map { it?.toDomain() }

  override fun observeProgressForMedia(mediaId: String): Flow<List<PlaybackProgress>> =
    playbackDao.observeProgressForMedia(mediaId).map { list -> list.map { it.toDomain() } }

  override fun observeResumeHistory(): Flow<List<PlaybackProgress>> =
    playbackDao.observeResumeHistory().map { list -> list.map { it.toDomain() } }

  override suspend fun getProgressOnce(progressKey: String): PlaybackProgress? =
    playbackDao.getProgressOnce(progressKey)?.toDomain()

  override suspend fun saveProgress(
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
  ) {
    val safePosition = positionMs.coerceAtLeast(0L)
    val safeDuration = durationMs.coerceAtLeast(0L)
    val completed = safeDuration > 0L && (safePosition.toFloat() / safeDuration.toFloat()) >= 0.96f
    val key = PlaybackProgressRepository.buildProgressKey(mediaId, seasonNumber, episodeNumber)

    playbackDao.upsertProgress(
      PlaybackProgressEntity(
        progressKey = key,
        mediaId = mediaId,
        seasonNumber = seasonNumber,
        episodeNumber = episodeNumber,
        episodeTitle = episodeTitle,
        positionMs = safePosition,
        durationMs = safeDuration,
        completed = completed,
        sourcePluginId = sourcePluginId,
        sourcePluginName = sourcePluginName,
        lastStreamUrl = lastStreamUrl,
        lastFormat = lastFormat.name,
        updatedAtMillis = System.currentTimeMillis(),
      )
    )
  }

  override suspend fun markCompleted(
    mediaId: String,
    seasonNumber: Int?,
    episodeNumber: Int?,
    episodeTitle: String?,
    durationMs: Long,
  ) {
    val key = PlaybackProgressRepository.buildProgressKey(mediaId, seasonNumber, episodeNumber)
    val existing = playbackDao.getProgressOnce(key)
    val safeDuration = durationMs.coerceAtLeast(existing?.durationMs ?: 0L)
    playbackDao.upsertProgress(
      PlaybackProgressEntity(
        progressKey = key,
        mediaId = mediaId,
        seasonNumber = seasonNumber,
        episodeNumber = episodeNumber,
        episodeTitle = episodeTitle ?: existing?.episodeTitle,
        positionMs = safeDuration,
        durationMs = safeDuration,
        completed = true,
        sourcePluginId = existing?.sourcePluginId,
        sourcePluginName = existing?.sourcePluginName,
        lastStreamUrl = existing?.lastStreamUrl,
        lastFormat = existing?.lastFormat ?: StreamFormat.AUTO.name,
        updatedAtMillis = System.currentTimeMillis(),
      )
    )
  }

  override suspend fun clearProgress(progressKey: String) {
    playbackDao.deleteProgress(progressKey)
  }
}
