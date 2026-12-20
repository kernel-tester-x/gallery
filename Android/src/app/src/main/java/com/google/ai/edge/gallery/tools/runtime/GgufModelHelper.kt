package com.google.ai.edge.gallery.tools.runtime

import android.content.Context
import android.graphics.Bitmap
import com.google.ai.edge.gallery.data.Model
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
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
    val scope = coroutineScope ?: CoroutineScope(Dispatchers.IO)
    scope.launch(Dispatchers.IO) {
      val err = loadModel(context, model, taskId, supportImage, supportAudio)
      onDone(err.orEmpty())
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
    val modelFile = File(model.getPath(context))
    val ctxSize = model.getIntConfigValue(key = ConfigKeys.MAX_TOKENS, defaultValue = 4096)
    onProgress("Starting local llama-server...")
    val res = GgufServerEngine.startModel(
      context = context,
      modelFile = modelFile,
      contextSize = ctxSize.coerceIn(512, 32768),
    )
    return res.exceptionOrNull()?.message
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
          resultListener("$reply\n\n[Sandbox result]\n$toolOut", true)
        } else {
          resultListener(reply, true)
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