package com.google.ai.edge.gallery.tools.runtime

import android.content.Context
import android.os.ParcelFileDescriptor
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

data class GgufGenerationConfig(
  val maxTokens: Int = 768,
  val topK: Int = 40,
  val topP: Double = 0.95,
  val temperature: Double = 0.7,
  val systemPrompt: String = "",
  val enableThinking: Boolean = false,
)

object GgufServerEngine {
  private const val HOST = "127.0.0.1"
  private const val PORT = 8080
  private const val BASE_URL = "http://$HOST:$PORT"

  @Volatile private var activePid: Int = -1
  @Volatile private var activeModelPath: String? = null
  @Volatile var activeSupportsThinking: Boolean = false
    private set

  fun recommendedThreads(): Int {
    val cores = Runtime.getRuntime().availableProcessors()
    return if (cores >= 8) 4 else (cores - 2).coerceIn(2, 4)
  }

  fun isServerBinaryPresent(context: Context): Boolean {
    val file = File(context.applicationInfo.nativeLibraryDir, "libllama_server.so")
    return file.exists() && file.canExecute()
  }

  fun isRunning(): Boolean = activePid > 0 && checkHealth()

  fun checkHealth(): Boolean {
    return try {
      val conn = (URL("$BASE_URL/health").openConnection() as HttpURLConnection).apply {
        connectTimeout = 750
        readTimeout = 750
        requestMethod = "GET"
      }
      val code = conn.responseCode
      runCatching { (if (code in 200..299) conn.inputStream else conn.errorStream)?.close() }
      conn.disconnect()
      code in 200..299
    } catch (_: Throwable) {
      false
    }
  }

