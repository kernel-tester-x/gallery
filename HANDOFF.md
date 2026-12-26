# Gallery v2 (`v2-rust-glass`) Handoff

- **Repo**: `kernel-tester-x/gallery`
- **Verified v1 branch (DO NOT TOUCH)**: `gallery-tools` (`96149b09`, Run #48 green, tested on Moto G45 5G)
- **Active v2 branch**: `v2-rust-glass`
  - Remote `origin/v2-rust-glass`: `c0dfef43` (CI run `51966785517` **SUCCESS** in 10m 14s; `cargo test` 5/5 passed; all 4 `LOAD` segments in `libgallery_engine.so` `0x4000` 16 KB aligned; `libgallery_engine.so` 500,592 B + `libllama_server.so` 11,978,664 B inside `gallery-v2-rust-glass-debug-apk` artifact ID `17919128942`).
  - Old Dec 22 local commits preserved on local branch `local-v2-backup-dec22` (`c63d6e49`).
  - Local `v2-rust-glass` HEAD adds the full Artefact parity port:
    1. All 18 `Artefact` Liquid Glass modules (`ui/glass/*`: `Style`, `Motion`, `Haptics`, `Press`, `Shapes`, `Backdrops`, `AdaptiveGlass`, `AdaptiveInk`, `Surfaces`, `Buttons`, `Controls`, `Tabs`, `Pages`, `Loader`, `Overlays`, `MorphButton`, `LiquidMorph`, `SystemAccessibility`) + `ui/theme/ArtefactTheme.kt` (`Candy`, `CardTone`, `ClearColors`, `ClearType`).
    2. Artefact wallpapers (`wallpaper_liquid_{dark,light}.jpg`, `sky_{desk,thoughts,today}.png`), OFL fonts (`outfit`, `jakarta`, `fraunces`, `dm_serif`, `doto`, `bricolage`), OFL license texts (`assets/licences/OFL-*.txt`), and root `NOTICE`.
    3. `GalleryGlassStage` & `GlassSurface.kt` wired to live `GlassSettings`, `MotionSettings`, `AppFont`, `ProvideGlassHaptics`, `ProvideScreenInk`, `Aurora`, and `GlassOverlayLayer` (backward-compatible with all existing Gallery callers).
    4. `SettingsDialog.kt`: live **Liquid glass & motion** section (`Default`/`Frosted`/`Crystal`/`Lite`, `Calm`/`Normal`/`Bouncy`/`Jelly`, `Aurora`/`Liquid`, adaptive luminance, reduce transparency, haptics, system font toggle) + updated Runtime notices.
    5. `ToolsScreen.kt`: transparent Aurora backdrop, Candy stack accents, ClearType typography, `Feel` haptics.
    6. `ToolsTerminalScreen.kt`: transparent Aurora backdrop, `SelectionContainer`, one-tap **Copy output** / **Paste command** clipboard buttons, `typingLayer()` cursor isolation.
    7. Rust parity: `RustEngineBridge.kt` now also exposes `engineVersion()` and `parseToolCall()`; `GgufServerEngine.kt` delegates SSE parsing to `RustEngineBridge.parseSseLine`; `SandboxAgentEngine.kt` uses `RustEngineBridge.parseToolCall` with flat-schema fallback; added `engine/rustfmt.toml`, `engine/.gitignore`, and `engine/Cargo.lock`.

## Current Blocker / Next Steps
- Remote VM `git push origin v2-rust-glass` still returns HTTP `403` (`Permission to kernel-tester-x/gallery.git denied to kernel-tester-x`).
- Push the new local commit from an authorized session (or grant push/project access to the Antigravity GitHub App) to run `.github/workflows/v2-rust-glass.yml` and compile-verify the newly ported Artefact UI + Kotlin files on CI.
- Install the resulting `gallery-v2-rust-glass-debug-apk` on the Moto G45 5G and verify:
  - `rustEngine: LOADED (libgallery_engine.so v0.1.0)` in Terminal probe.
  - Copy/Paste output & command in Terminal, plus live Glass/Motion/Wallpaper/Font controls in Settings.
  - PRoot Ubuntu `hello.py` coding loop and fast chat remain green with no regression vs v1.
