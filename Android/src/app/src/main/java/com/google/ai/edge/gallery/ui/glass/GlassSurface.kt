package com.google.ai.edge.gallery.ui.glass

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.GlassShaderWarmup
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import kotlinx.coroutines.android.awaitFrame

val LocalBackdrop = staticCompositionLocalOf<Backdrop> { emptyBackdrop() }

private val GlassHighlightSpec = Highlight.Default.copy(width = 0.75.dp, alpha = 0.85f)
private val GlassHighlightProvider: () -> Highlight = { GlassHighlightSpec }
private val PillShapeProvider: () -> Shape = { CircleShape }

private val PillRimBorder = BorderStroke(
  width = 1.dp,
  brush = Brush.linearGradient(
    colorStops = arrayOf(
      0.0f to Color.White.copy(alpha = 0.58f),
      0.45f to Color.White.copy(alpha = 0.16f),
      1.0f to Color.White.copy(alpha = 0.34f),
    ),
    start = Offset.Zero,
    end = Offset.Infinite,
  ),
)

private val PillFillBrush = Brush.verticalGradient(
  colors = listOf(
    Color.White.copy(alpha = 0.20f),
    Color.Transparent,
    Color.Black.copy(alpha = 0.16f),
  ),
)

private val LightStageColors = listOf(Color(0xFFF3F6FC), Color(0xFFE9EFF8), Color(0xFFF0F4FA))
private val DarkOrb1Colors = listOf(Color(0x241B4D89), Color.Transparent)
private val DarkOrb2Colors = listOf(Color(0x1C342B63), Color.Transparent)
private val DarkOrb3Colors = listOf(Color(0x1A183B4E), Color.Transparent)

