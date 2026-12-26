package com.google.ai.edge.gallery.tools.rust

import android.util.Log
import com.google.ai.edge.gallery.tools.rust.engineVersion as nativeEngineVersion
import com.google.ai.edge.gallery.tools.rust.initLogging as nativeInitLogging
import com.google.ai.edge.gallery.tools.rust.isCodingTaskPrompt as nativeIsCodingTaskPrompt
import com.google.ai.edge.gallery.tools.rust.parseSseLine as nativeParseSseLine
import com.google.ai.edge.gallery.tools.rust.parseToolCall as nativeParseToolCall
import com.google.ai.edge.gallery.tools.rust.safeVisibleEnd as nativeSafeVisibleEnd
import com.google.ai.edge.gallery.tools.rust.validateWorkspacePath as nativeValidateWorkspacePath
import org.json.JSONObject

data class ParsedSseDelta(
  val done: Boolean,
  val content: String,
  val reasoning: String,
)

data class ParsedToolCall(
  val name: String,
  val argsJson: String,
)

/**
 * Safe facade over the UniFFI-generated Rust library (`libgallery_engine.so`).
 *
 * Delegates hot-path SSE parsing, `<tool>` JSON parsing, tag-boundary scanning,
 * prompt routing, and workspace path validation to Rust when `libgallery_engine.so`
 * is loaded, while retaining pure-Kotlin fallbacks so non-arm64 devices or failed
 * loads never crash the app.
 */
object RustEngineBridge {
  private const val TAG = "RustEngineBridge"
  private const val USE_NATIVE_ENGINE = true

  private val EMPTY_DELTA = ParsedSseDelta(done = false, content = "", reasoning = "")
  private val DONE_DELTA = ParsedSseDelta(done = true, content = "", reasoning = "")

  private val HIDDEN_TAGS = arrayOf("<tool>", "<think>")

  private val CODING_KEYWORDS = arrayOf(
    "create ", "write file", "edit ", "modify ", "delete file", "list files",
    "read file", "run ", "execute ", "terminal", "shell", "command",
    "python", "node ", "npm ", "php ", "gcc", "clang", "script",
    ".py", ".js", ".ts", ".rs", ".kt", ".java", ".c", ".cpp", ".php",
    ".html", ".json", ".zip", ".sh", "uploads/",
  )

  val isNativeLoaded: Boolean by lazy {
    if (!USE_NATIVE_ENGINE) return@lazy false
    try {
      System.loadLibrary("gallery_engine")
      nativeInitLogging()
      Log.i(TAG, "Native libgallery_engine.so v${nativeEngineVersion()} loaded")
      true
    } catch (t: Throwable) {
      Log.w(TAG, "Native libgallery_engine.so unavailable, using Kotlin fallback", t)
      false
    }
  }

  fun engineVersion(): String {
    if (isNativeLoaded) {
      try {
        return nativeEngineVersion()
      } catch (t: Throwable) {
        Log.w(TAG, "Native engineVersion failed, falling back", t)
      }
    }
    return "kotlin-fallback"
  }

  fun parseSseLine(rawLine: String): ParsedSseDelta {
    if (isNativeLoaded) {
      try {
        val d = nativeParseSseLine(rawLine)
        return when {
          d.done -> DONE_DELTA
          d.content.isEmpty() && d.reasoning.isEmpty() -> EMPTY_DELTA
          else -> ParsedSseDelta(done = false, content = d.content, reasoning = d.reasoning)
        }
      } catch (t: Throwable) {
        Log.w(TAG, "Native parseSseLine failed, falling back to Kotlin", t)
      }
    }
    return parseSseLineFallback(rawLine)
  }

  fun parseToolCall(text: String): ParsedToolCall? {
    if (isNativeLoaded) {
      try {
        val tc = nativeParseToolCall(text) ?: return null
        return ParsedToolCall(name = tc.name, argsJson = tc.argsJson)
      } catch (t: Throwable) {
        Log.w(TAG, "Native parseToolCall failed, falling back to Kotlin", t)
      }
    }
    return parseToolCallFallback(text)
  }

