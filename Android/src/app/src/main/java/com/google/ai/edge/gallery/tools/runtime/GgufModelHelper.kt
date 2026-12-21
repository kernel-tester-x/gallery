package com.google.ai.edge.gallery.tools.runtime

import android.content.Context
import android.graphics.Bitmap
import com.google.ai.edge.gallery.data.Model
import com.google.ai.edge.gallery.data.markInitialized
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.ToolProvider
import kotlinx.coroutines.CoroutineScope
import com.google.ai.edge.gallery.data.ConfigKeys
import com.google.ai.edge.gallery.runtime.CleanUpListener
import com.google.ai.edge.gallery.runtime.LlmModelHelper
import com.google.ai.edge.gallery.runtime.ResultListener
import com.google.ai.edge.gallery.tools.agent.SandboxToolCall
import com.google.ai.edge.gallery.tools.agent.SandboxToolLayer
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

object GgufModelHelper : LlmModelHelper {
  @Volatile private var appContext: Context? = null
  @Volatile private var systemPrompt: String = ""
  @Volatile private var activeJob: Job? = null

  override fun initialize(
    context: Context,
    model: Model,
    taskId: String,
    supportImage: Boolean,
    supportAudio: Boolean,
    onDone: (String) -> Unit,
    systemInstruction: Contents?,
    tools: List<ToolProvider>,
    enableConversationConstrainedDecoding: Boolean,
    initialMessages: List<Message>,
    coroutineScope: CoroutineScope?,
    enableResponseFormat: Boolean,
  ) {
    appContext = context.applicationContext
    systemPrompt = systemInstruction?.toString().orEmpty()
    if (model.instance != null && GgufServerEngine.isRunning()) {
      model.markInitialized()
      onDone("")
      return
    }
    val scope = coroutineScope ?: CoroutineScope(Dispatchers.IO)
    scope.launch(Dispatchers.IO) {
      val err = loadModel(context, model, taskId, supportImage, supportAudio)
      runCatching { File(context.cacheDir, "gguf_init.log").appendText("onDone: err=${err.orEmpty()} instance=${model.instance != null}\n") }
      withContext(Dispatchers.Main) { onDone(err.orEmpty()) }
    }
  }

  override suspend fun loadModel(
    context: Context,
    model: Model,
    taskId: String,
    supportImage: Boolean,
    supportAudio: Boolean,
    onProgress: (String) -> Unit,
  ): String? {
    appContext = context.applicationContext
    val modelFile = resolveModelFile(context, model) ?: return missingModelMessage(context, model)
    val ctxSize = model.getIntConfigValue(key = ConfigKeys.MAX_TOKENS, defaultValue = 4096)
    // progress suppressed: Gallery treats non-empty onProgress here as init error
    val res = GgufServerEngine.startModel(
      context = context,
      modelFile = modelFile,
      contextSize = ctxSize.coerceIn(512, 2048),
    )
    if (res.isSuccess) {
      model.instance = GgufServerEngine
      model.markInitialized()
    }
    return res.exceptionOrNull()?.message
  }

  private fun candidateDirs(context: Context): List<File> = listOfNotNull(
    context.getExternalFilesDir(null)?.let { File(it, "imports") },
    File(context.filesDir, "imports"),
    File(com.google.ai.edge.gallery.common.getModelStorageDir(context), "imports"),
  ).distinct()

  private fun resolveModelFile(context: Context, model: Model): File? {
    val primary = File(model.getPath(context))
    if (primary.exists()) return primary
    val wanted = primary.name.lowercase()
    val loose = wanted.replace(Regex("[^a-z0-9]"), "")
    for (dir in candidateDirs(context)) {
      val files = dir.listFiles() ?: continue
      files.firstOrNull { it.isFile && it.name.lowercase() == wanted }?.let { return it }
      files.firstOrNull { it.isFile && it.name.lowercase().replace(Regex("[^a-z0-9]"), "") == loose }?.let { return it }
    }
    val roots = listOfNotNull(context.getExternalFilesDir(null), context.filesDir).distinct()
    for (root in roots) {
      root.walkTopDown().maxDepth(4).firstOrNull { f ->
        f.isFile && f.name.endsWith(".gguf", ignoreCase = true) &&
          (f.name.lowercase() == wanted || f.name.lowercase().replace(Regex("[^a-z0-9]"), "") == loose)
      }?.let { return it }
    }
    return null
  }

