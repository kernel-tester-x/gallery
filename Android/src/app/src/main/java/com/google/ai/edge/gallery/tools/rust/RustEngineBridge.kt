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
      "create ", "write file", "edit ", "modify ", "delete file", "list files",
      "read file", "run ", "execute ", "terminal", "shell", "command",
      "python", "node ", "npm ", "php ", "gcc", "clang", "script",
      ".py", ".js", ".ts", ".rs", ".kt", ".java", ".c", ".cpp", ".php",
      ".html", ".json", ".zip", "uploads/",
    )
    return keywords.any { lower.contains(it) }
  }

  /**
   * Returns a UTF-16 code-unit index safe for Kotlin `String.substring`,
   * stopping before `<tool>`, `<think>`, or any partial prefix of `<tool>`.
   */
  fun safeVisibleEnd(text: String): Int {
    val markers = listOf("<tool>", "<think>")
    var limit = text.length
    for (marker in markers) {
      val idx = text.indexOf(marker)
      if (idx in 0 until limit) limit = idx
    }
    val toolTag = "<tool>"
    for (k in minOf(toolTag.length - 1, text.length) downTo 1) {
      if (text.endsWith(toolTag.substring(0, k))) {
        val candidate = text.length - k
        if (candidate < limit) limit = candidate
        break
      }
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
