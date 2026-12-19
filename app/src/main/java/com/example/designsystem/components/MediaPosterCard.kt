package com.example.designsystem.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.designsystem.theme.StremoColors
import com.example.designsystem.theme.StremoTheme
import com.example.domain.model.ArtworkKey
import com.example.domain.model.MediaItem

@DrawableRes
fun ArtworkKey.toDrawableRes(): Int =
  when (this) {
    ArtworkKey.FEATURED_NEBULA -> R.drawable.img_featured_nebula_1797654173826
    ArtworkKey.POSTER_CYBERPUNK -> R.drawable.img_poster_cyberpunk_1797654170654
    ArtworkKey.POSTER_ODYSSEY -> R.drawable.img_poster_odyssey_1797654173884
    ArtworkKey.POSTER_ECLIPSE -> R.drawable.img_poster_eclipse_1797654173373
  }

@Composable
fun StremoArtworkImage(
  imageUrl: String?,
  @DrawableRes fallbackRes: Int,
  contentDescription: String?,
  modifier: Modifier = Modifier,
  contentScale: ContentScale = ContentScale.Crop,
) {
  if (imageUrl.isNullOrBlank()) {
    Image(
      painter = painterResource(id = fallbackRes),
      contentDescription = contentDescription,
      contentScale = contentScale,
      modifier = modifier,
    )
  } else {
    val context = LocalContext.current
    AsyncImage(
      model =
        ImageRequest.Builder(context)
          .data(imageUrl)
          .crossfade(true)
          .build(),
      placeholder = painterResource(id = fallbackRes),
      error = painterResource(id = fallbackRes),
      contentDescription = contentDescription,
      contentScale = contentScale,
      modifier = modifier,
    )
  }
}