  private fun missingModelMessage(context: Context, model: Model): String {
    val sb = StringBuilder("Model file not found: ${model.getPath(context)}")
    for (dir in candidateDirs(context)) {
      val names = dir.listFiles()?.joinToString { "${it.name} (${it.length()} B)" } ?: "(folder missing)"
      sb.append("\n${dir.absolutePath}: $names")
    }
    return sb.toString()
  }

  override fun resetConversation(
    model: Model,
    supportImage: Boolean,
    supportAudio: Boolean,
    systemInstruction: Contents?,
    tools: List<ToolProvider>,
    enableConversationConstrainedDecoding: Boolean,
    initialMessages: List<Message>,
    enableResponseFormat: Boolean,
  ) {
    systemPrompt = systemInstruction?.toString().orEmpty()
  }

  override fun resetConversationOrThrow(
    model: Model,
    supportImage: Boolean,
    supportAudio: Boolean,
    systemInstruction: Contents?,
    tools: List<ToolProvider>,
    enableConversationConstrainedDecoding: Boolean,
    initialMessages: List<Message>,
    enableResponseFormat: Boolean,
  ) {
    check(GgufServerEngine.isRunning()) { "GGUF llama-server is not running" }
    systemPrompt = systemInstruction?.toString().orEmpty()
  }

  override fun cleanUp(model: Model, onDone: () -> Unit) {
    activeJob?.cancel()
    activeJob = null
    GgufServerEngine.stop()
    model.instance = null
    onDone()
  }

  override fun runInference(
    model: Model,
    input: String,
    resultListener: ResultListener,
    cleanUpListener: CleanUpListener,
    onError: (message: String) -> Unit,
    images: List<Bitmap>,
    audioClips: List<ByteArray>,
    coroutineScope: CoroutineScope?,
    extraContext: Map<String, String>,
    responseJsonSchema: String?,
  ) {
    val scope = coroutineScope ?: CoroutineScope(Dispatchers.IO)
    val config = GgufGenerationConfig(
      maxTokens = model.getIntConfigValue(key = ConfigKeys.MAX_TOKENS, defaultValue = 2048),
      topK = model.getIntConfigValue(key = ConfigKeys.TOPK, defaultValue = 40),
      topP = model.getFloatConfigValue(key = ConfigKeys.TOPP, defaultValue = 0.95f).toDouble(),
      temperature = model.getFloatConfigValue(key = ConfigKeys.TEMPERATURE, defaultValue = 0.8f).toDouble(),
      systemPrompt = systemPrompt,
    )
    activeJob = scope.launch(Dispatchers.IO) {
      val result = GgufServerEngine.chatComplete(input, config)
      result.onSuccess { reply ->
        val ctx = appContext
        val toolCall = parseSandboxToolCall(reply)
        if (ctx != null && toolCall != null) {
          val toolOut = SandboxToolLayer.execute(ctx, toolCall)
            .getOrElse { "Tool error: ${it.message}" }
          resultListener("$reply\n\n[Sandbox result]\n$toolOut", true, null)
        } else {
          resultListener(reply, true, null)
        }
      }.onFailure { err ->
        onError(err.message ?: "GGUF inference failed")
      }
    }
  }

  override fun stopResponse(model: Model) {
    activeJob?.cancel()
    activeJob = null
  }

  private fun parseSandboxToolCall(text: String): SandboxToolCall? {
    val start = text.indexOf("{\"tool\"")
    if (start < 0) return null
    val end = text.indexOf('}', start)
    if (end < 0) return null
    return runCatching {
      val obj = JSONObject(text.substring(start, text.lastIndexOf('}') + 1))
      val tool = obj.optString("tool")
      if (tool.isBlank()) return null
      SandboxToolCall(tool = tool, args = obj.optJSONObject("args") ?: JSONObject())
    }.getOrNull()
  }
}