package com.google.ai.edge.gallery.tools.runtime

import android.content.Context
import android.graphics.Bitmap
import com.google.ai.edge.gallery.data.ConfigKeys
import com.google.ai.edge.gallery.data.Model
import com.google.ai.edge.gallery.data.markInitialized
import com.google.ai.edge.gallery.runtime.CleanUpListener
import com.google.ai.edge.gallery.runtime.LlmModelHelper
import com.google.ai.edge.gallery.runtime.ResultListener
import com.google.ai.edge.gallery.tools.agent.SandboxAgentEngine
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.ToolProvider
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

object GgufModelHelper : LlmModelHelper {
  private const val DEFAULT_SYSTEM_PROMPT = "You are a helpful assistant running on the user's phone. Be concise."
  @Volatile private var appContext: Context? = null
  @Volatile private var systemPrompt: String = ""
  @Volatile private var activeJob: Job? = null
  private val historyLock = Any()
  private val chatHistory = ArrayList<Pair<String, String>>()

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
    val ctxSize = model.getIntConfigValue(key = ConfigKeys.MAX_TOKENS, defaultValue = 2048).coerceIn(512, 4096)
    val res = GgufServerEngine.startModel(
      context = context,
      modelFile = modelFile,
      contextSize = ctxSize,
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
    synchronized(historyLock) { chatHistory.clear() }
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
    synchronized(historyLock) { chatHistory.clear() }
  }

  override fun cleanUp(model: Model, onDone: () -> Unit) {
    activeJob?.cancel()
    activeJob = null
    synchronized(historyLock) { chatHistory.clear() }
    GgufServerEngine.stop()
    model.instance = null
    onDone()
  }

  private fun isCodingTaskPrompt(input: String): Boolean {
    val lower = input.lowercase()
    return listOf(
      "create ", "write file", "edit ", "modify ", "delete file", "list files",
      "read file", "run ", "execute ", "terminal", "shell", "command",
      "python", "node ", "npm ", "php ", "gcc", "clang", "script",
      ".py", ".js", ".ts", ".kt", ".java", ".c", ".cpp", ".php", ".html", ".json", ".zip", "uploads/",
    ).any { lower.contains(it) }
  }

  private fun buildMessages(userInput: String): JSONArray {
    val msgs = JSONArray()
    val sys = systemPrompt.ifBlank { DEFAULT_SYSTEM_PROMPT }
    msgs.put(JSONObject().put("role", "system").put("content", sys))
    synchronized(historyLock) {
      var used = 0
      val kept = ArrayList<Pair<String, String>>()
      for (m in chatHistory.asReversed()) {
        used += m.second.length
        if (used > 6000 && kept.isNotEmpty()) break
        kept.add(m)
      }
      for (m in kept.asReversed()) {
        msgs.put(JSONObject().put("role", m.first).put("content", m.second))
      }
    }
    msgs.put(JSONObject().put("role", "user").put("content", userInput))
    return msgs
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
    val enableThinking = when (extraContext["enable_thinking"]) {
      "true" -> true
      "false" -> false
      else -> model.getBooleanConfigValue(key = ConfigKeys.ENABLE_THINKING, defaultValue = false)
    }
    val config = GgufGenerationConfig(
      maxTokens = model.getIntConfigValue(key = ConfigKeys.MAX_TOKENS, defaultValue = 768).coerceIn(64, 4096),
      topK = model.getIntConfigValue(key = ConfigKeys.TOPK, defaultValue = 40),
      topP = model.getFloatConfigValue(key = ConfigKeys.TOPP, defaultValue = 0.95f).toDouble(),
      temperature = model.getFloatConfigValue(key = ConfigKeys.TEMPERATURE, defaultValue = 0.7f).toDouble(),
      systemPrompt = systemPrompt,
      enableThinking = enableThinking,
    )
    activeJob = scope.launch(Dispatchers.IO) {
      val ctx = appContext
      val needsCodingLoop = isCodingTaskPrompt(input)
      val result = if (ctx != null && needsCodingLoop) {
        val historySnapshot = synchronized(historyLock) { chatHistory.toList() }
        SandboxAgentEngine.runSession(
          context = ctx,
          prompt = input,
          history = historySnapshot,
          enableThinking = enableThinking,
          maxTokens = config.maxTokens,
          temperature = config.temperature,
          topK = config.topK,
          topP = config.topP,
          onDelta = { delta -> resultListener(delta, false, null) },
          onStatus = { st -> if (st.isNotBlank()) resultListener("\n[$st]\n", false, null) },
          isStopped = { !isActive },
        )
      } else {
        val messages = buildMessages(input)
        GgufServerEngine.chatStream(
          messages = messages,
          config = config,
          isCancelled = { !isActive },
          onDelta = { delta -> resultListener(delta, false, null) },
        )
      }
      result.onSuccess { reply ->
        synchronized(historyLock) {
          chatHistory.add("user" to input)
          chatHistory.add("assistant" to reply)
        }
        resultListener("", true, null)
      }.onFailure { err ->
        onError(err.message ?: "GGUF inference failed")
      }
    }
  }

  override fun stopResponse(model: Model) {
    activeJob?.cancel()
    activeJob = null
  }
}