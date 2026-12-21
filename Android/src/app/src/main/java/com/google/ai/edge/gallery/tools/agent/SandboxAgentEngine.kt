package com.google.ai.edge.gallery.tools.agent

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/**
 * Multi-step local coding agent loop talking to the loopback llama-server API.
 * Runs tools inside filesDir/sandbox_workspace with safe streaming and retry nudges.
 */
object SandboxAgentEngine {
  private const val SERVER_CHAT_URL = "http://127.0.0.1:8080/v1/chat/completions"
  private const val SERVER_HEALTH_URL = "http://127.0.0.1:8080/health"
  private const val MAX_STEPS = 12
  private const val MAX_TOOL_RESULT_CHARS = 4000
  private const val MAX_OUTPUT_TOKENS = 2048
  private const val COMMAND_TIMEOUT_SECONDS = 30L
  private val TOOL_TAG_REGEX = Regex("<tool>([\\s\\S]*?)</tool>")

  private const val SYSTEM_PROMPT = """You are a local coding assistant running inside the user's sandbox workspace on Android.
For normal conversation, reply clearly and concisely without tool tags.
For tasks involving files, editing code, searching a project, or running shell commands, use ONE <tool>{...}</tool> JSON block per step until complete.

Available tools:
1. <tool>{"name":"list_files","path":"."}</tool>
2. <tool>{"name":"read_file","path":"file.txt"}</tool>
3. <tool>{"name":"write_file","path":"path/to/file","content":"full file text"}</tool>
4. <tool>{"name":"edit_file","path":"path/to/file","old_text":"exact text","new_text":"replacement text"}</tool>
5. <tool>{"name":"grep_search","pattern":"searchText","path":"."}</tool>
6. <tool>{"name":"run_command","cmd":"shell command"}</tool>

Rules:
- Workspace root is `.` (attached files live in `uploads/`).
- Never invent file contents or command output — verify with tools before concluding."""

  fun workspaceDir(context: Context): File =
    File(context.filesDir, "sandbox_workspace").apply { mkdirs() }

  suspend fun runSession(
    context: Context,
    prompt: String,
    history: List<Pair<String, String>> = emptyList(),
    enableThinking: Boolean = false,
    maxTokens: Int = MAX_OUTPUT_TOKENS,
    temperature: Double = 0.7,
    topK: Int = 40,
    topP: Double = 0.95,
    onDelta: (String) -> Unit,
    onStatus: (String) -> Unit = {},
    isStopped: () -> Boolean = { false },
  ): Result<String> = withContext(Dispatchers.IO) {
    val workspace = workspaceDir(context)
    if (!isServerHealthy()) {
      return@withContext Result.failure(
        IllegalStateException("Local model server is not running on 127.0.0.1:8080")
      )
    }

    val raw = mutableListOf<Pair<String, String>>()
    history.takeLast(6).forEach { (role, text) ->
      if (text.isNotBlank()) {
        val normRole = if (role == "assistant" || role == "model") "assistant" else "user"
        raw += normRole to text.take(1500)
      }
    }
    raw += "user" to prompt

    val messages = buildAlternatingMessages(raw)
    var nudgeCount = 0
    val finalReply = StringBuilder()

    for (step in 0 until MAX_STEPS) {
      if (isStopped()) break
      var sentLen = 0
      val reply = runCatching {
        streamCompletion(
          messages = messages,
          enableThinking = enableThinking,
          maxTokens = maxTokens.coerceIn(64, MAX_OUTPUT_TOKENS),
          temperature = temperature,
          topK = topK,
          topP = topP,
          isStopped = isStopped,
          onThinkingStatus = { onStatus("Thinking...") },
        ) { soFar ->
          val safeEnd = safeVisibleEnd(soFar)
          if (safeEnd > sentLen) {
            val chunk = soFar.substring(sentLen, safeEnd)
            sentLen = safeEnd
            finalReply.append(chunk)
            onDelta(chunk)
          }
        }
      }.getOrElse { err ->
        return@withContext Result.failure(err)
      }

      val toolMatch = TOOL_TAG_REGEX.find(reply)
      val tailVisible = reply.substring(minOf(sentLen, reply.length))
        .replace(TOOL_TAG_REGEX, "")
        .trim()
      if (tailVisible.isNotEmpty()) {
        val piece = if (toolMatch != null) "$tailVisible\n" else tailVisible
        finalReply.append(piece)
        onDelta(piece)
      }

      if (toolMatch == null) {
        if (reply.contains("<tool>") && nudgeCount < 2) {
          nudgeCount++
          messages.put(JSONObject().put("role", "assistant").put("content", reply))
          messages.put(
            JSONObject()
              .put("role", "user")
              .put(
                "content",
                "Your <tool> block was unclosed or malformed. Output ONE valid single-line JSON object inside <tool>{...}</tool>, or reply without <tool> tags.",
              ),
          )
          continue
        }
        break
      }

      val rawJson = toolMatch.groupValues[1].trim()
      val json = runCatching { JSONObject(rawJson) }.getOrNull()
      if (json == null) {
        if (nudgeCount < 2) {
          nudgeCount++
          messages.put(JSONObject().put("role", "assistant").put("content", reply))
          messages.put(
            JSONObject()
              .put("role", "user")
              .put(
                "content",
                "Invalid JSON inside <tool>. Escape newlines as \\n and quotes as \\\", then retry ONE valid <tool>{...}</tool> call.",
              ),
          )
          continue
        }
        break
      }

      val toolName = json.optString("name", "").trim()
      val detail = json.optString("path", "")
        .ifBlank { json.optString("cmd", "") }
        .ifBlank { json.optString("pattern", "") }
      onStatus(if (detail.isNotBlank()) "Working: $toolName ($detail)" else "Working: $toolName")

      val result = executeTool(toolName, json, workspace)
      messages.put(JSONObject().put("role", "assistant").put("content", reply))
      messages.put(
        JSONObject()
          .put("role", "user")
          .put("content", "Tool result ($toolName):\n${result.take(MAX_TOOL_RESULT_CHARS)}"),
      )
    }

    onStatus("")
    Result.success(finalReply.toString())
  }