@Composable
fun GalleryGlassStage(
  modifier: Modifier = Modifier,
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable BoxScope.() -> Unit,
) {
  val backdrop = rememberLayerBackdrop()

  // Incrementally pre-compile AGSL shaders across initial frames to prevent first-scroll jank.
  LaunchedEffect(Unit) {
    while (GlassShaderWarmup.next()) {
      awaitFrame()
    }
  }

  Box(modifier = modifier.fillMaxSize()) {
    Box(
      modifier = Modifier
        .matchParentSize()
        .layerBackdrop(backdrop)
        .drawWithCache {
          if (darkTheme) {
            val r = size.maxDimension * 0.58f
            val c1 = Offset(size.width * 0.12f, size.height * 0.18f)
            val c2 = Offset(size.width * 0.90f, size.height * 0.42f)
            val c3 = Offset(size.width * 0.35f, size.height * 0.88f)
            val b1 = Brush.radialGradient(colors = DarkOrb1Colors, center = c1, radius = r)
            val b2 = Brush.radialGradient(colors = DarkOrb2Colors, center = c2, radius = r * 0.95f)
            val b3 = Brush.radialGradient(colors = DarkOrb3Colors, center = c3, radius = r * 0.9f)
            onDrawBehind {
              drawRect(Color(0xFF0E0E10))
              drawCircle(brush = b1, radius = r, center = c1)
              drawCircle(brush = b2, radius = r * 0.95f, center = c2)
              drawCircle(brush = b3, radius = r * 0.9f, center = c3)
            }
          } else {
            val bg = Brush.verticalGradient(LightStageColors)
            onDrawBehind {
              drawRect(bg)
            }
          }
        },
    )
    CompositionLocalProvider(LocalBackdrop provides backdrop) {
      Box(modifier = Modifier.matchParentSize(), content = content)
    }
  }
}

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

  private val DarkPalette = GlassPalette(
    fillTop = Color(0x78282D38),
    fillMid = Color(0x661C2029),
    fillBottom = Color(0x7014171E),
    borderTopLeft = Color(0x6EFFFFFF),
    borderMid = Color(0x24FFFFFF),
    borderBottomRight = Color(0x42D8E6FF),
    innerSheenTop = Color(0x18FFFFFF),
    innerDepthBottom = Color(0x26000000),
    border = Color(0x4DFFFFFF),
    ink = Color(0xFFF5F7FA),
    inkSoft = Color(0xBFE5E9F0),
    accentSky = Sky,
    accentSkyDeep = SkyDeep,
    accentTomato = Tomato,
    solidContentCard = Color(0xFF1A1D24),
    elevationShadow = Color(0x88000000),
  )

  private val LightPalette = GlassPalette(
    fillTop = Color(0xA6FFFFFF),
    fillMid = Color(0x8CF1F5FB),
    fillBottom = Color(0x96E6ECF5),
    borderTopLeft = Color(0xF0FFFFFF),
    borderMid = Color(0x80FFFFFF),
    borderBottomRight = Color(0xA6D2DDF0),
    innerSheenTop = Color(0x3DFFFFFF),
    innerDepthBottom = Color(0x10000000),
    border = Color(0xB3FFFFFF),
    ink = Color(0xFF111418),
    inkSoft = Color(0xB828303A),
    accentSky = Color(0xFF007AFF),
    accentSkyDeep = Color(0xFF005EC4),
    accentTomato = Color(0xFFFF3B30),
    solidContentCard = Color(0xFFFFFFFF),
    elevationShadow = Color(0x2E000000),
  )

  @Composable
  fun palette(darkTheme: Boolean = isSystemInDarkTheme()): GlassPalette =
    if (darkTheme) DarkPalette else LightPalette
}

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
  val backdrop = LocalBackdrop.current
  val density = LocalDensity.current
  val blurPx = remember(density) { with(density) { 12.dp.toPx() } }
  val lensHeightPx = remember(density) { with(density) { 10.dp.toPx() } }
  val lensAmountPx = remember(density) { with(density) { 20.dp.toPx() } }

  val effectsBlock: BackdropEffectScope.() -> Unit =
    remember(blurPx, lensHeightPx, lensAmountPx) {
      {
        vibrancy()
        blur(blurPx)
        lens(
          refractionHeight = lensHeightPx,
          refractionAmount = lensAmountPx,
          depthEffect = true,
          chromaticAberration = false,
        )
      }
    }
  val onDrawSurfaceBlock: DrawScope.() -> Unit =
    remember(accent) {
      val tinted = accent.copy(alpha = 0.84f)
      {
        drawRect(tinted)
        drawRect(PillFillBrush)
      }
    }

  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (pressed && enabled) 0.955f else 1f,
    animationSpec = GlassMotion.pressSpring(),
    label = "pillScale",
  )

  Box(
    modifier = modifier
      .graphicsLayer {
        scaleX = scale
        scaleY = scale
        alpha = if (enabled) 1f else 0.45f
      }
      .defaultMinSize(minHeight = 44.dp)
      .shadow(
        elevation = 8.dp,
        shape = CircleShape,
        ambientColor = accent.copy(alpha = 0.32f),
        spotColor = accent.copy(alpha = 0.45f),
      )
      .drawBackdrop(
        backdrop = backdrop,
        shape = PillShapeProvider,
        effects = effectsBlock,
        highlight = GlassHighlightProvider,
        shadow = null,
        onDrawSurface = onDrawSurfaceBlock,
      )
      .border(PillRimBorder, CircleShape)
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

object GlassMotion {
  private val PressSpring = spring<Float>(
    dampingRatio = 0.70f,
    stiffness = 420f,
  )

  private val IconPressSpring = spring<Float>(
    dampingRatio = 0.74f,
    stiffness = 500f,
  )

  fun pressSpring() = PressSpring

  fun iconPressSpring() = IconPressSpring
}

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

@Composable
fun Modifier.glassChrome(
  shape: Shape,
  palette: GlassPalette,
  borderWidth: Dp = 1.dp,
): Modifier {
  val backdrop = LocalBackdrop.current
  val density = LocalDensity.current
  val blurPx = remember(density) { with(density) { 14.dp.toPx() } }
  val lensHeightPx = remember(density) { with(density) { 12.dp.toPx() } }
  val lensAmountPx = remember(density) { with(density) { 24.dp.toPx() } }
  val isCornerBased = shape is CornerBasedShape

  val shapeBlock = remember(shape) { { shape } }
  val effectsBlock: BackdropEffectScope.() -> Unit =
    remember(blurPx, lensHeightPx, lensAmountPx, isCornerBased) {
      {
        vibrancy()
        blur(blurPx)
        if (isCornerBased) {
          lens(
            refractionHeight = lensHeightPx,
            refractionAmount = lensAmountPx,
            depthEffect = true,
            chromaticAberration = false,
          )
        }
      }
    }
  val onDrawSurfaceBlock: DrawScope.() -> Unit =
    remember(palette) {
      val bodyBrush = Brush.verticalGradient(
        colorStops = arrayOf(
          0.0f to palette.fillTop,
          0.48f to palette.fillMid,
          1.0f to palette.fillBottom,
        ),
      )
      val sheenBrush = Brush.verticalGradient(
        colorStops = arrayOf(
          0.0f to palette.innerSheenTop,
          0.24f to Color.Transparent,
          0.76f to Color.Transparent,
          1.0f to palette.innerDepthBottom,
        ),
      )
      {
        drawRect(bodyBrush)
        drawRect(sheenBrush)
      }
    }
  val borderStroke = remember(palette, borderWidth) {
    BorderStroke(borderWidth, glassSpecularRimBrush(palette))
  }

  return this
    .drawBackdrop(
      backdrop = backdrop,
      shape = shapeBlock,
      effects = effectsBlock,
      highlight = GlassHighlightProvider,
      shadow = null,
      onDrawSurface = onDrawSurfaceBlock,
    )
    .border(borderStroke, shape)
}
