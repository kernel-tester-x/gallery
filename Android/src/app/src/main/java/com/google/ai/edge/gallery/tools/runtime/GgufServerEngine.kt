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
  val maxTokens: Int = 2048,
  val topK: Int = 40,
  val topP: Double = 0.95,
  val temperature: Double = 0.8,
  val systemPrompt: String = "",
)

object GgufConfigCaps {
  val SUPPORTED_CONTROLS = listOf("Max tokens", "TopK", "TopP", "Temperature", "System prompt")
  val HIDDEN_CONTROLS = listOf(
    "Visual token budget (text-only GGUF)",
    "Accelerator GPU toggle (CPU-only llama-server)",
    "Enable thinking",
    "Enable speculative decoding",
  )
}

object GgufServerEngine {
  private const val HOST = "127.0.0.1"
  private const val PORT = 8080
  private const val BASE_URL = "http://$HOST:$PORT"

  @Volatile private var activePid: Int = -1
  @Volatile private var activeModelPath: String? = null

  fun isServerBinaryPresent(context: Context): Boolean {
    val file = File(context.applicationInfo.nativeLibraryDir, "libllama_server.so")
    return file.exists() && file.canExecute()
  }

  fun isRunning(): Boolean = activePid > 0 && checkHealth()

  fun checkHealth(): Boolean {
    return try {
      val conn = (URL("$BASE_URL/health").openConnection() as HttpURLConnection).apply {
        connectTimeout = 800
        readTimeout = 800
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

  suspend fun startModel(
    context: Context,
    modelFile: File,
    contextSize: Int = 4096,
    threads: Int = Runtime.getRuntime().availableProcessors().coerceIn(2, 6),
  ): Result<Unit> {
    if (activeModelPath == modelFile.absolutePath && isRunning()) {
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
    val spawned = NativeSpawn.spawn(
      argv = arrayOf(
        bin.absolutePath,
        "-m", modelFile.absolutePath,
        "--host", HOST,
        "--port", PORT.toString(),
        "-c", contextSize.toString(),
        "-np", "1",
        "--no-warmup",
        "-t", threads.toString(),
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

    val trace = File(context.cacheDir, "gguf_init.log")
    trace.writeText("startModel: spawned pid=$activePid model=${modelFile.name} ctx=$contextSize\n")
    repeat(90) {
      val ok = checkHealth()
      if (ok) {
        runCatching { trace.appendText("health: OK\n") }
        return Result.success(Unit)
      }
      delay(500)
    }
    runCatching { trace.appendText("health: TIMEOUT\n") }
    stop()
    return Result.failure(IllegalStateException("llama-server did not become healthy on $BASE_URL"))
  }

  fun chatComplete(userPrompt: String, config: GgufGenerationConfig): Result<String> {
    val messages = JSONArray()
    if (config.systemPrompt.isNotBlank()) {
      messages.put(JSONObject().put("role", "system").put("content", config.systemPrompt))
    }
    messages.put(JSONObject().put("role", "user").put("content", userPrompt))
    return chatCompleteMessages(messages, config)
  }

  fun chatCompleteMessages(messages: JSONArray, config: GgufGenerationConfig): Result<String> {
    return try {
      val payload = JSONObject()
        .put("messages", messages)
        .put("max_tokens", config.maxTokens)
        .put("top_k", config.topK)
        .put("top_p", config.topP)
        .put("temperature", config.temperature)
        .put("stream", false)

      val conn = (URL("$BASE_URL/v1/chat/completions").openConnection() as HttpURLConnection).apply {
        connectTimeout = 5000
        readTimeout = 120000
        requestMethod = "POST"
        setRequestProperty("Content-Type", "application/json")
        doOutput = true
      }
      conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
      val code = conn.responseCode
      val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
      val body = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
      conn.disconnect()
      if (code !in 200..299) {
        return Result.failure(IllegalStateException("llama-server HTTP $code: ${body.take(300)}"))
      }
      val json = JSONObject(body)
      val reply = json.getJSONArray("choices")
        .getJSONObject(0)
        .getJSONObject("message")
        .getString("content")
      Result.success(reply)
    } catch (t: Throwable) {
      Result.failure(t)
    }
  }

  fun stop() {
    val pid = activePid
    if (pid > 0) {
      runCatching { NativeSpawn.kill(pid, 15) }
      runCatching { NativeSpawn.waitFor(pid, true) }
    }
    activePid = -1
    activeModelPath = null
  }
}