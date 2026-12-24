package com.google.ai.edge.gallery.tools.rust

import android.util.Log

/**
 * Safe facade over the UniFFI-generated Rust library (`libgallery_engine.so`).
 *
 * `USE_NATIVE_ENGINE` is enabled on `v2-rust-glass` now that CI packages
 * `lib/arm64-v8a/libgallery_engine.so` (16 KB aligned) and generates the UniFFI
 * Kotlin bindings. Pure-Kotlin fallbacks remain intact so non-arm64 devices or
 * failed loads never crash the app.
 */
object RustEngineBridge {
  private const val TAG = "RustEngineBridge"
  private const val USE_NATIVE_ENGINE = true

  val isNativeLoaded: Boolean by lazy {
    if (!USE_NATIVE_ENGINE) return@lazy false
    try {
      System.loadLibrary("gallery_engine")
      Log.i(TAG, "Native libgallery_engine.so loaded")
      true
    } catch (t: Throwable) {
      Log.w(TAG, "Native libgallery_engine.so unavailable, using Kotlin fallback", t)
      false
    }
  }

  fun isCodingTaskPrompt(prompt: String): Boolean {
    val lower = prompt.trim().lowercase()
    if (lower.isEmpty() || lower.length < 4) return false
    val keywords = listOf(
      "create ", "write ", "edit ", "run ", "execute ", "build ", "compile ",
      "fix ", "debug ", "refactor ", "install ", "script", "file ", "code ",
      ".py", ".js", ".ts", ".rs", ".kt", ".java", ".cpp", ".php", ".sh",
      "terminal", "shell", "command", "uploads/",
    )
    return keywords.any { lower.contains(it) }
  }

  fun safeVisibleEnd(text: String): Int {
    val markers = listOf("<tool>", "<think>", "<tool", "<think")
    var limit = text.length
    for (marker in markers) {
      val idx = text.indexOf(marker)
      if (idx in 0 until limit) limit = idx
    }
    return limit
  }

  /**
   * Blocks directory traversal (`..`) and absolute paths outside [root].
   */
  fun validateWorkspacePath(root: String, relative: String): String {
    val trimmed = relative.trim()
    require(!trimmed.startsWith("/")) { "Absolute paths are not allowed" }
    val parts = trimmed.split('/').filter { it.isNotEmpty() && it != "." }
    require(parts.none { it == ".." }) { "Path escapes workspace root" }
    return buildString {
      append(root.trimEnd('/'))
      for (p in parts) {
        append('/')
        append(p)
      }
    }
  }
}
