package com.example.ui.catalog

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.designsystem.components.StatusPill
import com.example.designsystem.components.StremoActionButton
import com.example.designsystem.components.StremoArtworkImage
import com.example.designsystem.components.StremoFocusCard
import com.example.designsystem.components.toDrawableRes
import com.example.designsystem.theme.StremoColors
import com.example.designsystem.theme.StremoTheme
import com.example.domain.model.ArtworkKey
import com.example.domain.model.CastMember
import com.example.domain.model.PlaybackProgress
import com.example.domain.model.ProviderSourceCandidate
import com.example.domain.model.SeriesEpisode
import com.example.domain.model.SeriesSeason
import com.example.domain.model.SourceAvailabilityStatus
import com.example.ui.player.PlayerViewModel

@Composable
fun CastCarouselSection(
  castMembers: List<CastMember>,
  modifier: Modifier = Modifier,
) {
  if (castMembers.isEmpty()) return

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text(
      text = "Cast",
      style = MaterialTheme.typography.titleLarge,
      color = StremoColors.TextPrimary,
    )

    LazyRow(
      modifier = Modifier.fillMaxWidth().focusGroup().focusRestorer(),
      contentPadding = PaddingValues(end = 12.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      items(castMembers, key = { "${it.id}_${it.name}" }) { member ->
        StremoFocusCard(
          onClick = {},
          shape = RoundedCornerShape(16.dp),
          containerColor = StremoColors.SurfaceNavy,
          focusedContainerColor = StremoColors.ElevatedNavy,
          modifier = Modifier.width(128.dp).testTag("cast_card_${member.name}"),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Surface(
              shape = CircleShape,
              color = StremoColors.ElevatedNavy,
              border = BorderStroke(1.dp, StremoColors.BorderSubtle),
              modifier = Modifier.size(64.dp),
            ) {
              if (!member.profileUrl.isNullOrBlank()) {
                AsyncImage(
                  model = member.profileUrl,
                  contentDescription = member.name,
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.fillMaxSize().clip(CircleShape),
                )
              } else {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = member.name,
                    tint = StremoColors.ElectricBlue,
                    modifier = Modifier.size(28.dp),
                  )
                }
              }
            }

            Text(
              text = member.name,
              style = MaterialTheme.typography.labelLarge,
              color = StremoColors.TextPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            if (member.character.isNotBlank()) {
              Text(
                text = member.character,
                style = MaterialTheme.typography.bodySmall,
                color = StremoColors.TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SeasonsAndEpisodesSection(
  seasons: List<SeriesSeason>,
  selectedSeasonNumber: Int?,
  episodes: List<SeriesEpisode>,
  fallbackArtwork: ArtworkKey,
  onSelectSeason: (Int) -> Unit,
  episodeProgressByCode: Map<Pair<Int, Int>, PlaybackProgress> = emptyMap(),
  onPlayEpisode: (SeriesEpisode) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Text(
      text = "Seasons & Episodes",
      style = MaterialTheme.typography.titleLarge,
      color = StremoColors.TextPrimary,
    )

    if (seasons.isEmpty()) {
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = StremoColors.SurfaceNavy,
        border = BorderStroke(1.dp, StremoColors.BorderSubtle),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(18.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          CircularProgressIndicator(
            color = StremoColors.ElectricBlue,
            strokeWidth = 2.dp,
            modifier = Modifier.size(20.dp),
          )
          Text(
            text = "Loading seasons and episode guide…",
            style = MaterialTheme.typography.bodyMedium,
            color = StremoColors.TextSecondary,
          )
        }
      }
      return
    }

    LazyRow(
      modifier = Modifier.fillMaxWidth().focusGroup().focusRestorer(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      items(seasons, key = { it.seasonNumber }) { season ->
        val selected = season.seasonNumber == selectedSeasonNumber
        StremoFocusCard(
          onClick = { onSelectSeason(season.seasonNumber) },
          shape = RoundedCornerShape(999.dp),
          containerColor = if (selected) StremoColors.VioletDeep else StremoColors.SurfaceNavy,
          focusedContainerColor = if (selected) StremoColors.Violet else StremoColors.ElevatedNavy,
          unfocusedBorderColor =
            if (selected) StremoColors.ElectricBlue else StremoColors.BorderSubtle,
          modifier = Modifier.testTag("season_chip_${season.seasonNumber}"),
        ) {
          Text(
            text = "${season.name} (${season.episodeCount})",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) StremoColors.TextPrimary else StremoColors.TextSecondary,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
          )
        }
      }
    }

    val activeSeason = seasons.firstOrNull { it.seasonNumber == selectedSeasonNumber }
    if (activeSeason != null && activeSeason.overview.isNotBlank()) {
      Text(
        text = activeSeason.overview,
        style = MaterialTheme.typography.bodyMedium,
        color = StremoColors.TextSecondary,
      )
    }

    if (episodes.isEmpty()) {
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = StremoColors.SurfaceNavy,
        border = BorderStroke(1.dp, StremoColors.BorderSubtle),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(16.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          CircularProgressIndicator(
            color = StremoColors.ElectricBlue,
            strokeWidth = 2.dp,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = "Loading episodes for ${activeSeason?.name ?: "selected season"}…",
            style = MaterialTheme.typography.bodySmall,
            color = StremoColors.TextSecondary,
          )
        }
      }
    } else {
      Column(
        modifier = Modifier.fillMaxWidth().focusGroup().focusRestorer(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        episodes.forEach { episode ->
          val progress = episodeProgressByCode[episode.seasonNumber to episode.episodeNumber]
          EpisodeCard(
            episode = episode,
            progress = progress,
            fallbackArtwork = fallbackArtwork,
            useCompactLayout = !StremoTheme.device.useTvTenFootSizing && !StremoTheme.device.useSideNavigation,
            onPlay = { onPlayEpisode(episode) },
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EpisodeCard(
  episode: SeriesEpisode,
  progress: PlaybackProgress?,
  fallbackArtwork: ArtworkKey,
  useCompactLayout: Boolean,
  onPlay: () -> Unit,
) {
  StremoFocusCard(
    onClick = onPlay,
    shape = RoundedCornerShape(16.dp),
    containerColor = StremoColors.SurfaceNavy,
    focusedContainerColor = StremoColors.ElevatedNavy,
    focusScale = 1.01f,
    modifier = Modifier.fillMaxWidth().testTag("episode_card_${episode.episodeNumber}"),
  ) {
    if (useCompactLayout) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        EpisodeThumbnail(
          episode = episode,
          progress = progress,
          fallbackArtwork = fallbackArtwork,
          modifier = Modifier.fillMaxWidth(),
        )
        EpisodeBody(episode = episode, progress = progress)
      }
    } else {
      Row(
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        EpisodeThumbnail(
          episode = episode,
          progress = progress,
          fallbackArtwork = fallbackArtwork,
          modifier = Modifier.width(180.dp),
        )
        EpisodeBody(episode = episode, progress = progress, modifier = Modifier.weight(1f))
      }
    }
  }
}

@Composable
private fun EpisodeThumbnail(
  episode: SeriesEpisode,
  progress: PlaybackProgress?,
  fallbackArtwork: ArtworkKey,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier =
      modifier
        .aspectRatio(16f / 9f)
        .clip(RoundedCornerShape(12.dp))
        .background(StremoColors.MidnightNavy),
  ) {
    StremoArtworkImage(
      imageUrl = episode.stillUrl,
      fallbackRes = fallbackArtwork.toDrawableRes(),
      contentDescription = "${episode.name} episode still",
      modifier = Modifier.fillMaxSize(),
    )
    Surface(
      shape = RoundedCornerShape(6.dp),
      color = StremoColors.Obsidian.copy(alpha = 0.85f),
      modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
    ) {
      Text(
        text = episode.formattedCode,
        style = MaterialTheme.typography.labelSmall,
        color = StremoColors.ElectricBlue,
        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
      )
    }
    Surface(
      shape = RoundedCornerShape(999.dp),
      color = StremoColors.Obsidian.copy(alpha = 0.86f),
      border = BorderStroke(1.dp, StremoColors.ElectricBlue.copy(alpha = 0.65f)),
      modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Rounded.PlayArrow,
          contentDescription = "Play ${episode.formattedCode}",
          tint = StremoColors.ElectricBlue,
          modifier = Modifier.size(14.dp),
        )
        Spacer(modifier = Modifier.width(3.dp))
        Text(
          text =
            when {
              progress?.completed == true -> "Rewatch"
              progress?.shouldResume == true ->
                "Resume ${PlayerViewModel.formatTimestamp(progress.positionMs)}"
              else -> "Play"
            },
          style = MaterialTheme.typography.labelSmall,
          color = StremoColors.TextPrimary,
        )
      }
    }
    if (progress != null && progress.progressFraction > 0f) {
      LinearProgressIndicator(
        progress = { progress.progressFraction },
        color = StremoColors.ElectricBlue,
        trackColor = StremoColors.Obsidian.copy(alpha = 0.65f),
        modifier = Modifier.fillMaxWidth().height(4.dp).align(Alignment.BottomCenter),
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EpisodeBody(
  episode: SeriesEpisode,
  progress: PlaybackProgress?,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Text(
      text = "${episode.episodeNumber}. ${episode.name}",
      style = MaterialTheme.typography.titleSmall,
      color = StremoColors.TextPrimary,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )

    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
      itemVerticalAlignment = Alignment.CenterVertically,
    ) {
      if (episode.rating > 0) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.Star,
            contentDescription = null,
            tint = StremoColors.StatusWarning,
            modifier = Modifier.size(13.dp),
          )
          Spacer(modifier = Modifier.width(3.dp))
          Text(
            text = "${episode.rating}",
            style = MaterialTheme.typography.labelSmall,
            color = StremoColors.TextPrimary,
          )
        }
      }
      if (episode.formattedRuntime.isNotBlank()) {
        Text(
          text = episode.formattedRuntime,
          style = MaterialTheme.typography.labelSmall,
          color = StremoColors.ElectricBlue,
        )
      }
      if (episode.airDate.isNotBlank()) {
        Text(
          text = episode.airDate,
          style = MaterialTheme.typography.labelSmall,
          color = StremoColors.TextMuted,
        )
      }
    }

    Text(
      text = episode.overview,
      style = MaterialTheme.typography.bodySmall,
      color = StremoColors.TextSecondary,
      maxLines = 3,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AvailableSourcesSection(
  sourcesState: MediaSourcesUiState,
  activePluginCount: Int,
  targetLabel: String,
  onSelectSource: (ProviderSourceCandidate) -> Unit,
  onRefreshSources: () -> Unit,
  onManagePlugins: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = StremoColors.SurfaceNavy,
    border = BorderStroke(1.dp, StremoColors.ElectricBlue.copy(alpha = 0.4f)),
    modifier = modifier.fillMaxWidth().testTag("detail_sources_section"),
  ) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          modifier = Modifier.weight(1f),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Rounded.Extension,
            contentDescription = null,
            tint = StremoColors.ElectricBlue,
            modifier = Modifier.size(22.dp),
          )
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = "Available Playback Sources",
              style = MaterialTheme.typography.titleMedium,
              color = StremoColors.TextPrimary,
            )
            Text(
              text = "$targetLabel • $activePluginCount active authorized plugins",
              style = MaterialTheme.typography.labelSmall,
              color = StremoColors.TextMuted,
            )
          }
        }
        StremoActionButton(
          onClick = onRefreshSources,
          isPrimary = false,
          enabled = !sourcesState.isLoading,
          modifier = Modifier.testTag("detail_refresh_sources_button"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (sourcesState.isLoading) {
              CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                strokeWidth = 2.dp,
                color = StremoColors.ElectricBlue,
              )
            } else {
              Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = "Refresh sources",
                tint = StremoColors.ElectricBlue,
                modifier = Modifier.size(16.dp),
              )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = if (sourcesState.isLoading) "Checking…" else "Refresh",
              style = MaterialTheme.typography.labelMedium,
              color = StremoColors.ElectricBlue,
            )
          }
        }
      }

      if (sourcesState.candidates.isNotEmpty()) {
        Column(
          modifier = Modifier.fillMaxWidth().focusGroup().focusRestorer(),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          sourcesState.candidates.forEach { candidate ->
            SourceCandidateCard(
              candidate = candidate,
              onClick = { onSelectSource(candidate) },
            )
          }
        }
      } else if (!sourcesState.isLoading) {
        val primaryReason = sourcesState.diagnostics.firstOrNull()
        val hasAuthError =
          sourcesState.diagnostics.any {
            it.contains("401") || it.contains("403") || it.contains("Authorization", ignoreCase = true)
          }
        Surface(
          shape = RoundedCornerShape(12.dp),
          color =
            if (hasAuthError) StremoColors.StatusErrorContainer
            else StremoColors.MidnightNavy,
          border =
            BorderStroke(
              1.dp,
              if (hasAuthError) StremoColors.StatusError.copy(alpha = 0.5f)
              else StremoColors.StatusWarning.copy(alpha = 0.4f),
            ),
          modifier = Modifier.fillMaxWidth().testTag("detail_no_sources_notice"),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text =
                if (hasAuthError) "Provider Authorization Failed"
                else "No Authorized Playback Sources Available",
              style = MaterialTheme.typography.titleSmall,
              color = if (hasAuthError) StremoColors.StatusError else StremoColors.StatusWarning,
            )
            Text(
              text =
                primaryReason
                  ?: "No configured stream provider returned playable HLS, DASH, or MP4 sources for this title. TMDB metadata is never substituted as video playback.",
              style = MaterialTheme.typography.bodySmall,
              color = StremoColors.TextSecondary,
            )
            Text(
              text = "Open Plugin Manager to configure an authorized provider endpoint and credentials, then tap Refresh.",
              style = MaterialTheme.typography.labelSmall,
              color = StremoColors.TextMuted,
            )
            StremoActionButton(
              onClick = onManagePlugins,
              isPrimary = true,
              modifier = Modifier.testTag("detail_manage_plugins_button"),
            ) {
              Text(
                text = "Configure Providers",
                style = MaterialTheme.typography.labelLarge,
                color = StremoColors.TextPrimary,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
              )
            }
          }
        }
      }

      if (sourcesState.diagnostics.isNotEmpty()) {
        sourcesState.diagnostics.take(3).forEach { message ->
          Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Rounded.ErrorOutline,
              contentDescription = null,
              tint = StremoColors.StatusWarning,
              modifier = Modifier.size(14.dp),
            )
            Text(
              text = message,
              style = MaterialTheme.typography.labelSmall,
              color = StremoColors.TextMuted,
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SourceCandidateCard(
  candidate: ProviderSourceCandidate,
  onClick: () -> Unit,
) {
  val (statusColor, statusBg) =
    when (candidate.availabilityStatus) {
      SourceAvailabilityStatus.AVAILABLE -> StremoColors.StatusActive to StremoColors.StatusActiveContainer
      SourceAvailabilityStatus.CHECKING -> StremoColors.ElectricBlue to StremoColors.ElevatedNavy
      SourceAvailabilityStatus.NOT_CONFIGURED -> StremoColors.TextMuted to StremoColors.ElevatedNavy
      SourceAvailabilityStatus.ERROR -> StremoColors.StatusError to StremoColors.StatusErrorContainer
      SourceAvailabilityStatus.UNAVAILABLE -> StremoColors.StatusWarning to StremoColors.StatusWarningContainer
    }
  val latencyText = candidate.latencyMs?.let { " • ${it}ms" }.orEmpty()

  StremoFocusCard(
    onClick = onClick,
    shape = RoundedCornerShape(14.dp),
    containerColor = StremoColors.MidnightNavy,
    focusedContainerColor = StremoColors.ElevatedNavy,
    focusScale = 1.01f,
    modifier = Modifier.fillMaxWidth().testTag("detail_source_card_${candidate.id}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(
        modifier = Modifier.weight(1f).padding(end = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = candidate.providerName,
          style = MaterialTheme.typography.titleSmall,
          color = StremoColors.TextPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = candidate.source.label,
          style = MaterialTheme.typography.bodySmall,
          color = StremoColors.TextSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          StatusPill(
            text = "${candidate.qualityLabel} • ${candidate.format.displayName}",
            color = StremoColors.ElectricBlue,
            containerColor = StremoColors.SurfaceNavy,
          )
          StatusPill(
            text = "${candidate.availabilityStatus.label}$latencyText",
            color = statusColor,
            containerColor = statusBg,
          )
        }
      }
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = StremoColors.VioletDeep,
        border = BorderStroke(1.dp, StremoColors.ElectricBlue.copy(alpha = 0.6f)),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector =
              if (candidate.availabilityStatus == SourceAvailabilityStatus.AVAILABLE) {
                Icons.Rounded.PlayArrow
              } else {
                Icons.Rounded.CheckCircle
              },
            contentDescription = "Launch ${candidate.providerName}",
            tint = StremoColors.TextPrimary,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = "Play",
            style = MaterialTheme.typography.labelLarge,
            color = StremoColors.TextPrimary,
          )
        }
      }
    }
  }
}
