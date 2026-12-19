package com.example.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.designsystem.theme.StremoColors
import com.example.designsystem.theme.StremoTheme
import com.example.domain.model.MediaItem

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FeaturedHeroBanner(
  item: MediaItem,
  showSampleBadge: Boolean,
  onOpenDetails: () -> Unit,
  onToggleLibrary: () -> Unit,
  onToggleFavorite: (() -> Unit)? = null,
  primaryButtonFocusRequester: FocusRequester? = null,
  modifier: Modifier = Modifier,
) {
  val isTenFoot = StremoTheme.device.useTvTenFootSizing
  val minBannerHeight = if (isTenFoot) 340.dp else 290.dp

  Surface(
    modifier = modifier.fillMaxWidth().heightIn(min = minBannerHeight).testTag("home_hero_banner"),
    shape = RoundedCornerShape(22.dp),
    color = StremoColors.SurfaceNavy,
    border = BorderStroke(1.dp, StremoColors.BorderSubtle),
  ) {
    Box(modifier = Modifier.fillMaxWidth().heightIn(min = minBannerHeight)) {
      StremoArtworkImage(
        imageUrl = item.backdropUrl ?: item.posterUrl,
        fallbackRes = item.artworkKey.toDrawableRes(),
        contentDescription = "${item.title} featured backdrop artwork",
        contentScale = ContentScale.Crop,
        modifier = Modifier.matchParentSize(),
      )

      // Atmospheric dual-axis cinema gradient scrim
      Box(modifier = Modifier.matchParentSize().background(StremoColors.HeroScrimHorizontal))
      Box(modifier = Modifier.matchParentSize().background(StremoColors.HeroScrimVertical))

      Column(
        modifier =
          Modifier.align(Alignment.BottomStart)
            .fillMaxWidth()
            .widthIn(max = 660.dp)
            .padding(if (isTenFoot) 28.dp else 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          if (item.isSampleData && showSampleBadge) {
            SampleCatalogueBadge(label = "FEATURED SAMPLE ARTWORK")
          } else {
            SampleCatalogueBadge(label = "TRENDING ON TMDB")
          }
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = StremoColors.ElectricBlue.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, StremoColors.ElectricBlue.copy(alpha = 0.45f)),
          ) {
            Text(
              text = item.type.displayLabel.uppercase(),
              style = MaterialTheme.typography.labelSmall,
              color = StremoColors.ElectricBlue,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            )
          }
        }

        Text(
          text = item.title,
          style =
            if (isTenFoot) MaterialTheme.typography.displayMedium
            else MaterialTheme.typography.headlineLarge,
          color = StremoColors.TextPrimary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )

        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
          itemVerticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Rounded.Star,
              contentDescription = null,
              tint = StremoColors.StatusWarning,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = if (item.rating > 0) "${item.rating}" else "NR",
              style = MaterialTheme.typography.labelLarge,
              color = StremoColors.TextPrimary,
            )
          }
          Text("•", color = StremoColors.TextMuted)
          Text(
            text = item.formattedReleaseDate,
            style = MaterialTheme.typography.labelLarge,
            color = StremoColors.TextSecondary,
          )
          if (item.genres.isNotEmpty()) {
            Text("•", color = StremoColors.TextMuted)
            Text(
              text = item.genres.take(2).joinToString(" / "),
              style = MaterialTheme.typography.labelLarge,
              color = StremoColors.VioletBright,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Text(
          text = item.tagline.ifBlank { item.synopsis },
          style = MaterialTheme.typography.bodyMedium,
          color = StremoColors.TextSecondary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )

        FlowRow(
          modifier = Modifier.padding(top = 4.dp).focusGroup().focusRestorer(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          StremoActionButton(
            onClick = onOpenDetails,
            isPrimary = true,
            modifier =
              Modifier.testTag("hero_details_button")
                .then(
                  if (primaryButtonFocusRequester != null) {
                    Modifier.focusRequester(primaryButtonFocusRequester)
                  } else {
                    Modifier
                  }
                ),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = null,
                tint = StremoColors.TextPrimary,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "Explore Title",
                style = MaterialTheme.typography.labelLarge,
                color = StremoColors.TextPrimary,
              )
            }
          }

          StremoActionButton(
            onClick = onToggleLibrary,
            isPrimary = false,
            modifier = Modifier.testTag("hero_library_button"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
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
                text = if (item.isInWatchlist) "In Watchlist" else "Watchlist",
                style = MaterialTheme.typography.labelLarge,
                color = StremoColors.TextPrimary,
              )
            }
          }

          if (onToggleFavorite != null) {
            StremoActionButton(
              onClick = onToggleFavorite,
              isPrimary = false,
              modifier = Modifier.testTag("hero_favorite_button"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  imageVector =
                    if (item.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                  contentDescription = null,
                  tint =
                    if (item.isFavorite) StremoColors.StatusError else StremoColors.TextPrimary,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = if (item.isFavorite) "Favorited" else "Favorite",
                  style = MaterialTheme.typography.labelLarge,
                  color = StremoColors.TextPrimary,
                )
              }
            }
          }
        }
      }
    }
  }
}
