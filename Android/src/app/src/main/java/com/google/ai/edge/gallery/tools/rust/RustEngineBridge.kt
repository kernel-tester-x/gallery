package com.google.ai.edge.gallery.tools.rust

import android.util.Log

/**
 * Safe facade over the UniFFI-generated Rust library (`libgallery_engine.so`).
 *
 * When `libgallery_engine.so` is compiled and packaged via CargoNdkBuild + UniffiBindgen
 * (see `docs/gradle_patch_instructions.md`), set [USE_NATIVE_ENGINE] = true to delegate parsing,
 * routing, and workspace path checks directly to Rust. Until then, the pure-Kotlin fallback
 * keeps `gallery-tools` CI green with zero breakage.
 */
object RustEngineBridge {
  private const val TAG = "RustEngineBridge"
  private const val USE_NATIVE_ENGINE = false

  val isNativeLoaded: Boolean by lazy {
    if (!USE_NATIVE_ENGINE) return@lazy false
    try {
      System.loadLibrary("gallery_engine")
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
      "fix ", "debug ", "refactor ", "install ", "script", "file ",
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
