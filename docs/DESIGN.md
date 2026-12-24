# Design System — Apple-Inspired Liquid Glass (`v2-rust-glass`)

Source tokens adapted from `VoltAgent/awesome-design-md` (`design-md/apple/DESIGN.md`) for Android Jetpack Compose (`minSdk 31+`).

## Core Principle
- UI chrome recedes so content speaks: translucent floating top bars, pills, and docks (`GlassSurface`, `FloatingGlassBar`, `GlassToolHeader`).
- Content surfaces remain solid and legible with strong ink contrast (`palette.solidContentCard`).
- One primary interactive blue carries the main action per screen.

## Color Tokens (from `VoltAgent/awesome-design-md/design-md/apple/DESIGN.md`)
- `primary`: `#0066cc`
- `primary-focus`: `#0071e3`
- `primary-on-dark`: `#2997ff`
- `ink` / `body`: `#1d1d1f`
- `body-on-dark`: `#ffffff`
- `body-muted`: `#cccccc`
- `ink-muted-80`: `#333333`
- `ink-muted-48`: `#7a7a7a`
- `divider-soft`: `#f0f0f0`
- `hairline`: `#e0e0e0`
- `canvas`: `#ffffff`
- `canvas-parchment`: `#f5f5f7`
- `surface-pearl`: `#fafafc`
- `surface-tile-1`: `#272729`
- `surface-tile-2`: `#2a2a2c`
- `surface-tile-3`: `#252527`
- `surface-black`: `#000000`
- `surface-chip-translucent`: `#d2d2d7`

## Compose Surfaces
- `ToolsScreen.kt`: `GlassToolHeader` + floating `FloatingGlassBar` dock + `GlassPillButton("Terminal")` + solid rounded cards.
- `ToolsTerminalScreen.kt`: `GlassToolHeader` with `Stop` / `Re-check` pill + `rustEngine` probe status line.
- `ModelPageAppBar.kt`: `CenterAlignedTopAppBar` tinted with `GlassTokens.palette().fillTop.copy(alpha = 0.88f)` and matching ink contrast.
