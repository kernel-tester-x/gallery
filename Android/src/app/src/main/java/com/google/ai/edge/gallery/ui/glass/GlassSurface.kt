package com.google.ai.edge.gallery.ui.glass

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Semantic Apple-inspired Liquid Glass tokens for Jetpack Compose (minSdk 31+).
 *
 * Principle (matching ArtefactApp/Artefact DESIGN.md & Apple HIG):
 * - Chrome floats over content as translucent glass (toolbars, bottom pills, action capsules).
 * - Content surfaces remain solid and legible with strong ink contrast.
 * - One primary accent (`Sky`) carries the main action per screen.
 */
@Immutable
data class GlassPalette(
  val fillTop: Color,
  val fillBottom: Color,
  val border: Color,
  val ink: Color,
  val inkSoft: Color,
  val accentSky: Color,
  val accentTomato: Color,
  val solidContentCard: Color,
  val elevationShadow: Color,
)

object GlassTokens {
  val Sky = Color(0xFF0A84FF)
  val Tomato = Color(0xFFFF453A)

  @Composable
  fun palette(darkTheme: Boolean = isSystemInDarkTheme()): GlassPalette {
    return if (darkTheme) {
      GlassPalette(
        fillTop = Color(0xCC22262E),
        fillBottom = Color(0xB8181B21),
        border = Color(0x3DFFFFFF),
        ink = Color(0xFFF5F7FA),
        inkSoft = Color(0xB8E5E9F0),
        accentSky = Sky,
        accentTomato = Tomato,
        solidContentCard = Color(0xFF1A1D24),
        elevationShadow = Color(0x66000000),
      )
    } else {
      GlassPalette(
        fillTop = Color(0xDCF7F9FC),
        fillBottom = Color(0xC8EAF0F7),
        border = Color(0x99FFFFFF),
        ink = Color(0xFF111418),
        inkSoft = Color(0xB328303A),
        accentSky = Color(0xFF007AFF),
        accentTomato = Color(0xFFFF3B30),
        solidContentCard = Color(0xFFFFFFFF),
        elevationShadow = Color(0x22000000),
      )
    }
  }
}

/**
 * Floating translucent surface with a specular top-edge border and subtle depth.
 * Use strictly for chrome (top bars, floating docks, quick-preview cards).
 */
@Composable
fun GlassSurface(
  modifier: Modifier = Modifier,
  shape: Shape = RoundedCornerShape(24.dp),
  elevation: Dp = 10.dp,
  palette: GlassPalette = GlassTokens.palette(),
  contentAlignment: Alignment = Alignment.TopStart,
  content: @Composable BoxScope.() -> Unit,
) {
  Box(
    modifier = modifier
      .shadow(elevation = elevation, shape = shape, ambientColor = palette.elevationShadow, spotColor = palette.elevationShadow)
      .clip(shape)
      .background(Brush.verticalGradient(listOf(palette.fillTop, palette.fillBottom)))
      .border(BorderStroke(0.8.dp, palette.border), shape),
    contentAlignment = contentAlignment,
    content = content,
  )
}

/**
 * Full-width floating capsule bar for navigation or bottom dock actions.
 */
@Composable
fun FloatingGlassBar(
  modifier: Modifier = Modifier,
  contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
  horizontalArrangement: Arrangement.Horizontal = Arrangement.SpaceBetween,
  palette: GlassPalette = GlassTokens.palette(),
  content: @Composable RowScope.() -> Unit,
) {
  GlassSurface(
    modifier = modifier.fillMaxWidth(),
    shape = CircleShape,
    elevation = 12.dp,
    palette = palette,
  ) {
    CompositionLocalProvider(LocalContentColor provides palette.ink) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = horizontalArrangement,
        content = content,
      )
    }
  }
}

/**
 * Spring-responsive pill CTA button (48.dp min touch height for accessibility).
 */
@Composable
fun GlassPillButton(
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  accent: Color = GlassTokens.Sky,
  contentColor: Color = Color.White,
) {
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (pressed && enabled) 0.96f else 1f,
    animationSpec = spring(
      dampingRatio = Spring.DampingRatioMediumBouncy,
      stiffness = Spring.StiffnessMediumLow,
    ),
    label = "pillScale",
  )

  Box(
    modifier = modifier
      .graphicsLayer {
        scaleX = scale
        scaleY = scale
        alpha = if (enabled) 1f else 0.45f
      }
      .defaultMinSize(minHeight = 48.dp)
      .clip(CircleShape)
      .background(accent)
      .clickable(
        enabled = enabled,
        interactionSource = interaction,
        indication = null,
        role = Role.Button,
        onClick = onClick,
      )
      .padding(horizontal = 20.dp, vertical = 12.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      color = contentColor,
      style = MaterialTheme.typography.labelLarge,
      fontWeight = FontWeight.SemiBold,
      maxLines = 1,
    )
  }
}

/**
 * 48.dp circular glass icon button with spring press feedback.
 */
@Composable
fun GlassIconButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  palette: GlassPalette = GlassTokens.palette(),
  content: @Composable BoxScope.() -> Unit,
) {
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (pressed) 0.92f else 1f,
    animationSpec = spring(stiffness = Spring.StiffnessMedium),
    label = "iconScale",
  )

  GlassSurface(
    modifier = modifier
      .size(48.dp)
      .graphicsLayer {
        scaleX = scale
        scaleY = scale
      }
      .clickable(
        interactionSource = interaction,
        indication = null,
        role = Role.Button,
        onClick = onClick,
      ),
    shape = CircleShape,
    elevation = 6.dp,
    palette = palette,
    contentAlignment = Alignment.Center,
    content = content,
  )
}

/**
 * Shared Apple-inspired motion specs for tactile, non-janky Compose animations.
 * Keeps high-frequency list scrolling free of layout thrash while giving every
 * button and card crisp spring press momentum.
 */
object GlassMotion {
  fun pressSpring() = spring<Float>(
    dampingRatio = 0.72f,
    stiffness = 420f,
  )

  fun iconPressSpring() = spring<Float>(
    dampingRatio = 0.75f,
    stiffness = 500f,
  )
}

/**
 * Adds tactile spring press momentum (`scaleX`/`scaleY` on the GPU graphicsLayer,
 * zero relayout) to any existing button, card, or pill while keeping its original shape.
 */
@Composable
fun Modifier.glassPressBounce(
  interactionSource: MutableInteractionSource,
  enabled: Boolean = true,
  pressedScale: Float = 0.96f,
): Modifier {
  val pressed by interactionSource.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (pressed && enabled) pressedScale else 1f,
    animationSpec = GlassMotion.pressSpring(),
    label = "glassPressScale",
  )
  return this.graphicsLayer {
    scaleX = scale
    scaleY = scale
  }
}

/**
 * Applies translucent Liquid Glass gradient fill + crisp specular border while
 * preserving the caller's exact [shape]. Zero RenderEffect blur overhead so scrolling
 * stays smooth on mid-range Snapdragon devices.
 */
fun Modifier.glassChrome(
  shape: Shape,
  palette: GlassPalette,
  borderWidth: Dp = 0.8.dp,
): Modifier =
  this
    .clip(shape)
    .background(Brush.verticalGradient(listOf(palette.fillTop, palette.fillBottom)))
    .border(BorderStroke(borderWidth, palette.border), shape)
