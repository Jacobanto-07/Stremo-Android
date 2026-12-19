package com.example.designsystem.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.designsystem.theme.StremoColors
import com.example.designsystem.theme.StremoTheme

/**
 * Interactive container engineered for both TV D-pad focus navigation and mobile/tablet touch.
 * Provides spring scale-up, high-contrast electric-blue/violet focus ring, and 48dp touch target.
 */
@Composable
fun StremoFocusCard(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  shape: Shape = RoundedCornerShape(StremoTheme.tokens.cardCornerRadius),
  containerColor: Color = StremoColors.SurfaceNavy,
  focusedContainerColor: Color = StremoColors.ElevatedNavy,
  unfocusedBorderColor: Color = StremoColors.BorderSubtle,
  focusScale: Float = if (StremoTheme.device.isTvLayout) 1.05f else 1.02f,
  tonalElevation: Dp = 2.dp,
  onFocused: (() -> Unit)? = null,
  content: @Composable BoxScope.(isFocused: Boolean) -> Unit,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isFocused by interactionSource.collectIsFocusedAsState()
  val isHovered by interactionSource.collectIsHoveredAsState()
  val isHighlighted = isFocused || isHovered

  LaunchedEffect(isFocused) {
    if (isFocused) {
      onFocused?.invoke()
    }
  }

  val scale by
    animateFloatAsState(
      targetValue = if (isHighlighted && enabled) focusScale else 1f,
      animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.78f),
      label = "focusScale",
    )

  val borderWidth by
    animateDpAsState(
      targetValue =
        if (isFocused) StremoTheme.tokens.focusBorderWidth
        else if (isHovered) 1.5.dp
        else 1.dp,
      label = "focusBorderWidth",
    )

  val animatedContainer by
    animateColorAsState(
      targetValue = if (isHighlighted) focusedContainerColor else containerColor,
      label = "containerColor",
    )

  val borderBrush =
    if (isFocused) {
      StremoColors.FocusRingGradient
    } else if (isHovered) {
      Brush.linearGradient(listOf(StremoColors.ElectricBlue.copy(alpha = 0.7f), StremoColors.Violet))
    } else {
      Brush.linearGradient(listOf(unfocusedBorderColor, unfocusedBorderColor))
    }

  Surface(
    onClick = onClick,
    enabled = enabled,
    shape = shape,
    color = animatedContainer,
    tonalElevation = if (isHighlighted) tonalElevation + 4.dp else tonalElevation,
    border = BorderStroke(width = borderWidth, brush = borderBrush),
    interactionSource = interactionSource,
    modifier =
      modifier
        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
        .graphicsLayer {
          scaleX = scale
          scaleY = scale
        }
        .then(
          if (isFocused) {
            Modifier.shadow(
              elevation = 16.dp,
              shape = shape,
              ambientColor = StremoColors.ElectricBlue,
              spotColor = StremoColors.Violet,
            )
          } else {
            Modifier
          }
        ),
  ) {
    Box { content(isFocused) }
  }
}

@Composable
fun StremoActionButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  isPrimary: Boolean = true,
  enabled: Boolean = true,
  content: @Composable BoxScope.(isFocused: Boolean) -> Unit,
) {
  StremoFocusCard(
    onClick = onClick,
    enabled = enabled,
    shape = RoundedCornerShape(12.dp),
    containerColor =
      if (isPrimary) StremoColors.VioletDeep else StremoColors.SurfaceNavy.copy(alpha = 0.92f),
    focusedContainerColor =
      if (isPrimary) StremoColors.Violet else StremoColors.ElevatedNavy,
    unfocusedBorderColor =
      if (isPrimary) StremoColors.VioletBright.copy(alpha = 0.6f) else StremoColors.BorderBright,
    focusScale = 1.04f,
    modifier = modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
    content = content,
  )
}