  private fun detectThinkingSupport(modelFileName: String): Boolean {
    val lower = modelFileName.lowercase()
    val nameHit = listOf("qwen3", "qwen-3", "deepseek-r1", "-r1", "qwq", "think", "reason").any { lower.contains(it) }
    val propsText = runCatching {
      val c = (URL("$BASE_URL/props").openConnection() as HttpURLConnection).apply {
        connectTimeout = 1000
        readTimeout = 1500
      }
      if (c.responseCode in 200..299) {
        c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }.also { c.disconnect() }
      } else {
        c.disconnect()
        ""
      }
    }.getOrDefault("").lowercase()
    val propsHit = propsText.contains("enable_thinking") || propsText.contains("<think>") || propsText.contains("reasoning")
    val modelsText = runCatching {
      val c = (URL("$BASE_URL/v1/models").openConnection() as HttpURLConnection).apply {
        connectTimeout = 1000
        readTimeout = 1500
      }
      if (c.responseCode in 200..299) {
        c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }.also { c.disconnect() }
      } else {
        c.disconnect()
        ""
      }
    }.getOrDefault("").lowercase()
    val modelsHit = listOf("qwen3", "deepseek-r1", "qwq", "think", "reason").any { modelsText.contains(it) }
    return nameHit || propsHit || modelsHit
  }

  suspend fun startModel(
    context: Context,
    modelFile: File,
    contextSize: Int = 2048,
    threads: Int = recommendedThreads(),
  ): Result<Unit> {
    if (activeModelPath == modelFile.absolutePath && isRunning()) {
      activeSupportsThinking = detectThinkingSupport(modelFile.name)
      return Result.success(Unit)
    }
    stop()
    val bin = File(context.applicationInfo.nativeLibraryDir, "libllama_server.so")
    if (!bin.exists()) {
      return Result.failure(IllegalStateException("libllama_server.so is not bundled yet"))
    }
    if (!modelFile.exists()) {
      return Result.failure(IllegalArgumentException("Model file not found: ${modelFile.name}"))
    }
    val logFile = File(context.cacheDir, "llama_server.log")
    runCatching { logFile.writeText("") }
    val spawned = NativeSpawn.spawn(
      argv = arrayOf(
        bin.absolutePath,
        "-m", modelFile.absolutePath,
        "--jinja",
        "--flash-attn", "on",
        "--ctx-size", contextSize.toString(),
        "--parallel", "1",
        "--cache-type-k", "q8_0",
        "--cache-type-v", "q8_0",
        "--batch-size", "256",
        "--ubatch-size", "256",
        "--threads", threads.toString(),
        "--threads-batch", threads.toString(),
        "--host", HOST,
        "--port", PORT.toString(),
      ),
      env = arrayOf(
        "LD_LIBRARY_PATH=${context.applicationInfo.nativeLibraryDir}",
        "TMPDIR=${context.cacheDir.absolutePath}",
      ),
      cwd = context.filesDir.absolutePath,
      outputPath = logFile.absolutePath,
      usePty = false,
      ptyRows = 24,
      ptyColumns = 80,
    )
    if (spawned.size < 3 || spawned[0] <= 0) {
      return Result.failure(IllegalStateException("Failed to launch llama-server"))
    }
    activePid = spawned[0]
    activeModelPath = modelFile.absolutePath
    runCatching { ParcelFileDescriptor.adoptFd(spawned[1]).close() }
    if (spawned[2] >= 0) runCatching { ParcelFileDescriptor.adoptFd(spawned[2]).close() }

    repeat(120) {
      if (checkHealth()) {
        activeSupportsThinking = detectThinkingSupport(modelFile.name)
        return Result.success(Unit)
      }
      delay(450)
    }
    stop()
    return Result.failure(IllegalStateException("llama-server did not become healthy on $BASE_URL"))
  }

  fun chatStream(
    messages: JSONArray,
    config: GgufGenerationConfig,
    isCancelled: () -> Boolean,
    onDelta: (String) -> Unit,
  ): Result<String> {
    var conn: HttpURLConnection? = null
    return try {
      val payload = JSONObject()
        .put("model", "local")
        .put("stream", true)
        .put("max_tokens", config.maxTokens)
        .put("top_k", config.topK)
        .put("top_p", config.topP)
        .put("temperature", config.temperature)
        .put("cache_prompt", true)
        .put("chat_template_kwargs", JSONObject().put("enable_thinking", config.enableThinking))
        .put("messages", messages)

      conn = (URL("$BASE_URL/v1/chat/completions").openConnection() as HttpURLConnection).apply {
        connectTimeout = 5_000
        readTimeout = 10 * 60 * 1000
        requestMethod = "POST"
        doOutput = true
        setRequestProperty("Content-Type", "application/json")
        setRequestProperty("Accept", "text/event-stream")
      }
      conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
      val code = conn.responseCode
      if (code !in 200..299) {
        val err = conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty().take(300)
        return Result.failure(IllegalStateException("Engine returned HTTP $code: $err"))
      }
      val full = StringBuilder()
      conn.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
        while (true) {
          if (isCancelled()) break
          val line = reader.readLine() ?: break
          if (!line.startsWith("data:")) continue
          val data = line.removePrefix("data:").trim()
          if (data.isEmpty()) continue
          if (data == "[DONE]") break
          val delta = runCatching {
            JSONObject(data).optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("delta")
          }.getOrNull() ?: continue
          val piece = if (delta.isNull("content")) "" else delta.optString("content", "")
          if (piece.isNotEmpty()) {
            full.append(piece)
            onDelta(piece)
          }
        }
      }
      Result.success(full.toString())
    } catch (t: Throwable) {
      Result.failure(t)
    } finally {
      conn?.disconnect()
    }
  }

  fun chatComplete(userPrompt: String, config: GgufGenerationConfig): Result<String> {
    val messages = JSONArray()
    if (config.systemPrompt.isNotBlank()) {
      messages.put(JSONObject().put("role", "system").put("content", config.systemPrompt))
    }
    messages.put(JSONObject().put("role", "user").put("content", userPrompt))
    return chatStream(messages, config, isCancelled = { false }, onDelta = {})
  }

  fun stop() {
    val pid = activePid
    if (pid > 0) {
      runCatching { NativeSpawn.kill(pid, 15) }
      runCatching { NativeSpawn.waitFor(pid, true) }
    }
    activePid = -1
    activeModelPath = null
    activeSupportsThinking = false
  }
}