  /** Stop streaming before `<tool>` or a partial prefix of `<tool>`. */
  internal fun safeVisibleEnd(text: String): Int {
    val tag = "<tool>"
    val cut = text.indexOf(tag)
    if (cut >= 0) return cut
    for (k in minOf(tag.length - 1, text.length) downTo 1) {
      if (text.endsWith(tag.substring(0, k))) return text.length - k
    }
    return text.length
  }

  /** Merge consecutive same-role messages so strict chat templates never reject payloads. */
  internal fun buildAlternatingMessages(raw: List<Pair<String, String>>): JSONArray {
    val merged = mutableListOf<Pair<String, String>>()
    for ((role, text) in raw) {
      if (merged.isEmpty() && role == "assistant") continue
      if (merged.isNotEmpty() && merged.last().first == role) {
        val prev = merged.removeAt(merged.lastIndex)
        merged += role to "${prev.second}\n\n$text"
      } else {
        merged += role to text
      }
    }
    if (merged.isEmpty()) merged += "user" to "hi"
    val first = merged[0]
    merged[0] = "user" to "$SYSTEM_PROMPT\n\n${first.second}"
    return JSONArray().apply {
      merged.forEach { (role, content) ->
        put(JSONObject().put("role", role).put("content", content))
      }
    }
  }

  internal fun resolvePath(workspace: File, rawPath: String): File {
    val root = workspace.canonicalFile
    val cleaned = rawPath.trim().removePrefix("./").removePrefix("/").ifBlank { "." }
    val target = File(root, cleaned).canonicalFile
    if (target.path != root.path && !target.path.startsWith(root.path + File.separator)) {
      error("Access denied outside sandbox workspace: $rawPath")
    }
    return target
  }

  private fun executeTool(name: String, json: JSONObject, workspace: File): String = runCatching {
    when (name) {
      "list_files" -> {
        val dir = resolvePath(workspace, json.optString("path", "."))
        if (!dir.exists()) return@runCatching "Directory not found: ${dir.name}"
        if (dir.isFile) return@runCatching "${dir.name} (${dir.length()} bytes)"
        val entries = dir.listFiles()?.sortedBy { it.name }.orEmpty()
        if (entries.isEmpty()) "(empty)"
        else entries.joinToString("\n") { if (it.isDirectory) "${it.name}/" else "${it.name} (${it.length()} bytes)" }
      }
      "read_file" -> {
        val f = resolvePath(workspace, json.optString("path", ""))
        if (!f.isFile) "File not found: ${f.name}"
        else f.readText().take(MAX_TOOL_RESULT_CHARS)
      }
      "write_file" -> {
        val f = resolvePath(workspace, json.optString("path", ""))
        val content = if (json.isNull("content")) "" else json.optString("content", "")
        f.parentFile?.mkdirs()
        f.writeText(content)
        "Wrote ${content.length} chars to ${f.relativeTo(workspace.canonicalFile).path}"
      }
      "edit_file" -> {
        val f = resolvePath(workspace, json.optString("path", ""))
        if (!f.isFile) return@runCatching "File not found: ${f.name}"
        val oldText = if (json.isNull("old_text")) "" else json.optString("old_text", "")
        val newText = if (json.isNull("new_text")) "" else json.optString("new_text", "")
        if (oldText.isEmpty()) return@runCatching "old_text must not be empty"
        val current = f.readText()
        if (!current.contains(oldText)) return@runCatching "old_text not found in ${f.name}"
        f.writeText(current.replaceFirst(oldText, newText))
        "Edited ${f.relativeTo(workspace.canonicalFile).path}"
      }
      "grep_search" -> {
        val pattern = json.optString("pattern", "")
        if (pattern.isEmpty()) return@runCatching "pattern must not be empty"
        val root = resolvePath(workspace, json.optString("path", "."))
        val hits = mutableListOf<String>()
        root.walkTopDown().filter { it.isFile && it.length() < 512 * 1024 }.forEach { f ->
          if (hits.size >= 40) return@forEach
          runCatching {
            f.useLines { seq ->
              seq.forEachIndexed { idx, line ->
                if (hits.size < 40 && line.contains(pattern, ignoreCase = true)) {
                  hits += "${f.relativeTo(workspace.canonicalFile).path}:${idx + 1}: ${line.take(160)}"
                }
              }
            }
          }
        }
        if (hits.isEmpty()) "No matches for '$pattern'" else hits.joinToString("\n")
      }
      "run_command" -> {
        val cmd = json.optString("cmd", "")
        if (cmd.isBlank()) return@runCatching "cmd must not be empty"
        runShellCommand(workspace, cmd)
      }
      else -> "Unknown tool: $name"
    }
  }.getOrElse { err ->
    "Tool error ($name): ${err.message ?: err.javaClass.simpleName}"
  }

