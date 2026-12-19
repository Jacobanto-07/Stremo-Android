package com.example.domain.model

import androidx.media3.common.MimeTypes
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

enum class StreamFormat(
  val displayName: String,
  val mimeType: String?,
) {
  HLS("HLS", MimeTypes.APPLICATION_M3U8),
  DASH("DASH", MimeTypes.APPLICATION_MPD),
  PROGRESSIVE_MP4("MP4", MimeTypes.VIDEO_MP4),
  AUTO("Auto", null),
}

enum class PlayerResizeMode(val label: String) {
  FIT("Fit"),
  FILL("Fill"),
  ZOOM("Zoom"),
}

@Serializable
data class AuthorizedSubtitleTrack(
  val id: String,
  val label: String,
  val languageCode: String = "en",
  val subtitleUrl: String,
  val mimeType: String = MimeTypes.TEXT_VTT,
  val isDefault: Boolean = false,
)

@Serializable
data class AuthorizedPlaybackSource(
  val id: String,
  val pluginId: String,
  val pluginName: String,
  val label: String,
  val streamUrl: String,
  val format: StreamFormat = StreamFormat.AUTO,
  val qualityLabel: String = "Auto",
  val audioLanguages: List<String> = emptyList(),
  val subtitleTracks: List<AuthorizedSubtitleTrack> = emptyList(),
  val isAuthorized: Boolean = true,
  @Transient val requestHeaders: Map<String, String> = emptyMap(),
)

@Serializable
data class StremoStreamSourceDto(
  val id: String,
  val label: String,
  val streamUrl: String,
  val format: String = "AUTO",
  val qualityLabel: String = "Auto",
  val audioLanguages: List<String> = emptyList(),
  val subtitleTracks: List<AuthorizedSubtitleTrack> = emptyList(),
  val isAuthorized: Boolean = true,
)

@Serializable
data class StremoStreamResolverResponse(
  val authorizedIntegration: Boolean = true,
  val sources: List<StremoStreamSourceDto> = emptyList(),
)

data class PlaybackProgress(
  val progressKey: String,
  val mediaId: String,
  val seasonNumber: Int? = null,
  val episodeNumber: Int? = null,
  val episodeTitle: String? = null,
  val positionMs: Long,
  val durationMs: Long,
  val completed: Boolean = false,
  val sourcePluginId: String? = null,
  val sourcePluginName: String? = null,
  val lastStreamUrl: String? = null,
  val lastFormat: StreamFormat = StreamFormat.AUTO,
  val updatedAtMillis: Long = 0L,
) {
  val progressFraction: Float
    get() =
      if (durationMs <= 0L) 0f
      else (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)

  val shouldResume: Boolean
    get() = !completed && positionMs >= 5_000L && (durationMs <= 0L || progressFraction < 0.96f)
}

data class PlaybackTrackOption(
  val id: String,
  val groupIndex: Int,
  val trackIndex: Int,
  val label: String,
  val language: String? = null,
  val detail: String = "",
  val height: Int? = null,
  val bitrateBps: Int? = null,
  val isSelected: Boolean = false,
  val isSupported: Boolean = true,
)

data class ResolvedPlaybackSources(
  val activeProviderPlugins: List<Plugin> = emptyList(),
  val activeSubtitlePlugins: List<Plugin> = emptyList(),
  val sources: List<AuthorizedPlaybackSource> = emptyList(),
  val subtitleTracks: List<AuthorizedSubtitleTrack> = emptyList(),
  val diagnosticMessages: List<String> = emptyList(),
)
