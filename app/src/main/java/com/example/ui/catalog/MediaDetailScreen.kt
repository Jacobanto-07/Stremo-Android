package com.example.ui.catalog

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.designsystem.components.SampleCatalogueBadge
import com.example.designsystem.components.StatusPill
import com.example.designsystem.components.StremoActionButton
import com.example.designsystem.components.StremoArtworkImage
import com.example.designsystem.components.toDrawableRes
import com.example.designsystem.theme.StremoColors
import com.example.designsystem.theme.StremoTheme
import com.example.domain.model.MediaType
import com.example.ui.player.PlayerViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MediaDetailScreen(
  mediaId: String,
  onNavigateBack: () -> Unit,
  onPlayMedia: (mediaId: String, seasonNumber: Int?, episodeNumber: Int?, resumeFromSaved: Boolean) -> Unit = { _, _, _, _ -> },
  onPlaySource: (mediaId: String, seasonNumber: Int?, episodeNumber: Int?, streamUrl: String?, subtitleUrl: String?, resumeFromSaved: Boolean) -> Unit = { id, s, e, _, _, r ->
    onPlayMedia(id, s, e, r)
  },
  onOpenPlugins: () -> Unit = {},
  viewModel: CatalogViewModel = hiltViewModel(),
) {
  val media by viewModel.observeMediaDetail(mediaId).collectAsStateWithLifecycle(initialValue = null)
  val seasons by viewModel.observeSeasons(mediaId).collectAsStateWithLifecycle(initialValue = emptyList())
  val playbackProgressList by
    viewModel.observePlaybackProgress(mediaId).collectAsStateWithLifecycle(initialValue = emptyList())
  val activePlaybackPlugins by
    viewModel.observeActivePlaybackPlugins().collectAsStateWithLifecycle(initialValue = emptyList())
  val sourcesState by viewModel.mediaSourcesState.collectAsStateWithLifecycle()
  var selectedSeasonNumber by rememberSaveable(mediaId) { mutableStateOf<Int?>(null) }
  var selectedEpisodeNumber by rememberSaveable(mediaId) { mutableStateOf<Int?>(null) }

  LaunchedEffect(mediaId) {
    viewModel.onMediaDetailOpened(mediaId)
  }

  LaunchedEffect(seasons) {
    if (selectedSeasonNumber == null && seasons.isNotEmpty()) {
      val defaultSeason = seasons.firstOrNull { it.seasonNumber > 0 } ?: seasons.first()
      selectedSeasonNumber = defaultSeason.seasonNumber
      viewModel.selectSeason(mediaId, defaultSeason.seasonNumber)
    }
  }

  val activeSeason = selectedSeasonNumber ?: seasons.firstOrNull()?.seasonNumber ?: 1
  val episodes by
    viewModel
      .observeEpisodes(mediaId, activeSeason)
      .collectAsStateWithLifecycle(initialValue = emptyList())

  val device = StremoTheme.device
  val horizontalPadding = device.horizontalSafePadding
  val playFocusRequester = remember { FocusRequester() }

  val item = media
  if (item == null) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      CircularProgressIndicator(color = StremoColors.ElectricBlue)
    }
    return
  }

  LaunchedEffect(item.id, device.isTvLayout) {
    if (device.isTvLayout) {
      playFocusRequester.requestFocus()
    }
  }

  val episodeProgressByCode =
    remember(playbackProgressList) {
      playbackProgressList
        .filter { it.seasonNumber != null && it.episodeNumber != null }
        .associateBy { it.seasonNumber!! to it.episodeNumber!! }
    }

  val resumeTarget =
    remember(item.type, playbackProgressList) {
      if (item.type == MediaType.MOVIE) {
        playbackProgressList.firstOrNull { it.seasonNumber == null && it.episodeNumber == null }
      } else {
        playbackProgressList.firstOrNull { it.shouldResume }
          ?: playbackProgressList.firstOrNull()
      }
    }

  val defaultLaunchSeason =
    if (item.type == MediaType.SERIES) resumeTarget?.seasonNumber ?: activeSeason else null
  val defaultLaunchEpisode =
    if (item.type == MediaType.SERIES) {
      selectedEpisodeNumber ?: resumeTarget?.episodeNumber ?: episodes.firstOrNull()?.episodeNumber ?: 1
    } else {
      null
    }

  LaunchedEffect(item.id, defaultLaunchSeason, defaultLaunchEpisode) {
    viewModel.loadSourcesForMedia(
      mediaId = item.id,
      seasonNumber = defaultLaunchSeason,
      episodeNumber = defaultLaunchEpisode,
      forceRefresh = false,
    )
  }

  Column(
    modifier =
      Modifier.fillMaxSize()
        .background(StremoColors.AtmosphereBackgroundBrush)
        .verticalScroll(rememberScrollState())
        .windowInsetsPadding(WindowInsets.navigationBars)
        .testTag("media_detail_screen"),
  ) {
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .heightIn(min = if (device.useTvTenFootSizing) 360.dp else 300.dp),
    ) {
      StremoArtworkImage(
        imageUrl = item.backdropUrl ?: item.posterUrl,
        fallbackRes = item.artworkKey.toDrawableRes(),
        contentDescription = "${item.title} backdrop artwork",
        contentScale = ContentScale.Crop,
        modifier = Modifier.matchParentSize(),
      )
      Box(modifier = Modifier.matchParentSize().background(StremoColors.HeroScrimHorizontal))
      Box(modifier = Modifier.matchParentSize().background(StremoColors.HeroScrimVertical))

      if (!device.isHardwareTv) {
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = StremoColors.Obsidian.copy(alpha = 0.72f),
          border = BorderStroke(1.dp, StremoColors.BorderSubtle),
          modifier =
            Modifier.align(Alignment.TopStart)
              .windowInsetsPadding(WindowInsets.statusBars)
              .padding(16.dp),
        ) {
          IconButton(
            onClick = onNavigateBack,
            modifier = Modifier.testTag("detail_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = "Navigate back",
              tint = StremoColors.TextPrimary,
            )
          }
        }
      }

      Row(
        modifier =
          Modifier.align(Alignment.BottomStart)
            .fillMaxWidth()
            .widthIn(max = 920.dp)
            .padding(horizontal = horizontalPadding, vertical = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.Bottom,
      ) {
        if (device.useTvTenFootSizing || device.useSideNavigation) {
          Surface(
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, StremoColors.BorderBright.copy(alpha = 0.45f)),
            modifier = Modifier.width(120.dp).aspectRatio(0.68f),
          ) {
            StremoArtworkImage(
              imageUrl = item.posterUrl,
              fallbackRes = item.artworkKey.toDrawableRes(),
              contentDescription = "${item.title} poster",
              modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)),
            )
          }
        }

        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          SampleCatalogueBadge(
            label =
              if (item.isSampleData) "SAMPLE TITLE • AUTHORIZED STREAM READY"
              else "TMDB ${item.type.displayLabel.uppercase()} • MEDIA3 READY",
          )
          Text(
            text = item.title,
            style = MaterialTheme.typography.displayMedium,
            color = StremoColors.TextPrimary,
          )
          if (item.tagline.isNotBlank()) {
            Text(
              text = item.tagline,
              style = MaterialTheme.typography.titleMedium,
              color = StremoColors.ElectricBlue,
            )
          }
        }
      }
    }

    Column(
      modifier =
        Modifier.fillMaxWidth()
          .widthIn(max = 980.dp)
          .padding(horizontal = horizontalPadding, vertical = 20.dp),
      verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        val ratingLabel =
          if (item.voteCount > 0) "${item.rating} / 10 (${item.voteCount} votes)"
          else if (item.rating > 0) "${item.rating} / 10"
          else "Unrated"
        MetadataChip(icon = Icons.Rounded.Star, text = ratingLabel)
        MetadataChip(icon = Icons.Rounded.CalendarToday, text = item.formattedReleaseDate)
        MetadataChip(text = item.formattedRuntime)
        MetadataChip(text = item.maturityRating)
        MetadataChip(text = item.qualityBadge)
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        val activeResume = resumeTarget?.takeIf { it.shouldResume }
        val canResume = activeResume != null
        val resumeLabel =
          when {
            activeResume != null &&
              activeResume.seasonNumber != null &&
              activeResume.episodeNumber != null ->
              "Resume S${activeResume.seasonNumber}E${activeResume.episodeNumber} (${PlayerViewModel.formatTimestamp(activeResume.positionMs)})"
            activeResume != null ->
              "Resume (${PlayerViewModel.formatTimestamp(activeResume.positionMs)})"
            item.type == MediaType.SERIES ->
              "Watch S${defaultLaunchSeason ?: 1}E${defaultLaunchEpisode ?: 1}"
            else -> "Watch Now"
          }

        StremoActionButton(
          onClick = {
            onPlayMedia(
              item.id,
              defaultLaunchSeason,
              defaultLaunchEpisode,
              true,
            )
          },
          isPrimary = true,
          modifier =
            Modifier.focusRequester(playFocusRequester).testTag("detail_play_button"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Rounded.PlayArrow,
              contentDescription = null,
              tint = StremoColors.TextPrimary,
              modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = resumeLabel,
              style = MaterialTheme.typography.labelLarge,
              color = StremoColors.TextPrimary,
            )
          }
        }

        if (canResume) {
          StremoActionButton(
            onClick = {
              onPlayMedia(
                item.id,
                defaultLaunchSeason,
                defaultLaunchEpisode,
                false,
              )
            },
            isPrimary = false,
            modifier = Modifier.testTag("detail_restart_button"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Rounded.Replay,
                contentDescription = null,
                tint = StremoColors.ElectricBlue,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "Start Over",
                style = MaterialTheme.typography.labelLarge,
                color = StremoColors.TextPrimary,
              )
            }
          }
        }

        StremoActionButton(
          onClick = { viewModel.toggleLibrary(item.id) },
          isPrimary = false,
          modifier = Modifier.testTag("detail_library_toggle"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector =
                if (item.isInWatchlist) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkAdd,
              contentDescription = null,
              tint =
                if (item.isInWatchlist) StremoColors.ElectricBlue else StremoColors.TextPrimary,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = if (item.isInWatchlist) "In Watchlist" else "Add to Watchlist",
              style = MaterialTheme.typography.labelLarge,
              color = StremoColors.TextPrimary,
            )
          }
        }

        StremoActionButton(
          onClick = { viewModel.toggleFavorite(item.id) },
          isPrimary = false,
          modifier = Modifier.testTag("detail_favorite_toggle"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector =
                if (item.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
              contentDescription = null,
              tint = if (item.isFavorite) StremoColors.StatusError else StremoColors.TextPrimary,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = if (item.isFavorite) "Favorited" else "Favorite",
              style = MaterialTheme.typography.labelLarge,
              color = StremoColors.TextPrimary,
            )
          }
        }
      }

      val activeResumeProgress = resumeTarget?.takeIf { it.shouldResume && it.progressFraction > 0f }
      if (activeResumeProgress != null) {
        Column(
          verticalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.fillMaxWidth().testTag("detail_resume_progress"),
        ) {
          LinearProgressIndicator(
            progress = { activeResumeProgress.progressFraction },
            color = StremoColors.ElectricBlue,
            trackColor = StremoColors.ElevatedNavy,
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
          )
          Text(
            text =
              "Saved resume point: ${PlayerViewModel.formatTimestamp(activeResumeProgress.positionMs)} / ${PlayerViewModel.formatTimestamp(activeResumeProgress.durationMs)}",
            style = MaterialTheme.typography.labelSmall,
            color = StremoColors.TextSecondary,
          )
        }
      }

      // Dynamic Authorized Provider Sources Picker
      val targetLabel =
        if (item.type == MediaType.SERIES && defaultLaunchSeason != null && defaultLaunchEpisode != null) {
          "S${defaultLaunchSeason}E${defaultLaunchEpisode}"
        } else {
          item.type.displayLabel
        }
      AvailableSourcesSection(
        sourcesState = sourcesState,
        activePluginCount = activePlaybackPlugins.size,
        targetLabel = targetLabel,
        onSelectSource = { candidate ->
          onPlaySource(
            item.id,
            defaultLaunchSeason,
            defaultLaunchEpisode,
            candidate.source.streamUrl,
            candidate.source.subtitleTracks.firstOrNull()?.subtitleUrl,
            true,
          )
        },
        onRefreshSources = {
          viewModel.loadSourcesForMedia(
            mediaId = item.id,
            seasonNumber = defaultLaunchSeason,
            episodeNumber = defaultLaunchEpisode,
            forceRefresh = true,
          )
        },
        onManagePlugins = onOpenPlugins,
      )

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "Synopsis",
          style = MaterialTheme.typography.titleLarge,
          color = StremoColors.TextPrimary,
        )
        Text(
          text = item.synopsis,
          style = MaterialTheme.typography.bodyLarge,
          color = StremoColors.TextSecondary,
        )
      }

      if (item.genres.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "Genres",
            style = MaterialTheme.typography.titleMedium,
            color = StremoColors.TextPrimary,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            item.genres.forEach { genre ->
              MetadataChip(text = genre)
            }
          }
        }
      }

      CastCarouselSection(castMembers = item.castMembers)

      if (item.type == MediaType.SERIES) {
        SeasonsAndEpisodesSection(
          seasons = seasons,
          selectedSeasonNumber = selectedSeasonNumber,
          episodes = episodes,
          fallbackArtwork = item.artworkKey,
          onSelectSeason = { seasonNum ->
            selectedSeasonNumber = seasonNum
            selectedEpisodeNumber = null
            viewModel.selectSeason(mediaId, seasonNum)
          },
          episodeProgressByCode = episodeProgressByCode,
          onPlayEpisode = { episode ->
            selectedEpisodeNumber = episode.episodeNumber
            onPlayMedia(item.id, episode.seasonNumber, episode.episodeNumber, true)
          },
        )
      }
    }
  }
}

@Composable
private fun MetadataChip(
  text: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = StremoColors.ElevatedNavy,
    border = BorderStroke(1.dp, StremoColors.BorderSubtle),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (icon != null) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = StremoColors.StatusWarning,
          modifier = Modifier.size(14.dp),
        )
        Spacer(modifier = Modifier.width(5.dp))
      }
      Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = StremoColors.TextPrimary,
      )
    }
  }
}
