# Design System — Artefact Liquid Glass (`v2-rust-glass`)

Adapted directly from `ArtefactApp/Artefact` (`DESIGN.md`, MIT OR Apache-2.0) and `Kyant0/AndroidLiquidGlass` (`com.kyant.backdrop`, Apache-2.0) for Android Jetpack Compose (`minSdk 31+`).

## Core Principle
- Content stands forward; chrome floats as live GPU-blurred, refracting Liquid Glass (`GlassStage` / `GalleryGlassStage`, `GlassSurface`, `FloatingGlassBar`, `GlassPill`, `GlassCircle`, `GlassChip`, `GlassToolHeader`).
- Everything responds to the finger (`InteractiveHighlight` AGSL press glow, `liquidPressTransform`, `LiquidStretchState`, `JellyPress`, `Feel` haptics).
- All glass, motion, and typography tokens are user-configurable live in **Settings ▸ Liquid glass & motion**.

## Ported Modules (`ui/glass/` & `ui/theme/`)
- `ArtefactTheme.kt`: `Candy` accents (`Sky`, `Tomato`, `Lemon`, `Lime`, `Mint`, `Grape`, `Bubblegum`, `Tangerine`), `CardTone` / `Tone`, `ClearColors`, `LightClear`, `DarkClear`, `Outfit`, `Jakarta`, `Fraunces`, `Serif`, `Doto`, `ClearType`, `AppFont`.
- `Style.kt`: `GlassStyle` presets (`Default`, `Frosted`, `Crystal`, `Lite`, `MenuFrost`, `MenuFrostDark`), `Wallpaper` (`Aurora`, `Liquid`, `Custom`), `GlassSettings`.
- `Motion.kt`: `MotionStyle` (`Calm`, `Normal`, `Bouncy`, `Jelly`), `EaseCurve`, `MotionSettings`, `Fluid`, `GlassMotion`.
- `Haptics.kt`: `Feel`, `Haptics`, `ProvideGlassHaptics`, `rememberFeel`.
- `Press.kt`, `Shapes.kt`, `Backdrops.kt`, `AdaptiveGlass.kt`, `AdaptiveInk.kt`, `Surfaces.kt`, `Buttons.kt`, `Controls.kt`, `Tabs.kt`, `Pages.kt`, `Loader.kt`, `Overlays.kt`, `MorphButton.kt`, `LiquidMorph.kt`, `SystemAccessibility.kt`.
- `GlassSurface.kt` & `GlassToolHeader.kt`: Gallery compatibility facade backed by Artefact's settings, motion, haptics, `Aurora` / `Liquid` wallpaper, and `GlassOverlayLayer`.

## Assets & Licenses
- Wallpapers & skies: `res/drawable/wallpaper_liquid_{dark,light}.jpg`, `res/drawable-nodpi/sky_{desk,thoughts,today}.png`.
- Fonts: `res/font/{outfit,jakarta,jakarta_italic,fraunces,dm_serif,dm_serif_italic,doto,bricolage}.ttf` (licenses in `assets/licences/OFL-*.txt`).
- See root `NOTICE` for full third-party attribution.
