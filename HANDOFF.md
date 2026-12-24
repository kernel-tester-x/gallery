# Gallery v2 (`v2-rust-glass`) Handoff

- Repo: `kernel-tester-x/gallery`
- Verified v1 branch (DO NOT TOUCH): `gallery-tools` (`96149b09`, Run #48 green, tested on Moto G45 5G)
- Active v2 branch: `v2-rust-glass` (started at `ee153d9d`, JNA `5.19.1@aar` at `eac7cd74`)
- Next steps:
  1. Add `.github/workflows/v2-rust-glass.yml` (requires `workflow` scope / Workflows: write).
  2. Push Antigravity local commits `b8abb69f` and `c63d6e49`.
  3. Watch CI build `libgallery_engine.so` (16 KB aligned `arm64-v8a`), generate UniFFI Kotlin bindings, reuse cached `libllama_server.so`, and build debug APK.
  4. Test `gallery-v2-rust-glass-debug-apk` on Moto G45 5G.
