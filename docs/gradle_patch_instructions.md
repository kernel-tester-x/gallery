# Wiring Rust (UniFFI 0.32.2 + JNA 5.19.1) into `kernel-tester-x/gallery`

These exact steps mirror `ArtefactApp/Artefact` and match your existing `gallery-tools` `Android/src/app/build.gradle.kts` (`minSdk = 31`, `abiFilters += "arm64-v8a"`).

## 1. Add JNA dependency in `Android/src/app/build.gradle.kts`
```kotlin
dependencies {
  // UniFFI Kotlin bindings call libgallery_engine.so through JNA (Apache-2.0)
  implementation("net.java.dev.jna:jna:5.19.1@aar")
}
```

## 2. Optional: Add `cargo-ndk` + `uniffi-bindgen` CI step in GitHub Actions
Run inside `.github/workflows/*.yml` before `./gradlew assembleDebug`:
```yaml
- name: Install Rust Android target + cargo-ndk
  run: |
    rustup target add aarch64-linux-android
    cargo install cargo-ndk --locked

- name: Build libgallery_engine.so and generate Kotlin bindings
  working-directory: engine
  run: |
    cargo test --lib
    cargo ndk -t arm64-v8a -o ../Android/src/app/src/main/jniLibs build --release -p gallery-engine
    cargo run --locked -p gallery-engine-bindgen -- generate \
      --library ../Android/src/app/src/main/jniLibs/arm64-v8a/libgallery_engine.so \
      --language kotlin \
      --out-dir ../Android/src/app/src/main/java
```

## 3. Flip the switch in `RustEngineBridge.kt`
Once the `.so` and generated `uniffi/` Kotlin file are built in CI, set:
```kotlin
private const val USE_NATIVE_ENGINE = true
```
and delegate `isCodingTaskPrompt`, `safeVisibleEnd`, `parseSseLine`, `parseToolCall`, and `validateWorkspacePath` to the generated UniFFI functions.
