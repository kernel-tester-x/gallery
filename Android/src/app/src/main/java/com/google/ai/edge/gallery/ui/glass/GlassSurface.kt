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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Multi-layer Apple iOS 26–inspired Liquid Glass tokens for Jetpack Compose (minSdk 31+).
 *
 * Designed specifically for Gallery's dark background (#0E0E10) and light theme:
 * - Translucent vertical gradient body with inner top specular sheen
 * - Diagonal bright-to-soft-to-glint specular rim highlight (1.dp lens edge)
 * - Soft inner bottom depth shadow for genuine convex glass thickness
 * - GPU graphicsLayer spring bounce on press with zero layout thrash
 */
@Immutable
data class GlassPalette(
  val fillTop: Color,
  val fillMid: Color,
  val fillBottom: Color,
  val borderTopLeft: Color,
  val borderMid: Color,
  val borderBottomRight: Color,
  val innerSheenTop: Color,
  val innerDepthBottom: Color,
  val border: Color,
  val ink: Color,
  val inkSoft: Color,
  val accentSky: Color,
  val accentSkyDeep: Color,
  val accentTomato: Color,
  val solidContentCard: Color,
  val elevationShadow: Color,
)

object GlassTokens {
  val Sky = Color(0xFF0A84FF)
  val SkyDeep = Color(0xFF0066D6)
  val Tomato = Color(0xFFFF453A)

  @Composable
  fun palette(darkTheme: Boolean = isSystemInDarkTheme()): GlassPalette {
    return if (darkTheme) {
      GlassPalette(
        fillTop = Color(0xCC2A2F3A),
        fillMid = Color(0xB81D2129),
        fillBottom = Color(0xC215181F),
        borderTopLeft = Color(0x6EFFFFFF),
        borderMid = Color(0x24FFFFFF),
        borderBottomRight = Color(0x42D8E6FF),
        innerSheenTop = Color(0x1CFFFFFF),
        innerDepthBottom = Color(0x2E000000),
        border = Color(0x4DFFFFFF),
        ink = Color(0xFFF5F7FA),
        inkSoft = Color(0xBFE5E9F0),
        accentSky = Sky,
        accentSkyDeep = SkyDeep,
        accentTomato = Tomato,
        solidContentCard = Color(0xFF1A1D24),
        elevationShadow = Color(0x88000000),
      )
    } else {
      GlassPalette(
        fillTop = Color(0xE8FFFFFF),
        fillMid = Color(0xD4F1F5FB),
        fillBottom = Color(0xDCE6ECF5),
        borderTopLeft = Color(0xF0FFFFFF),
        borderMid = Color(0x80FFFFFF),
        borderBottomRight = Color(0xA6D2DDF0),
        innerSheenTop = Color(0x4DFFFFFF),
        innerDepthBottom = Color(0x12000000),
        border = Color(0xB3FFFFFF),
        ink = Color(0xFF111418),
        inkSoft = Color(0xB828303A),
        accentSky = Color(0xFF007AFF),
        accentSkyDeep = Color(0xFF005EC4),
        accentTomato = Color(0xFFFF3B30),
        solidContentCard = Color(0xFFFFFFFF),
        elevationShadow = Color(0x2E000000),
      )
    }
  }
}

/**
 * Multi-layer diagonal specular glass rim brush resembling iOS 26 lens refraction edges.
 */
fun glassSpecularRimBrush(palette: GlassPalette): Brush =
  Brush.linearGradient(
    colorStops = arrayOf(
      0.0f to palette.borderTopLeft,
      0.38f to palette.borderMid,
      0.72f to palette.borderMid.copy(alpha = palette.borderMid.alpha * 0.55f),
      1.0f to palette.borderBottomRight,
    ),
    start = Offset.Zero,
    end = Offset.Infinite,
  )

/**
 * Multi-layer Liquid Glass translucent surface with specular top-left rim,
 * soft inner lens sheen, deep bottom edge, and ambient shadow.
 */
