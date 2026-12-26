package com.google.ai.edge.gallery.ui.glass

import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.ai.edge.gallery.proto.Theme
import com.google.ai.edge.gallery.ui.theme.AppFont
import com.google.ai.edge.gallery.ui.theme.Candy
import com.google.ai.edge.gallery.ui.theme.ClearTheme
import com.google.ai.edge.gallery.ui.theme.ClearType
import com.google.ai.edge.gallery.ui.theme.ThemeSettings
import com.google.ai.edge.gallery.ui.theme.clear
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.GlassShaderWarmup
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow

private val GlassHighlightSpec = Highlight.Default.copy(width = 0.75.dp, alpha = 0.85f)
private val NoShadowProvider: () -> Shadow? = { null }
private val CircleShapeProvider: () -> Shape = { CircleShape }

private val PillRimBrush = Brush.linearGradient(
  colorStops = arrayOf(
    0.0f to Color.White.copy(alpha = 0.58f),
    0.45f to Color.White.copy(alpha = 0.16f),
    1.0f to Color.White.copy(alpha = 0.34f),
  ),
  start = Offset.Zero,
  end = Offset.Infinite,
)

private val PillRimBorder = BorderStroke(1.dp, PillRimBrush)

private val PillFillBrush = Brush.verticalGradient(
  colors = listOf(
    Color.White.copy(alpha = 0.20f),
    Color.Transparent,
    Color.Black.copy(alpha = 0.16f),
  ),
)

/**
 * Root glass stage wired directly to Artefact's Liquid Glass engine:
 * - Loads persisted [GlassSettings], [MotionSettings], and [AppFont].
 * - Provides [ClearTheme], [ProvideGlassHaptics], [ProvideScreenInk], [LocalBackdrop],
 *   and [LocalGlassOverlayHost] / [GlassOverlayLayer].
 * - Paints Artefact's [Aurora] (with [AuroraMoods.Desk] sky painting in light mode),
 *   glossy Liquid wallpaper, or custom user wallpaper behind the glass layer.
 *
 * Canonical [LocalBackdrop] lives in `Backdrops.kt` and [GlassMotion] lives in `Motion.kt`.
 */