  fun isCodingTaskPrompt(prompt: String): Boolean {
    if (isNativeLoaded) {
      try {
        return nativeIsCodingTaskPrompt(prompt)
      } catch (t: Throwable) {
        Log.w(TAG, "Native isCodingTaskPrompt failed, falling back to Kotlin", t)
      }
    }
    val trimmed = prompt.trim()
    if (trimmed.length < 4) return false
    val lower = trimmed.lowercase()
    return CODING_KEYWORDS.any { lower.contains(it) }
  }

  /**
   * Returns a UTF-16 code-unit index safe for Kotlin `String.substring`,
   * stopping before `<tool>`, `<think>`, or any trailing partial prefix of those tags.
   */
  fun safeVisibleEnd(text: String): Int {
    if (isNativeLoaded) {
      try {
        return nativeSafeVisibleEnd(text).toInt().coerceIn(0, text.length)
      } catch (t: Throwable) {
        Log.w(TAG, "Native safeVisibleEnd failed, falling back to Kotlin", t)
      }
    }
    var limit = text.length
    for (tag in HIDDEN_TAGS) {
      val idx = text.indexOf(tag)
      if (idx in 0 until limit) limit = idx
    }
    for (tag in HIDDEN_TAGS) {
      val maxK = minOf(tag.length - 1, limit)
      for (k in maxK downTo 1) {
        if (text.regionMatches(limit - k, tag, 0, k)) {
          val candidate = limit - k
          if (candidate < limit) limit = candidate
          break
        }
      }
    }
    return limit
  }

  /**
   * Blocks directory traversal (`..`) and absolute paths outside [root].
   */
  fun validateWorkspacePath(root: String, relative: String): String {
    if (isNativeLoaded) {
      try {
        return nativeValidateWorkspacePath(root, relative)
      } catch (e: LinkageError) {
        Log.w(TAG, "Native validateWorkspacePath linkage error, falling back to Kotlin", e)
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

  private fun parseSseLineFallback(rawLine: String): ParsedSseDelta {
    val trimmed = rawLine.trim()
    if (!trimmed.startsWith("data:")) return EMPTY_DELTA
    val payload = trimmed.removePrefix("data:").trim()
    if (payload.isEmpty()) return EMPTY_DELTA
    if (payload == "[DONE]") return DONE_DELTA
    val obj = runCatching { JSONObject(payload) }.getOrNull() ?: return EMPTY_DELTA
    val delta = obj.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("delta") ?: return EMPTY_DELTA
    val content = if (!delta.isNull("content")) delta.optString("content", "") else ""
    val reasoning = when {
      !delta.isNull("reasoning_content") -> delta.optString("reasoning_content", "")
      !delta.isNull("thinking") -> delta.optString("thinking", "")
      else -> ""
    }
    return if (content.isEmpty() && reasoning.isEmpty()) {
      EMPTY_DELTA
    } else {
      ParsedSseDelta(done = false, content = content, reasoning = reasoning)
    }
  }

  private fun parseToolCallFallback(text: String): ParsedToolCall? {
    val startTag = "<tool>"
    val endTag = "</tool>"
    val startIdx = text.indexOf(startTag)
    if (startIdx < 0) return null
    val contentStart = startIdx + startTag.length
    val endIdx = text.indexOf(endTag, startIndex = contentStart)
    if (endIdx < 0) return null
    val raw = text.substring(contentStart, endIdx).trim()
    val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return null
    val name = obj.optString("name", "").trim()
    if (name.isEmpty()) return null
    val args = when {
      obj.has("arguments") && !obj.isNull("arguments") -> obj.get("arguments").toString()
      obj.has("args") && !obj.isNull("args") -> obj.get("args").toString()
      else -> obj.toString()
    }
    return ParsedToolCall(name = name, argsJson = args)
  }
}
