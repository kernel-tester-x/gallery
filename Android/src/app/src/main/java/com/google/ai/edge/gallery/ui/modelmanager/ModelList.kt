/*
 * Copyright 2025 Google LLC
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.google.ai.edge.gallery.ui.modelmanager
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.runtime.LaunchedEffect
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

// import androidx.compose.ui.tooling.preview.Preview
// import com.google.ai.edge.gallery.ui.preview.PreviewModelManagerViewModel
// import com.google.ai.edge.gallery.ui.preview.TASK_TEST1
// import com.google.ai.edge.gallery.ui.theme.GalleryTheme

import androidx.compose.ui.platform.LocalContext

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.google.ai.edge.gallery.R
import com.google.ai.edge.gallery.data.Model
import com.google.ai.edge.gallery.data.Task
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.google.ai.edge.gallery.data.BuiltInTaskId
import com.google.ai.edge.gallery.proto.ImportedModel
import com.google.ai.edge.gallery.proto.LlmConfig
import com.google.ai.edge.gallery.tools.runtime.GgufCatalog
import com.google.ai.edge.gallery.tools.runtime.GgufPreset
import kotlinx.coroutines.launch
import com.google.ai.edge.gallery.data.supportModelBenchmark
import com.google.ai.edge.gallery.ui.common.ClickableLink
import com.google.ai.edge.gallery.ui.common.RevealingText
import com.google.ai.edge.gallery.ui.common.TaskIcon
import com.google.ai.edge.gallery.ui.common.getTaskBgColor
import com.google.ai.edge.gallery.ui.common.getTaskBgGradientColors
import com.google.ai.edge.gallery.ui.common.modelitem.ModelItem
import com.google.ai.edge.gallery.ui.common.rememberDelayedAnimationProgress
import com.google.ai.edge.gallery.ui.theme.bodyLargeNarrow
import com.google.ai.edge.gallery.ui.theme.headlineLargeMedium

private const val TAG = "AGModelList"
private val CONTENT_ANIMATION_OFFSET = 16.dp
private const val ANIMATION_INIT_DELAY = 80L
private const val TASK_DESCRIPTION_SECTION_ANIMATION_START = 400
private const val MODEL_LIST_ANIMATION_START = TASK_DESCRIPTION_SECTION_ANIMATION_START + 150
private const val DEFAULT_ANIMATION_DURATION = 700
private const val TASK_ICON_ANIMATION_DURATION = 1100

/** The list of models in the model manager. */
@Composable
fun ModelList(
  task: Task,
  modelManagerViewModel: ModelManagerViewModel,
  contentPadding: PaddingValues,
  enableAnimation: Boolean,
  onModelClicked: (Model) -> Unit,
  onBenchmarkClicked: (Model) -> Unit,
  modifier: Modifier = Modifier,
) {
  // This is just to update "models" list when task.updateTrigger is updated so that the UI can
  // be properly updated.
  val models by
    remember(task) {
      derivedStateOf {
        val trigger = task.updateTrigger.value
        if (trigger >= 0) {
          task.models.toList().filter { !it.downloadInfo.imported }
        } else {
          listOf()
        }
      }
    }
  val importedModels by
    remember(task) {
      derivedStateOf {
        val trigger = task.updateTrigger.value
        if (trigger >= 0) {
          task.models.toList().filter { it.downloadInfo.imported }
        } else {
          listOf()
        }
      }
    }
  val modelVariants by
    remember(task) {
      derivedStateOf {
        val trigger = task.updateTrigger.value
        if (trigger >= 0) {
          task.models
            .toList()
            .filter { it.isVariant }
            .groupBy { it.hierarchy.parentModelName.orEmpty() }
        } else {
          mapOf()
        }
      }
    }

  val listState = rememberLazyListState()

  val headerAnimation = rememberTaskHeaderAnimation(enableAnimation = enableAnimation)
  val modelListProgress = headerAnimation.modelListProgress
  val modelItemExpandedStates = remember { mutableStateMapOf<String, Boolean>() }
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val isChatTask = task.id == BuiltInTaskId.LLM_CHAT
  val totalRamGb = remember(context) { GgufCatalog.getTotalRamGb(context) }
  var ggufQuery by remember { mutableStateOf("") }
  var ggufSearching by remember { mutableStateOf(false) }
  var ggufSearchResults by remember { mutableStateOf<List<GgufPreset>?>(null) }
  var ggufError by remember { mutableStateOf<String?>(null) }
  val ggufDownloadProgress = remember { mutableStateMapOf<String, Int>() }
  var ggufRefreshTick by remember { mutableIntStateOf(0) }
  val downloadedModels by
    remember(task, models, importedModels) {
      derivedStateOf {
        (models + importedModels).filter { !it.isVariant && modelManagerViewModel.isModelDownloaded(it) }
      }
    }
  fun registerGgufModel(file: java.io.File, preset: GgufPreset) {
    val supportsThinking = file.name.contains("qwen3", ignoreCase = true) || file.name.contains("r1", ignoreCase = true)
    val imported = ImportedModel.newBuilder()
      .setFileName(file.name)
      .setFileSize(file.length())
      .setDisplayName(preset.title)
      .setLlmConfig(
        LlmConfig.newBuilder()
          .addCompatibleAccelerators("CPU")
          .setDefaultMaxTokens(4096)
          .setDefaultTopk(40)
          .setDefaultTopp(0.9f)
          .setDefaultTemperature(0.7f)
          .setSupportThinking(supportsThinking)
          .build()
      )
      .build()
    modelManagerViewModel.addImportedLlmModel(imported)
  }

  val context = LocalContext.current
  val downloadedModels by remember(task) {
    derivedStateOf {
      val trigger = task.updateTrigger.value
      if (trigger >= 0) {
        task.models.toList().filter { modelManagerViewModel.isModelDownloaded(it) }.distinctBy { it.name }
      } else {
        emptyList()
      }
    }
  }
  var modelSearchQuery by remember { mutableStateOf("") }
  val filteredModels = remember(models, modelSearchQuery) {
    val q = modelSearchQuery.trim()
    if (q.isEmpty()) models else models.filter { it.name.contains(q, ignoreCase = true) }
  }
  var hfGgufResults by remember { mutableStateOf<List<Pair<String, Long>>>(emptyList()) }
  var hfSearching by remember { mutableStateOf(false) }
  var hfError by remember { mutableStateOf<String?>(null) }
  LaunchedEffect(modelSearchQuery) {
    val q = modelSearchQuery.trim()
    if (q.length < 2) {
      hfGgufResults = emptyList()
      hfSearching = false
      hfError = null
      return@LaunchedEffect
    }
    hfSearching = true
    hfError = null
    delay(350L)
    val fetched = withContext(Dispatchers.IO) {
      runCatching {
        val enc = URLEncoder.encode(q, "UTF-8")
        val conn = (URL("https://huggingface.co/api/models?search=$enc&filter=gguf&sort=downloads&limit=8").openConnection() as HttpURLConnection).apply {
          connectTimeout = 5000
          readTimeout = 8000
          requestMethod = "GET"
        }
        val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        conn.disconnect()
        val arr = JSONArray(body)
        buildList {
          for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id")
            if (id.isNotBlank()) add(id to obj.optLong("downloads", 0L))
          }
        }
      }
    }
    hfSearching = false
    fetched.onSuccess { hfGgufResults = it }
      .onFailure {
        hfGgufResults = emptyList()
        hfError = "Could not reach Hugging Face"
      }
  }

  Box(
    contentAlignment = Alignment.BottomEnd,
    modifier = Modifier.background(color = getTaskBgColor(task = task)),
  ) {
    LazyColumn(
      modifier = modifier.padding(horizontal = 16.dp),
      contentPadding = contentPadding,
      verticalArrangement = Arrangement.spacedBy(8.dp),
      state = listState,
    ) {
      // Task header area.
      item(key = "taskHeader") {
        TaskHeader(
          task = task,
          modelCount = models.size + importedModels.size,
          animation = headerAnimation,
        )
      }

      // Downloaded models section inside AI Chat model list.
      if (downloadedModels.isNotEmpty()) {
        item(key = "downloadedModelsTitle") {
          Text(
            "Downloaded",
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.labelLarge,
            modifier =
              Modifier.padding(horizontal = 16.dp)
                .padding(top = 8.dp, bottom = 4.dp)
                .graphicsLayer {
                  alpha = modelListProgress
                  translationY = (CONTENT_ANIMATION_OFFSET * (1 - modelListProgress)).toPx()
                },
          )
        }
        items(items = downloadedModels, key = { "dl_${it.name}" }) { model ->
          ModelItem(
            model = model,
            task = task,
            modelManagerViewModel = modelManagerViewModel,
            onModelClicked = onModelClicked,
            onBenchmarkClicked = onBenchmarkClicked,
            isBenchmarkSupported = model.supportModelBenchmark,
            modifier =
              Modifier.graphicsLayer {
                alpha = modelListProgress
                translationY = (CONTENT_ANIMATION_OFFSET * (1 - modelListProgress)).toPx()
              },
          )
        }
      }

      // Downloaded section for AI Chat.
      if (isChatTask && downloadedModels.isNotEmpty()) {
        item(key = "downloadedModelsTitle") {
          Text(
            "Downloaded",
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
          )
        }
        items(items = downloadedModels, key = { "dl_${it.name}" }) { model ->
          ModelItem(
            model = model,
            task = task,
            modelManagerViewModel = modelManagerViewModel,
            onModelClicked = onModelClicked,
            onBenchmarkClicked = onBenchmarkClicked,
            isBenchmarkSupported = model.supportModelBenchmark,
          )
        }
      }

      // Title for recommended models (Google defaults kept intact).
      if (!models.isEmpty()) {
        item(key = "recommendedModelsTitle") {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
              Modifier.fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .graphicsLayer {
                  alpha = modelListProgress
                  translationY = (CONTENT_ANIMATION_OFFSET * (1 - modelListProgress)).toPx()
                },
          ) {
            Text(
              stringResource(R.string.model_list_recommended_models_title),
              color = MaterialTheme.colorScheme.onSurface,
              style = MaterialTheme.typography.labelLarge,
              modifier = Modifier.weight(1f).padding(start = 8.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedTextField(
              value = modelSearchQuery,
              onValueChange = { modelSearchQuery = it },
              singleLine = true,
              shape = RoundedCornerShape(24.dp),
              placeholder = { Text("Search", style = MaterialTheme.typography.bodySmall) },
              leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "Search models") },
              trailingIcon = {
                if (modelSearchQuery.isNotEmpty()) {
                  IconButton(onClick = { modelSearchQuery = "" }) {
                    Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                  }
                }
              },
              textStyle = MaterialTheme.typography.bodySmall,
              modifier = Modifier.weight(1.2f),
            )
          }
        }
      }

      // List of models within a task.
      items(items = filteredModels) { model ->
        if (!model.isVariant) {
          val expanded = modelItemExpandedStates.getOrDefault(model.name, null)
          ModelItem(
            model = model,
            modelVariants = modelVariants.getOrDefault(model.name, listOf()),
            task = task,
            modelManagerViewModel = modelManagerViewModel,
            onModelClicked = onModelClicked,
            onBenchmarkClicked = onBenchmarkClicked,
            expanded = expanded,
            onExpanded = { modelItemExpandedStates[model.name] = it },
            isBenchmarkSupported = model.supportModelBenchmark,
            modifier =
              Modifier.graphicsLayer {
                alpha = modelListProgress
                translationY = (CONTENT_ANIMATION_OFFSET * (1 - modelListProgress)).toPx()
              },
          )
        }
      }

      // Live Hugging Face GGUF search results.
      if (modelSearchQuery.trim().length >= 2) {
        item(key = "hfGgufHeader") {
          Text(
            if (hfSearching) "Searching Hugging Face GGUF..." else "Hugging Face GGUF",
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 16.dp).padding(top = 16.dp, bottom = 4.dp),
          )
        }
        if (hfError != null) {
          item(key = "hfGgufError") {
            Text(
              hfError.orEmpty(),
              color = MaterialTheme.colorScheme.error,
              style = MaterialTheme.typography.bodySmall,
              modifier = Modifier.padding(horizontal = 16.dp),
            )
          }
        }
        items(items = hfGgufResults, key = { "hf_${it.first}" }) { (repoId, downloads) ->
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
              .fillMaxWidth()
              .clickable {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://huggingface.co/$repoId"))
                runCatching { context.startActivity(intent) }
              },
          ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
              Text(
                repoId,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                "GGUF - $downloads downloads - Tap to open",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }

      // Coding models (GGUF via llama-server) + live HF search for AI Chat.
      if (isChatTask) {
        item(key = "codingModelsHeader") {
          Column(modifier = Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 4.dp)) {
            Text(
              "Coding models (GGUF)",
              color = MaterialTheme.colorScheme.onSurface,
              style = MaterialTheme.typography.labelLarge,
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            OutlinedTextField(
              value = ggufQuery,
              onValueChange = { ggufQuery = it },
              placeholder = { Text("Search Hugging Face GGUF (e.g. Qwen Coder)") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
              trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  if (ggufQuery.isNotEmpty() || ggufSearchResults != null) {
                    IconButton(onClick = { ggufQuery = ""; ggufSearchResults = null; ggufError = null }) {
                      Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                    }
                  }
                  IconButton(
                    enabled = !ggufSearching,
                    onClick = {
                      ggufSearching = true; ggufError = null
                      scope.launch {
                        runCatching { GgufCatalog.searchHuggingFaceGguf(ggufQuery.trim()) }
                          .onSuccess { ggufSearchResults = it }
                          .onFailure { ggufError = it.message ?: "Search failed" }
                        ggufSearching = false
                      }
                    },
                  ) {
                    if (ggufSearching) {
                      CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                      Icon(Icons.Rounded.Search, contentDescription = "Search GGUF")
                    }
                  }
                }
              },
            )
            if (ggufError != null) {
              Text(
                ggufError.orEmpty(),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 4.dp, start = 4.dp),
              )
            }
          }
        }
        val ggufItems = ggufSearchResults ?: GgufCatalog.codingPresets
        items(items = ggufItems, key = { "gguf_${it.id}_${ggufRefreshTick}" }) { preset ->
          val (fitText, fitColorHex) = GgufCatalog.compatibilityLabel(totalRamGb, preset)
          val progress = ggufDownloadProgress[preset.id]
          val localFile = remember(preset.filename, ggufRefreshTick) {
            GgufCatalog.findLocalFile(context, preset.filename)
          }
          val registered = importedModels.any { it.name == preset.filename }
          Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(preset.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(fitText, color = Color(fitColorHex), style = MaterialTheme.typography.labelSmall)
              }
              Text(preset.sizeLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              Text(preset.codingNote, style = MaterialTheme.typography.bodySmall)
              if (progress != null && progress in 0..99) {
                LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                Text("Downloading... $progress%", style = MaterialTheme.typography.labelSmall)
              } else if (localFile != null && registered) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                  Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Color(0xFF81C995), modifier = Modifier.size(16.dp))
                  Text("Ready in Downloaded", style = MaterialTheme.typography.labelSmall)
                }
              } else if (localFile != null) {
                OutlinedButton(onClick = { registerGgufModel(localFile, preset); ggufRefreshTick++ }) {
                  Text("Add to Downloaded")
                }
              } else {
                OutlinedButton(
                  onClick = {
                    ggufDownloadProgress[preset.id] = 0; ggufError = null
                    scope.launch {
                      runCatching {
                        GgufCatalog.downloadModel(context, preset) { pct -> ggufDownloadProgress[preset.id] = pct }
                      }.onSuccess { file ->
                        ggufDownloadProgress.remove(preset.id)
                        registerGgufModel(file, preset)
                        ggufRefreshTick++
                      }.onFailure {
                        ggufDownloadProgress.remove(preset.id)
                        ggufError = "Download failed: ${it.message}"
                      }
                    }
                  },
                  modifier = Modifier.padding(top = 4.dp),
                ) {
                  Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.size(6.dp))
                  Text("Download")
                }
              }
            }
          }
        }
      }

      // Title for imported models.
      if (importedModels.isNotEmpty()) {
        item(key = "importedModelsTitle") {
          Text(
            stringResource(R.string.model_list_imported_models_title),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.labelLarge,
            modifier =
              Modifier.padding(horizontal = 16.dp)
                .padding(top = 32.dp, bottom = 8.dp)
                .graphicsLayer {
                  alpha = modelListProgress
                  translationY = (CONTENT_ANIMATION_OFFSET * (1 - modelListProgress)).toPx()
                },
          )
        }
      }

      // List of imported models within a task.
      items(items = importedModels, key = { it.name }) { model ->
        Box {
          ModelItem(
            model = model,
            task = task,
            modelManagerViewModel = modelManagerViewModel,
            onModelClicked = onModelClicked,
            onBenchmarkClicked = onBenchmarkClicked,
            isBenchmarkSupported = model.supportModelBenchmark,
            modifier =
              Modifier.graphicsLayer {
                alpha = modelListProgress
                translationY = (CONTENT_ANIMATION_OFFSET * (1 - modelListProgress)).toPx()
              },
          )
        }
      }
    }

    // Gradient overlay at the bottom.
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .height(contentPadding.calculateBottomPadding())
          .background(
            Brush.verticalGradient(
              colors = listOf(Color.Transparent, MaterialTheme.colorScheme.surfaceContainer)
            )
          )
          .align(Alignment.BottomCenter)
    )
  }
}

