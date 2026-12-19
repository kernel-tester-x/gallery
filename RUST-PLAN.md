# Rust Evaluation Plan (`gallery-tools`)

No Rust toolchain is required yet because the hottest execution paths in this app are **already native C/C++**:

| Component | Current Implementation | Bottleneck? |
| --- | --- | --- |
| LiteRT-LM inference | Native C++ (`liblitertlm_jni.so`) | Already native |
| PRoot syscall tracer & loader | Native C / Assembly (`libproot.so`, `libprootloader.so`) | Already native |
| Process spawner & PTY bridge | Native C (`libpocketspawn.so`) | Already native |
| Shared memory (`android-shmem`) & `talloc` | Native C (`libandroid-shmem.so`, `libtalloc.so`) | Already native |
| Local GGUF inference (`llama-server`) | Native C++ (`ggml-org/llama.cpp`) | Already native |

## Where Rust Could Help Later (Phase 2+)
1. **Bundle decompression & SHA-256 verification** (`zstd` + `tar` extraction of Ubuntu/tool stacks): replacing JVM `commons-compress` streaming with a small Rust crate (`tar` + `zstd` + `sha2`) via UniFFI/JNI can reduce install memory spikes and speed up extraction.
2. **Sandbox tool-call parser & path guard** (`SandboxToolLayer.kt`): strict canonical path validation and streaming JSON tool-call extraction for local models.
3. **CI trade-off:** Adding `cargo-ndk` to GitHub Actions increases free-plan build minutes, so only introduce Rust after profiling confirms a measurable win on device.