  private fun runShellCommand(workspace: File, cmd: String): String {
    val process = ProcessBuilder("/system/bin/sh", "-c", cmd)
      .directory(workspace)
      .redirectErrorStream(true)
      .start()
    val out = StringBuilder()
    val readerThread = Thread {
      BufferedReader(InputStreamReader(process.inputStream)).use { br ->
        val buf = CharArray(1024)
        while (true) {
          val n = br.read(buf)
          if (n <= 0) break
          if (out.length < MAX_TOOL_RESULT_CHARS) {
            out.append(buf, 0, minOf(n, MAX_TOOL_RESULT_CHARS - out.length))
          }
        }
      }
    }
    readerThread.start()
    val finished = process.waitFor(COMMAND_TIMEOUT_SECONDS, TimeUnit.SECONDS)
    if (!finished) {
      process.destroyForcibly()
      readerThread.join(1000)
      return "Command timed out after ${COMMAND_TIMEOUT_SECONDS}s\n$out"
    }
    readerThread.join(1000)
    return "[exit=${process.exitValue()}]\n$out"
  }

  private fun isServerHealthy(): Boolean = runCatching {
    val conn = (URL(SERVER_HEALTH_URL).openConnection() as HttpURLConnection).apply {
      connectTimeout = 1200
      readTimeout = 1200
    }
    try {
      conn.responseCode in 200..299
    } finally {
      conn.disconnect()
    }
  }.getOrDefault(false)

  private fun streamCompletion(
    messages: JSONArray,
    enableThinking: Boolean,
    maxTokens: Int,
    temperature: Double,
    topK: Int,
    topP: Double,
    isStopped: () -> Boolean,
    onThinkingStatus: () -> Unit,
    onSoFar: (String) -> Unit,
  ): String {
    val payload = JSONObject()
      .put("model", "local")
      .put("messages", messages)
      .put("stream", true)
      .put("cache_prompt", true)
      .put("max_tokens", maxTokens)
      .put("temperature", temperature)
      .put("top_k", topK)
      .put("top_p", topP)
      .put("chat_template_kwargs", JSONObject().put("enable_thinking", enableThinking))

    val conn = (URL(SERVER_CHAT_URL).openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      doOutput = true
      connectTimeout = 10000
      readTimeout = 120000
      setRequestProperty("Content-Type", "application/json")
      setRequestProperty("Accept", "text/event-stream")
    }
    try {
      conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
      val code = conn.responseCode
      if (code !in 200..299) {
        val errBody = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
        error("HTTP $code: ${errBody.take(300)}")
      }
      val full = StringBuilder()
      var announcedThinking = false
      conn.inputStream.bufferedReader().useLines { lines ->
        for (line in lines) {
          if (isStopped()) break
          if (!line.startsWith("data:")) continue
          val data = line.removePrefix("data:").trim()
          if (data == "[DONE]") break
          if (data.isEmpty()) continue
          val obj = runCatching { JSONObject(data) }.getOrNull() ?: continue
          val delta = obj.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("delta") ?: continue
          if (!delta.isNull("reasoning_content") && full.isEmpty()) {
            val rPiece = delta.optString("reasoning_content", "")
            if (rPiece.isNotEmpty() && !announcedThinking) {
              announcedThinking = true
              onThinkingStatus()
            }
          }
          if (!delta.isNull("content")) {
            val piece = delta.optString("content", "")
            if (piece.isNotEmpty()) {
              full.append(piece)
              onSoFar(full.toString())
            }
          }
        }
      }
      return full.toString()
    } finally {
      conn.disconnect()
    }
  }
}