/** Progress of the staggered entrance animation of [TaskHeader] and the list below it. */
data class TaskHeaderAnimation(
  val taskIconProgress: Float,
  val taskLabelProgress: Float,
  val descriptionProgress: Float,
  val modelListProgress: Float,
)

/** Runs the entrance animation of [TaskHeader], or skips it when [enableAnimation] is false. */
@Composable
fun rememberTaskHeaderAnimation(enableAnimation: Boolean): TaskHeaderAnimation {
  val taskIconProgress =
    if (!enableAnimation) {
      1f
    } else {
      rememberDelayedAnimationProgress(
        initialDelay = ANIMATION_INIT_DELAY,
        animationDurationMs = TASK_ICON_ANIMATION_DURATION,
        animationLabel = "task icon",
      )
    }

  val taskLabelProgress =
    if (!enableAnimation) {
      1f
    } else {
      rememberDelayedAnimationProgress(
        initialDelay = ANIMATION_INIT_DELAY + 300,
        animationDurationMs = TASK_ICON_ANIMATION_DURATION,
        animationLabel = "task label",
      )
    }

  val descriptionProgress =
    if (!enableAnimation) {
      1f
    } else {
      rememberDelayedAnimationProgress(
        initialDelay = ANIMATION_INIT_DELAY + TASK_DESCRIPTION_SECTION_ANIMATION_START,
        animationDurationMs = DEFAULT_ANIMATION_DURATION,
        animationLabel = "description",
      )
    }

  val modelListProgress =
    if (!enableAnimation) {
      1f
    } else {
      rememberDelayedAnimationProgress(
        initialDelay = ANIMATION_INIT_DELAY + MODEL_LIST_ANIMATION_START,
        animationDurationMs = DEFAULT_ANIMATION_DURATION,
        animationLabel = "model_list",
      )
    }
  return TaskHeaderAnimation(
    taskIconProgress = taskIconProgress,
    taskLabelProgress = taskLabelProgress,
    descriptionProgress = descriptionProgress,
    modelListProgress = modelListProgress,
  )
}