@Composable
fun GalleryGlassStage(
  modifier: Modifier = Modifier,
  darkTheme: Boolean = (isSystemInDarkTheme() || ThemeSettings.themeOverride.value == Theme.THEME_DARK) &&
    ThemeSettings.themeOverride.value != Theme.THEME_LIGHT,
  mood: AuroraMood = AuroraMoods.Desk,
  content: @Composable BoxScope.() -> Unit,
) {
  val context = LocalContext.current
  remember(context) {
    GlassSettings.load(context)
    AppFont.load(context)
    true
  }

  val backdrop = rememberLayerBackdrop()
  val overlayHost = remember { GlassOverlayHost() }

  // Stagger AGSL RuntimeShader compilation one shader per frame to prevent first-scroll jank.
  LaunchedEffect(Unit) {
    while (withFrameNanos { GlassShaderWarmup.next() }) {
      // Advances warmup by one shader per frame on Android 13+.
    }
  }

  ClearTheme(darkTheme = darkTheme, cleanAppearance = false) {
    ProvideGlassHaptics {
      ProvideScreenInk(enabled = GlassSettings.adaptive) {
        CompositionLocalProvider(LocalGlassOverlayHost provides overlayHost) {
          Box(modifier = modifier.fillMaxSize()) {
            Box(modifier = Modifier.matchParentSize().layerBackdrop(backdrop)) {
              Aurora(mood = mood, modifier = Modifier.matchParentSize())
            }
            CompositionLocalProvider(LocalBackdrop provides backdrop) {
              Box(modifier = Modifier.matchParentSize(), content = content)
              GlassOverlayLayer(overlayHost)
            }
          }
        }
      }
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

private val DarkGlassPalette = GlassPalette(
  fillTop = Color(0x78282D38),
  fillMid = Color(0x661C2029),
  fillBottom = Color(0x7014171E),
  borderTopLeft = Color(0x6EFFFFFF),
  borderMid = Color(0x24FFFFFF),
  borderBottomRight = Color(0x42D8E6FF),
  innerSheenTop = Color(0x18FFFFFF),
  innerDepthBottom = Color(0x26000000),
  border = Color(0x4DFFFFFF),
  ink = Color(0xFFEEF1FF),
  inkSoft = Color(0xBFE5E9F0),
  accentSky = Candy.Sky,
  accentSkyDeep = Color(0xFF0066D6),
  accentTomato = Candy.Tomato,
  solidContentCard = Color(0xFF1A1B3C),
  elevationShadow = Color(0x88000000),
)

private val LightGlassPalette = GlassPalette(
  fillTop = Color(0xA6FFFFFF),
  fillMid = Color(0x8CF1F5FB),
  fillBottom = Color(0x96E6ECF5),
  borderTopLeft = Color(0xF0FFFFFF),
  borderMid = Color(0x80FFFFFF),
  borderBottomRight = Color(0xA6D2DDF0),
  innerSheenTop = Color(0x3DFFFFFF),
  innerDepthBottom = Color(0x10000000),
  border = Color(0xB3FFFFFF),
  ink = Color(0xFF172033),
  inkSoft = Color(0xB828303A),
  accentSky = Candy.Sky,
  accentSkyDeep = Color(0xFF005EC4),
  accentTomato = Candy.Tomato,
  solidContentCard = Color(0xFFFFFFFF),
  elevationShadow = Color(0x2E000000),
)

private fun buildSpecularRimBrush(palette: GlassPalette): Brush =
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

private val DarkSpecularRimBrush = buildSpecularRimBrush(DarkGlassPalette)
private val LightSpecularRimBrush = buildSpecularRimBrush(LightGlassPalette)

object GlassTokens {
  val Sky = Candy.Sky
  val SkyDeep = Color(0xFF0066D6)
  val Tomato = Candy.Tomato

  @Composable
  fun palette(darkTheme: Boolean = clear.dark): GlassPalette =
    if (darkTheme) DarkGlassPalette else LightGlassPalette
}

fun glassSpecularRimBrush(palette: GlassPalette): Brush =
  when (palette) {
    DarkGlassPalette -> DarkSpecularRimBrush
    LightGlassPalette -> LightSpecularRimBrush
    else -> buildSpecularRimBrush(palette)
  }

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
  val style = GlassSettings.style
  val haptics = LocalHaptics.current
  val blurPx = with(density) { 12.dp.toPx() }
  val lensHeightPx = with(density) { 10.dp.toPx() }
  val lensAmountPx = with(density) { 20.dp.toPx() }

  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val scaleState = animateFloatAsState(
    targetValue = if (pressed && enabled) 0.955f else 1f,
    animationSpec = GlassMotion.pressSpring(),
    label = "pillScale",
  )

  val surfaceTint = remember(accent, style.tint) { accent.copy(alpha = (0.84f * style.tint.coerceIn(0.6f, 1.3f)).coerceIn(0.55f, 0.95f)) }
  val ambientShadow = remember(accent) { accent.copy(alpha = 0.32f) }
  val spotShadow = remember(accent) { accent.copy(alpha = 0.45f) }
  val useSolid = solidGlass

  val baseModifier = modifier
    .graphicsLayer {
      val s = scaleState.value
      scaleX = s
      scaleY = s
      alpha = if (enabled) 1f else 0.45f
    }
    .defaultMinSize(minHeight = 44.dp)
    .shadow(
      elevation = 8.dp,
      shape = CircleShape,
      ambientColor = ambientShadow,
      spotColor = spotShadow,
    )

  val chromeModifier = if (useSolid) {
    baseModifier
      .clip(CircleShape)
      .background(accent)
  } else {
    val effectsBlock = remember<BackdropEffectScope.() -> Unit>(style, blurPx, lensHeightPx, lensAmountPx) {
      {
        glassEffects(
          style = style,
          blurPx = blurPx,
          refractionHeightPx = lensHeightPx,
          refractionAmountPx = lensAmountPx,
          depthEffect = true,
        )
      }
    }
    val highlightProvider = remember<() -> Highlight?>(style) {
      { glassHighlight(style, GlassHighlightSpec) }
    }
    val onDrawSurfaceBlock = remember<DrawScope.() -> Unit>(surfaceTint) {
      {
        drawRect(surfaceTint)
        drawRect(PillFillBrush)
      }
    }
    baseModifier
      .drawBackdrop(
        backdrop = backdrop,
        shape = CircleShapeProvider,
        effects = effectsBlock,
        highlight = highlightProvider,
        shadow = NoShadowProvider,
        onDrawSurface = onDrawSurfaceBlock,
      )
      .border(PillRimBorder, CircleShape)
  }

  Box(
    modifier = chromeModifier
      .clickable(
        enabled = enabled,
        interactionSource = interaction,
        indication = null,
        role = Role.Button,
        onClick = {
          haptics?.play(Feel.Tap)
          onClick()
        },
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
        style = ClearType.Label,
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
  val haptics = LocalHaptics.current
  val scaleState = animateFloatAsState(
    targetValue = if (pressed) 0.91f else 1f,
    animationSpec = GlassMotion.iconPressSpring(),
    label = "iconScale",
  )

  GlassSurface(
    modifier = modifier
      .size(48.dp)
      .graphicsLayer {
        val s = scaleState.value
        scaleX = s
        scaleY = s
      }
      .clickable(
        interactionSource = interaction,
        indication = null,
        role = Role.Button,
        onClick = {
          haptics?.play(Feel.Tap)
          onClick()
        },
      ),
    shape = CircleShape,
    elevation = 8.dp,
    palette = palette,
    borderWidth = 1.dp,
    contentAlignment = Alignment.Center,
    content = content,
  )
}

@Composable
fun Modifier.glassPressBounce(
  interactionSource: MutableInteractionSource,
  enabled: Boolean = true,
  pressedScale: Float = 0.96f,
): Modifier {
  val pressed by interactionSource.collectIsPressedAsState()
  val scaleState = animateFloatAsState(
    targetValue = if (pressed && enabled) pressedScale else 1f,
    animationSpec = GlassMotion.pressSpring(),
    label = "glassPressScale",
  )
  return this.graphicsLayer {
    val s = scaleState.value
    scaleX = s
    scaleY = s
  }
}

@Composable
fun Modifier.glassChrome(
  shape: Shape,
  palette: GlassPalette,
  borderWidth: Dp = 1.dp,
): Modifier {
  val borderStroke = remember(borderWidth, palette) {
    BorderStroke(borderWidth, glassSpecularRimBrush(palette))
  }
  if (solidGlass) {
    return this
      .clip(shape)
      .background(palette.solidContentCard)
      .border(borderStroke, shape)
  }

  val backdrop = LocalBackdrop.current
  val density = LocalDensity.current
  val style = GlassSettings.style
  val blurPx = with(density) { 14.dp.toPx() }
  val lensHeightPx = with(density) { 12.dp.toPx() }
  val lensAmountPx = with(density) { 24.dp.toPx() }
  val isCornerBased = shape is CornerBasedShape

  val shapeProvider = remember<() -> Shape>(shape) { { shape } }
  val effectsBlock = remember<BackdropEffectScope.() -> Unit>(
    style,
    isCornerBased,
    blurPx,
    lensHeightPx,
    lensAmountPx,
  ) {
    {
      glassEffects(
        style = style,
        blurPx = blurPx,
        refractionHeightPx = if (isCornerBased) lensHeightPx else 0f,
        refractionAmountPx = if (isCornerBased) lensAmountPx else 0f,
        depthEffect = isCornerBased,
      )
    }
  }
  val highlightProvider = remember<() -> Highlight?>(style) {
    { glassHighlight(style, GlassHighlightSpec) }
  }
  val bodyBrush = remember(palette, style.tint) {
    Brush.verticalGradient(
      colorStops = arrayOf(
        0.0f to palette.fillTop.glassTint(style),
        0.48f to palette.fillMid.glassTint(style),
        1.0f to palette.fillBottom.glassTint(style),
      ),
    )
  }
  val sheenBrush = remember(palette) {
    Brush.verticalGradient(
      colorStops = arrayOf(
        0.0f to palette.innerSheenTop,
        0.24f to Color.Transparent,
        0.76f to Color.Transparent,
        1.0f to palette.innerDepthBottom,
      ),
    )
  }
  val onDrawSurfaceBlock = remember<DrawScope.() -> Unit>(bodyBrush, sheenBrush) {
    {
      drawRect(bodyBrush)
      drawRect(sheenBrush)
    }
  }

  return this
    .drawBackdrop(
      backdrop = backdrop,
      shape = shapeProvider,
      effects = effectsBlock,
      highlight = highlightProvider,
      shadow = NoShadowProvider,
      onDrawSurface = onDrawSurfaceBlock,
    )
    .border(borderStroke, shape)
}
