package com.example.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val StremoShapes =
  Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
  )

@Immutable
data class StremoDesignTokens(
  val posterWidth: Dp,
  val posterHeight: Dp,
  val cardCornerRadius: Dp,
  val focusBorderWidth: Dp,
  val sectionSpacing: Dp,
  val itemSpacing: Dp,
)

fun createDesignTokens(isTvLayout: Boolean): StremoDesignTokens =
  if (isTvLayout) {
    StremoDesignTokens(
      posterWidth = 176.dp,
      posterHeight = 256.dp,
      cardCornerRadius = 16.dp,
      focusBorderWidth = 3.dp,
      sectionSpacing = 28.dp,
      itemSpacing = 18.dp,
    )
  } else {
    StremoDesignTokens(
      posterWidth = 142.dp,
      posterHeight = 208.dp,
      cardCornerRadius = 14.dp,
      focusBorderWidth = 2.dp,
      sectionSpacing = 24.dp,
      itemSpacing = 12.dp,
    )
  }