/**
 * The header at the top of a task's model list: the task icon, name, description, links, and the
 * number of available models.
 *
 * @param modelCountText Replaces the "N models available" line, for example with per-kind counts.
 */
@Composable
fun TaskHeader(
  task: Task,
  modelCount: Int,
  animation: TaskHeaderAnimation,
  modifier: Modifier = Modifier,
  modelCountText: String? = null,
) {
  Column(modifier = modifier) {
    Spacer(modifier = Modifier.height(32.dp))
    Column(
      verticalArrangement = Arrangement.spacedBy(8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
    ) {
      // Task icon.
      TaskIcon(task = task, width = 64.dp, animationProgress = animation.taskIconProgress)

      // Task name.
      Box(
        modifier =
          Modifier.offset(x = (20f * (1f - animation.taskIconProgress)).dp).semantics {
            contentDescription = task.label
          }
      ) {
        RevealingText(
          text = task.label,
          style =
            headlineLargeMedium.copy(
              brush = Brush.linearGradient(getTaskBgGradientColors(task = task))
            ),
          textAlign = TextAlign.Center,
          animationProgress = animation.taskIconProgress,
        )
        RevealingText(
          text = task.label,
          style = headlineLargeMedium,
          textAlign = TextAlign.Center,
          animationProgress = animation.taskLabelProgress,
        )
      }

      // Experimental pill
      if (task.experimental) {
        Box(modifier = Modifier.fillMaxWidth()) {
          Surface(
            shape = CircleShape, // This creates the "pill" effect
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier =
              Modifier.align(Alignment.Center).graphicsLayer {
                alpha = animation.descriptionProgress
                translationY =
                  (CONTENT_ANIMATION_OFFSET * (1 - animation.descriptionProgress)).toPx()
              },
          ) {
            Text(
              text = stringResource(R.string.model_list_experimental_label),
              style = bodyLargeNarrow.copy(fontWeight = FontWeight.Bold),
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
          }
        }
      }

      // Description.
      Text(
        task.description,
        textAlign = TextAlign.Center,
        style = bodyLargeNarrow,
        modifier =
          Modifier.graphicsLayer {
            alpha = animation.descriptionProgress
            translationY = (CONTENT_ANIMATION_OFFSET * (1 - animation.descriptionProgress)).toPx()
          },
      )

      // Urls.
      if (task.docUrl.isNotEmpty() || task.sourceCodeUrl.isNotEmpty()) {
        Box(
          modifier =
            Modifier.padding(vertical = 8.dp).graphicsLayer {
              alpha = animation.descriptionProgress
              translationY = (CONTENT_ANIMATION_OFFSET * (1 - animation.descriptionProgress)).toPx()
            }
        ) {
          Column(
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            if (task.docUrl.isNotEmpty()) {
              ClickableLink(
                url = task.docUrl,
                linkText = stringResource(R.string.api_doc),
                icon = Icons.Outlined.Description,
              )
            }
            if (task.sourceCodeUrl.isNotEmpty()) {
              ClickableLink(
                url = task.sourceCodeUrl,
                linkText = stringResource(R.string.example_code),
                icon = Icons.Outlined.Code,
              )
            }
          }
        }
      }

      // Models available.
      val resources = LocalContext.current.resources
      Text(
        modelCountText
          ?: resources.getQuantityString(
            R.plurals.model_list_number_of_models_available,
            modelCount,
            modelCount,
          ),
        textAlign = TextAlign.Center,
        color = MaterialTheme.colorScheme.onSurface,
        style = MaterialTheme.typography.bodyMedium,
        modifier =
          Modifier.alpha(0.6f).graphicsLayer {
            alpha = animation.descriptionProgress * 0.6f
            translationY = (CONTENT_ANIMATION_OFFSET * (1 - animation.descriptionProgress)).toPx()
          },
      )
    }
  }
}

// @Preview(showBackground = true)
// @Composable
// fun ModelListPreview() {
//   val context = LocalContext.current

//   GalleryTheme {
//     ModelList(
//       task = TASK_TEST1,
//       modelManagerViewModel = PreviewModelManagerViewModel(context = context),
//       onModelClicked = {},
//       contentPadding = PaddingValues(all = 16.dp),
//     )
//   }
// }
