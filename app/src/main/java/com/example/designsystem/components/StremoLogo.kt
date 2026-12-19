package com.example.designsystem.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.designsystem.theme.OutfitFontFamily
import com.example.designsystem.theme.StremoColors

@Composable
fun StremoEmblem(
  modifier: Modifier = Modifier,
  size: Dp = 34.dp,
) {
  Canvas(modifier = modifier.size(size)) {
    val w = this.size.width
    val h = this.size.height

    // Outer ambient glow ring
    drawCircle(
      brush =
        Brush.radialGradient(
          colors = listOf(StremoColors.Violet.copy(alpha = 0.28f), Color.Transparent),
          center = Offset(w * 0.5f, h * 0.5f),
          radius = w * 0.56f,
        ),
      radius = w * 0.56f,
      center = Offset(w * 0.5f, h * 0.5f),
    )

    // Geometric rounded play prism
    val prismPath =
      Path().apply {
        moveTo(w * 0.24f, h * 0.16f)
        lineTo(w * 0.84f, h * 0.50f)
        lineTo(w * 0.24f, h * 0.84f)
        close()
      }

    drawPath(
      path = prismPath,
      brush =
        Brush.linearGradient(
          colors = listOf(StremoColors.ElectricBlue, StremoColors.Violet),
          start = Offset(0f, 0f),
          end = Offset(w, h),
        ),
      style =
        Stroke(
          width = w * 0.14f,
          cap = StrokeCap.Round,
          join = StrokeJoin.Round,
        ),
    )

    // Inner luminous core accent
    val innerPath =
      Path().apply {
        moveTo(w * 0.36f, h * 0.34f)
        lineTo(w * 0.64f, h * 0.50f)
        lineTo(w * 0.36f, h * 0.66f)
        close()
      }

    drawPath(
      path = innerPath,
      brush =
        Brush.linearGradient(
          colors = listOf(StremoColors.CyanGlow.copy(alpha = 0.9f), StremoColors.VioletBright),
        ),
    )
  }
}

@Composable
fun StremoLogo(
  modifier: Modifier = Modifier,
  showTagline: Boolean = false,
  compact: Boolean = false,
) {
  Row(
    modifier = modifier,
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.Start,
  ) {
    StremoEmblem(size = if (compact) 30.dp else 38.dp)
    if (!compact) {
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f, fill = false)) {
        Text(
          text = stringResource(R.string.app_name),
          fontFamily = OutfitFontFamily,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 22.sp,
          letterSpacing = 3.2.sp,
          color = StremoColors.TextPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (showTagline) {
          Text(
            text = stringResource(R.string.app_tagline),
            style = MaterialTheme.typography.labelMedium,
            color = StremoColors.ElectricBlue,
            letterSpacing = 0.6.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}
