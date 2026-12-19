package com.example.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.designsystem.theme.StremoColors

@Composable
fun SampleCatalogueBadge(
  modifier: Modifier = Modifier,
  label: String = stringResource(R.string.sample_catalogue_badge),
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(999.dp),
    color = StremoColors.StatusWarningContainer.copy(alpha = 0.9f),
    border = BorderStroke(1.dp, StremoColors.StatusWarning.copy(alpha = 0.55f)),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = Icons.Rounded.Science,
        contentDescription = null,
        tint = StremoColors.StatusWarning,
        modifier = Modifier.size(14.dp),
      )
      Spacer(modifier = Modifier.width(6.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = StremoColors.StatusWarning,
        maxLines = 1,
      )
    }
  }
}

@Composable
fun SectionHeader(
  title: String,
  subtitle: String? = null,
  modifier: Modifier = Modifier,
  trailingContent: (@Composable () -> Unit)? = null,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
      Box(
        modifier =
          Modifier.width(4.dp)
            .height(22.dp)
            .clip(CircleShape)
            .background(StremoColors.BrandGradient),
      )
      Spacer(modifier = Modifier.width(10.dp))
      Column {
        Text(
          text = title,
          style = MaterialTheme.typography.headlineSmall,
          color = StremoColors.TextPrimary,
          maxLines = 2,
        )
        if (!subtitle.isNullOrBlank()) {
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = StremoColors.TextMuted,
            maxLines = 2,
          )
        }
      }
    }
    if (trailingContent != null) {
      Spacer(modifier = Modifier.width(10.dp))
      trailingContent()
    }
  }
}

@Composable
fun StatusPill(
  text: String,
  color: Color,
  containerColor: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(8.dp),
    color = containerColor,
    border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      color = color,
      fontWeight = FontWeight.SemiBold,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
    )
  }
}

@Composable
fun GenreFilterRow(
  genres: List<String>,
  selectedGenre: String,
  onSelectGenre: (String) -> Unit,
  contentPadding: PaddingValues,
  modifier: Modifier = Modifier,
) {
  LazyRow(
    modifier = modifier.focusGroup().focusRestorer(),
    contentPadding = contentPadding,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    items(genres, key = { it }) { genre ->
      val selected = genre == selectedGenre
      StremoFocusCard(
        onClick = { onSelectGenre(genre) },
        shape = RoundedCornerShape(999.dp),
        containerColor =
          if (selected) StremoColors.VioletDeep.copy(alpha = 0.9f) else StremoColors.SurfaceNavy,
        focusedContainerColor =
          if (selected) StremoColors.Violet else StremoColors.ElevatedNavy,
        unfocusedBorderColor =
          if (selected) StremoColors.ElectricBlue else StremoColors.BorderSubtle,
        focusScale = 1.04f,
        modifier = Modifier.testTag("genre_chip_${genre.lowercase()}"),
      ) {
        Text(
          text = genre,
          style = MaterialTheme.typography.labelLarge,
          color = if (selected) StremoColors.TextPrimary else StremoColors.TextSecondary,
          modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
        )
      }
    }
  }
}