@Composable
fun GlassSurface(
  modifier: Modifier = Modifier,
  shape: Shape = RoundedCornerShape(24.dp),
  elevation: Dp = 10.dp,
  palette: GlassPalette = GlassTokens.palette(),
  borderWidth: Dp = 1.dp,
  contentAlignment: Alignment = Alignment.TopStart,
  content: @Composable BoxScope.() -> Unit,
) {
  Box(
    modifier = modifier
      .shadow(
        elevation = elevation,
        shape = shape,
        ambientColor = palette.elevationShadow,
        spotColor = palette.elevationShadow,
      )
      .glassChrome(shape = shape, palette = palette, borderWidth = borderWidth),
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
    elevation = 14.dp,
    palette = palette,
    borderWidth = 1.dp,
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
 * Spring-responsive Liquid Glass pill CTA button (44–48.dp touch target) with
 * vertical gloss highlight and specular lens rim.
 */
@Composable
fun GlassPillButton(
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  accent: Color = GlassTokens.Sky,
  contentColor: Color = Color.White,
  leadingContent: (@Composable RowScope.() -> Unit)? = null,
) {
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (pressed && enabled) 0.955f else 1f,
    animationSpec = GlassMotion.pressSpring(),
    label = "pillScale",
  )
  val rimBrush = Brush.linearGradient(
    colorStops = arrayOf(
      0.0f to Color.White.copy(alpha = 0.55f),
      0.45f to Color.White.copy(alpha = 0.14f),
      1.0f to Color.White.copy(alpha = 0.30f),
    ),
    start = Offset.Zero,
    end = Offset.Infinite,
  )
  val fillBrush = Brush.verticalGradient(
    colors = listOf(
      Color.White.copy(alpha = 0.18f),
      Color.Transparent,
      Color.Black.copy(alpha = 0.16f),
    ),
  )

  Box(
    modifier = modifier
      .graphicsLayer {
        scaleX = scale
        scaleY = scale
        alpha = if (enabled) 1f else 0.45f
      }
      .defaultMinSize(minHeight = 44.dp)
      .shadow(elevation = 8.dp, shape = CircleShape, ambientColor = accent.copy(alpha = 0.32f), spotColor = accent.copy(alpha = 0.45f))
      .clip(CircleShape)
      .background(accent)
      .background(fillBrush)
      .border(BorderStroke(1.dp, rimBrush), CircleShape)
      .clickable(
        enabled = enabled,
        interactionSource = interaction,
        indication = null,
        role = Role.Button,
        onClick = onClick,
      )
      .padding(horizontal = 20.dp, vertical = 10.dp),
    contentAlignment = Alignment.Center,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      if (leadingContent != null) {
        leadingContent()
      }
      Text(
        text = label,
        color = contentColor,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
      )
    }
  }
}

/**
 * 48.dp circular real Liquid Glass icon button with diagonal specular rim and spring bounce.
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
    targetValue = if (pressed) 0.91f else 1f,
    animationSpec = GlassMotion.iconPressSpring(),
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
    elevation = 8.dp,
    palette = palette,
    borderWidth = 1.dp,
    contentAlignment = Alignment.Center,
    content = content,
  )
}

/**
 * Shared Apple-inspired motion specs for tactile, non-janky Compose animations.
 */
object GlassMotion {
  fun pressSpring() = spring<Float>(
    dampingRatio = 0.70f,
    stiffness = 420f,
  )

  fun iconPressSpring() = spring<Float>(
    dampingRatio = 0.74f,
    stiffness = 500f,
  )
}

/**
 * Adds tactile spring press momentum (`scaleX`/`scaleY` on the GPU graphicsLayer,
 * zero relayout) to any button, card, or pill while keeping its original shape.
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
 * Applies multi-layer iOS 26 Liquid Glass fill, top inner lens sheen, bottom inner depth,
 * and diagonal specular rim border while preserving the caller's exact [shape].
 * Zero RenderEffect blur stall so LazyColumn scrolling stays 60/120 fps on Snapdragon devices.
 */
fun Modifier.glassChrome(
  shape: Shape,
  palette: GlassPalette,
  borderWidth: Dp = 1.dp,
): Modifier =
  this
    .clip(shape)
    .background(
      Brush.verticalGradient(
        colorStops = arrayOf(
          0.0f to palette.fillTop,
          0.48f to palette.fillMid,
          1.0f to palette.fillBottom,
        ),
      )
    )
    .drawWithContent {
      drawContent()
      // Subtle top inner lens sheen (gives genuine curved glass reflection feel)
      drawRect(
        brush = Brush.verticalGradient(
          colorStops = arrayOf(
            0.0f to palette.innerSheenTop,
            0.22f to Color.Transparent,
            0.78f to Color.Transparent,
            1.0f to palette.innerDepthBottom,
          ),
        ),
      )
    }
    .border(BorderStroke(borderWidth, glassSpecularRimBrush(palette)), shape)
