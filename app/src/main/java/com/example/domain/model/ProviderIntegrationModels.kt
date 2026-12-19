package com.example.domain.model

import kotlinx.serialization.Serializable

enum class SourceAvailabilityStatus(val label: String) {
  CHECKING("Checking…"),
  AVAILABLE("Available"),
  UNAVAILABLE("Unavailable"),
  ERROR("Error"),
  NOT_CONFIGURED("Not Configured"),
}

data class SourceProbeResult(
  val isAvailable: Boolean,
  val status: SourceAvailabilityStatus,
  val latencyMs: Long = 0L,
  val httpStatusCode: Int? = null,
  val message: String = "",
)

data class ProviderSourceCandidate(
  val source: AuthorizedPlaybackSource,
  val availabilityStatus: SourceAvailabilityStatus = SourceAvailabilityStatus.AVAILABLE,
  val latencyMs: Long? = null,
  val statusMessage: String? = null,
  val isFromCatalogFeed: Boolean = false,
) {
  val id: String get() = source.id
  val providerId: String get() = source.pluginId
  val providerName: String get() = source.pluginName
  val qualityLabel: String get() = source.qualityLabel
  val format: StreamFormat get() = source.format
}

data class ProviderCatalogSyncSummary(
  val providerId: String,
  val providerName: String,
  val moviesImported: Int = 0,
  val seriesImported: Int = 0,
  val episodesImported: Int = 0,
  val sourcesImported: Int = 0,
  val errorMessage: String? = null,
  val syncedAtMillis: Long = System.currentTimeMillis(),
) {
  val isSuccess: Boolean get() = errorMessage == null
  val totalTitlesImported: Int get() = moviesImported + seriesImported
}

@Serializable
data class StremoProviderCatalogResponse(
  val authorizedIntegration: Boolean = false,
  val providerName: String = "",
  val items: List<StremoProviderMediaDto> = emptyList(),
)

@Serializable
data class StremoProviderMediaDto(
  val id: String,
  val tmdbId: Int? = null,
  val title: String,
  val tagline: String = "",
  val synopsis: String = "",
  val type: String = "MOVIE",
  val releaseDate: String = "",
  val durationMinutes: Int = 0,
  val rating: Double = 0.0,
  val voteCount: Int = 0,
  val popularity: Double = 0.0,
  val maturityRating: String = "NR",
  val qualityBadge: String = "HD",
  val genres: List<String> = emptyList(),
  val posterUrl: String? = null,
  val backdropUrl: String? = null,
  val cast: List<StremoProviderCastDto> = emptyList(),
  val seasons: List<StremoProviderSeasonDto> = emptyList(),
  val sources: List<StremoStreamSourceDto> = emptyList(),
)

@Serializable
data class StremoProviderCastDto(
  val id: Int = 0,
  val name: String,
  val character: String = "",
  val profileUrl: String? = null,
)

@Serializable
data class StremoProviderSeasonDto(
  val seasonNumber: Int,
  val name: String = "",
  val overview: String = "",
  val posterUrl: String? = null,
  val airDate: String = "",
  val episodes: List<StremoProviderEpisodeDto> = emptyList(),
)

@Serializable
data class StremoProviderEpisodeDto(
  val episodeNumber: Int,
  val name: String,
  val overview: String = "",
  val stillUrl: String? = null,
  val airDate: String = "",
  val runtimeMinutes: Int = 0,
  val rating: Double = 0.0,
  val sources: List<StremoStreamSourceDto> = emptyList(),
)