@Composable
fun MediaPosterCard(
  item: MediaItem,
  showSampleBadge: Boolean,
  onClick: () -> Unit,
  onToggleLibrary: (() -> Unit)? = null,
  onToggleFavorite: (() -> Unit)? = null,
  onFocused: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val tokens = StremoTheme.tokens
  val accentColor = Color(item.accentTintHex)
  val showSamplePill = showSampleBadge && item.isSampleData

  Column(
    modifier = modifier.width(tokens.posterWidth),
  ) {
    StremoFocusCard(
      onClick = onClick,
      onFocused = onFocused,
      shape = RoundedCornerShape(tokens.cardCornerRadius),
      modifier =
        Modifier.fillMaxWidth()
          .aspectRatio(0.68f)
          .testTag("media_card_${item.id}"),
    ) { isFocused ->
      StremoArtworkImage(
        imageUrl = item.posterUrl,
        fallbackRes = item.artworkKey.toDrawableRes(),
        contentDescription = "${item.title} poster artwork",
        modifier = Modifier.fillMaxSize(),
      )

      // Subtle cinematic color grade + bottom readability scrim
      Box(
        modifier =
          Modifier.fillMaxSize()
            .background(
              Brush.verticalGradient(
                colors =
                  listOf(
                    accentColor.copy(alpha = if (isFocused) 0.14f else 0.08f),
                    Color.Transparent,
                    Color(0xD9050814),
                  )
              )
            )
      )

      // Top row: Sample badge / Favorite indicator & Rating
      Row(
        modifier = Modifier.fillMaxWidth().padding(8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (showSamplePill) {
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = StremoColors.Obsidian.copy(alpha = 0.82f),
          ) {
            Text(
              text = "SAMPLE",
              style = MaterialTheme.typography.labelSmall,
              color = StremoColors.ElectricBlue,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            )
          }
        } else if (item.isFavorite) {
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = StremoColors.Obsidian.copy(alpha = 0.82f),
          ) {
            Icon(
              imageVector = Icons.Rounded.Favorite,
              contentDescription = "Favorited",
              tint = StremoColors.StatusError,
              modifier = Modifier.padding(5.dp).size(13.dp),
            )
          }
        } else {
          Spacer(modifier = Modifier.width(1.dp))
        }

        Surface(
          shape = RoundedCornerShape(6.dp),
          color = StremoColors.Obsidian.copy(alpha = 0.82f),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Rounded.Star,
              contentDescription = null,
              tint = StremoColors.StatusWarning,
              modifier = Modifier.size(12.dp),
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
              text = if (item.rating > 0) item.rating.toString() else "NR",
              style = MaterialTheme.typography.labelSmall,
              color = StremoColors.TextPrimary,
            )
          }
        }
      }

      // Bottom overlay: Type + year + genre + quick bookmark on touch devices
      Row(
        modifier =
          Modifier.align(Alignment.BottomStart)
            .fillMaxWidth()
            .padding(start = 10.dp, end = 4.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          val yearLabel = if (item.releaseYear > 0) " • ${item.releaseYear}" else ""
          Text(
            text = "${item.type.displayLabel.uppercase()}$yearLabel",
            style = MaterialTheme.typography.labelSmall,
            color = accentColor,
            maxLines = 1,
          )
          Text(
            text = item.genres.firstOrNull().orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            color = StremoColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        if (onToggleLibrary != null && !StremoTheme.device.isHardwareTv) {
          IconButton(
            onClick = onToggleLibrary,
            modifier = Modifier.testTag("bookmark_${item.id}"),
          ) {
            Icon(
              imageVector =
                if (item.isInWatchlist) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
              contentDescription =
                if (item.isInWatchlist) "Remove ${item.title} from Watchlist"
                else "Add ${item.title} to Watchlist",
              tint =
                if (item.isInWatchlist) StremoColors.ElectricBlue else StremoColors.TextPrimary,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(8.dp))

    Text(
      text = item.title,
      style = MaterialTheme.typography.titleSmall,
      color = StremoColors.TextPrimary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Text(
      text = item.formattedRuntime,
      style = MaterialTheme.typography.bodySmall,
      color = StremoColors.TextMuted,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
fun MediaGridCard(
  item: MediaItem,
  showSampleBadge: Boolean,
  onClick: () -> Unit,
  onToggleLibrary: (() -> Unit)? = null,
  onToggleFavorite: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val tokens = StremoTheme.tokens
  val accentColor = Color(item.accentTintHex)
  val showSamplePill = showSampleBadge && item.isSampleData

  Column(modifier = modifier.fillMaxWidth()) {
    StremoFocusCard(
      onClick = onClick,
      shape = RoundedCornerShape(tokens.cardCornerRadius),
      modifier =
        Modifier.fillMaxWidth()
          .aspectRatio(0.68f)
          .testTag("grid_media_card_${item.id}"),
    ) {
      StremoArtworkImage(
        imageUrl = item.posterUrl,
        fallbackRes = item.artworkKey.toDrawableRes(),
        contentDescription = "${item.title} poster artwork",
        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(tokens.cardCornerRadius)),
      )
      Box(
        modifier =
          Modifier.fillMaxSize()
            .background(
              Brush.verticalGradient(
                colors =
                  listOf(
                    accentColor.copy(alpha = 0.1f),
                    Color.Transparent,
                    Color(0xE0050814),
                  )
              )
            )
      )
      Row(
        modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (onToggleFavorite != null && !StremoTheme.device.isHardwareTv) {
          IconButton(
            onClick = onToggleFavorite,
            modifier = Modifier.testTag("favorite_${item.id}"),
          ) {
            Icon(
              imageVector =
                if (item.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
              contentDescription =
                if (item.isFavorite) "Remove ${item.title} from Favorites"
                else "Add ${item.title} to Favorites",
              tint = if (item.isFavorite) StremoColors.StatusError else StremoColors.TextPrimary,
              modifier = Modifier.size(19.dp),
            )
          }
        } else if (showSamplePill) {
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = StremoColors.Obsidian.copy(alpha = 0.85f),
            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
          ) {
            Text(
              text = "SAMPLE",
              style = MaterialTheme.typography.labelSmall,
              color = StremoColors.ElectricBlue,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            )
          }
        } else {
          Spacer(modifier = Modifier.width(1.dp))
        }

        Surface(
          shape = RoundedCornerShape(6.dp),
          color = StremoColors.Obsidian.copy(alpha = 0.85f),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Rounded.Star,
              contentDescription = null,
              tint = StremoColors.StatusWarning,
              modifier = Modifier.size(12.dp),
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
              text = if (item.rating > 0) item.rating.toString() else "NR",
              style = MaterialTheme.typography.labelSmall,
              color = StremoColors.TextPrimary,
            )
          }
        }
      }

      Row(
        modifier =
          Modifier.align(Alignment.BottomStart)
            .fillMaxWidth()
            .padding(start = 10.dp, end = 4.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = if (showSamplePill) "SAMPLE • ${item.type.displayLabel}" else item.type.displayLabel.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = StremoColors.VioletBright,
            maxLines = 1,
          )
          Text(
            text = item.genres.take(2).joinToString(" • ").ifBlank { item.formattedReleaseDate },
            style = MaterialTheme.typography.bodySmall,
            color = StremoColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        if (onToggleLibrary != null && !StremoTheme.device.isHardwareTv) {
          IconButton(
            onClick = onToggleLibrary,
            modifier = Modifier.testTag("grid_bookmark_${item.id}"),
          ) {
            Icon(
              imageVector =
                if (item.isInWatchlist) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
              contentDescription =
                if (item.isInWatchlist) "Remove from Watchlist" else "Add to Watchlist",
              tint =
                if (item.isInWatchlist) StremoColors.ElectricBlue else StremoColors.TextPrimary,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = item.title,
      style = MaterialTheme.typography.titleSmall,
      color = StremoColors.TextPrimary,
      fontWeight = FontWeight.SemiBold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Text(
      text =
        if (item.releaseYear > 0) "${item.releaseYear} • ${item.formattedRuntime}"
        else item.formattedRuntime,
      style = MaterialTheme.typography.bodySmall,
      color = StremoColors.TextMuted,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}
