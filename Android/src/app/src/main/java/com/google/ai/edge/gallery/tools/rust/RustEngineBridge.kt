package com.google.ai.edge.gallery.tools.rust

import android.util.Log
import com.google.ai.edge.gallery.tools.rust.engineVersion as nativeEngineVersion
import com.google.ai.edge.gallery.tools.rust.initLogging as nativeInitLogging
import com.google.ai.edge.gallery.tools.rust.isCodingTaskPrompt as nativeIsCodingTaskPrompt
import com.google.ai.edge.gallery.tools.rust.parseSseLine as nativeParseSseLine
import com.google.ai.edge.gallery.tools.rust.safeVisibleEnd as nativeSafeVisibleEnd
import com.google.ai.edge.gallery.tools.rust.validateWorkspacePath as nativeValidateWorkspacePath
import org.json.JSONObject

data class ParsedSseDelta(
  val done: Boolean,
  val content: String,
  val reasoning: String,
)

/**
 * Safe facade over the UniFFI-generated Rust library (`libgallery_engine.so`).
 *
 * Delegates hot-path SSE parsing, tag-safe stream slicing, prompt routing, and
 * workspace path checks to Rust when `libgallery_engine.so` is loaded, while
 * keeping pure-Kotlin fallbacks intact so non-arm64 devices or failed loads
 * never crash the app.
 */
object RustEngineBridge {
  private const val TAG = "RustEngineBridge"
  private const val USE_NATIVE_ENGINE = true

  private val VISIBLE_END_TAGS = arrayOf("<tool>", "<think>")

  private val CODING_KEYWORDS = arrayOf(
    "create ", "write file", "edit ", "modify ", "delete file", "list files",
    "read file", "run ", "execute ", "build ", "compile ", "fix ", "debug ",
    "refactor ", "install ", "terminal", "shell", "command",
    "python", "node ", "npm ", "php ", "gcc", "clang", "script",
    ".py", ".js", ".ts", ".rs", ".kt", ".java", ".c", ".cpp", ".php",
    ".sh", ".html", ".json", ".zip", "uploads/",
  )

  private val EMPTY_SSE_DELTA = ParsedSseDelta(done = false, content = "", reasoning = "")
  private val DONE_SSE_DELTA = ParsedSseDelta(done = true, content = "", reasoning = "")

  val isNativeLoaded: Boolean by lazy {
    if (!USE_NATIVE_ENGINE) return@lazy false
    try {
      System.loadLibrary("gallery_engine")
      nativeInitLogging()
      Log.i(TAG, "Native libgallery_engine.so loaded (v${nativeEngineVersion()})")
      true
    } catch (t: Throwable) {
      Log.w(TAG, "Native libgallery_engine.so unavailable, using Kotlin fallback", t)
      false
    }
  }

  fun isCodingTaskPrompt(prompt: String): Boolean {
    if (isNativeLoaded) {
      try {
        return nativeIsCodingTaskPrompt(prompt)
      } catch (t: LinkageError) {
        Log.w(TAG, "Native isCodingTaskPrompt failed, using Kotlin fallback", t)
      }
    }
    val lower = prompt.trim().lowercase()
    if (lower.length < 4) return false
    return CODING_KEYWORDS.any { lower.contains(it) }
  }

  /**
   * Returns a UTF-16 code-unit index safe for Kotlin `String.substring`,
   * stopping before `<tool>`, `<think>`, or any trailing partial prefix of either tag.
   */
  fun safeVisibleEnd(text: String): Int {
    if (isNativeLoaded) {
      try {
        return nativeSafeVisibleEnd(text).toInt().coerceIn(0, text.length)
      } catch (t: LinkageError) {
        Log.w(TAG, "Native safeVisibleEnd failed, using Kotlin fallback", t)
      }
    }
    var limit = text.length
    for (tag in VISIBLE_END_TAGS) {
      val idx = text.indexOf(tag)
      if (idx in 0 until limit) limit = idx
    }
    for (tag in VISIBLE_END_TAGS) {
      val maxK = minOf(tag.length - 1, limit)
      for (k in maxK downTo 1) {
        if (text.regionMatches(limit - k, tag, 0, k)) {
          limit -= k
          break
        }
      }
    }
    return limit
  }

  /**
   * Parses one OpenAI-compatible Server-Sent Events line from llama-server.
   */
  fun parseSseLine(rawLine: String): ParsedSseDelta {
    if (isNativeLoaded) {
      try {
        val native = nativeParseSseLine(rawLine)
        return when {
          native.done -> DONE_SSE_DELTA
          native.content.isEmpty() && native.reasoning.isEmpty() -> EMPTY_SSE_DELTA
          else -> ParsedSseDelta(done = false, content = native.content, reasoning = native.reasoning)
        }
      } catch (t: LinkageError) {
        Log.w(TAG, "Native parseSseLine failed, using Kotlin fallback", t)
      }
    }
    val trimmed = rawLine.trim()
    if (!trimmed.startsWith("data:")) return EMPTY_SSE_DELTA
    val data = trimmed.removePrefix("data:").trim()
    if (data == "[DONE]") return DONE_SSE_DELTA
    if (data.isEmpty()) return EMPTY_SSE_DELTA
    val obj = runCatching { JSONObject(data) }.getOrNull() ?: return EMPTY_SSE_DELTA
    val delta = obj.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("delta")
      ?: return EMPTY_SSE_DELTA
    val content = if (!delta.isNull("content")) delta.optString("content", "") else ""
    val reasoning = when {
      !delta.isNull("reasoning_content") -> delta.optString("reasoning_content", "")
      !delta.isNull("thinking") -> delta.optString("thinking", "")
      else -> ""
    }
    return if (content.isEmpty() && reasoning.isEmpty()) {
      EMPTY_SSE_DELTA
    } else {
      ParsedSseDelta(done = false, content = content, reasoning = reasoning)
    }
  }

  /**
   * Blocks directory traversal (`..`) and absolute paths outside [root].
   */
  fun validateWorkspacePath(root: String, relative: String): String {
    if (isNativeLoaded) {
      try {
        return nativeValidateWorkspacePath(root, relative)
      } catch (t: LinkageError) {
        Log.w(TAG, "Native validateWorkspacePath failed, using Kotlin fallback", t)
      } catch (e: Exception) {
        throw IllegalArgumentException(e.message ?: "Invalid workspace path", e)
      }
    }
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
