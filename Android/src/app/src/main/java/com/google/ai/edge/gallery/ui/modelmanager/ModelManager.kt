package com.google.ai.edge.gallery.ui.modelmanager

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.google.ai.edge.gallery.GalleryTopAppBar
import com.google.ai.edge.gallery.data.AppBarAction
import com.google.ai.edge.gallery.data.AppBarActionType
import com.google.ai.edge.gallery.data.Model
import com.google.ai.edge.gallery.data.Task

/** A screen to manage models. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelManager(
  task: Task,
  viewModel: ModelManagerViewModel,
  enableAnimation: Boolean,
  navigateUp: () -> Unit,
  onModelClicked: (Model) -> Unit,
  modifier: Modifier = Modifier,
  onBenchmarkClicked: (Model) -> Unit = {},
) {
  val title = task.label
  var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
  var importing by remember {
    mutableStateOf<Pair<Uri, com.google.ai.edge.gallery.proto.ImportedModel>?>(null)
  }
  val importLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        pendingImportUri = uri
      }
    }

  val modelCount by remember {
    derivedStateOf {
      val trigger = task.updateTrigger.value
      if (trigger >= 0) {
        task.models.size
      } else {
        -1
      }
    }
  }

  LaunchedEffect(modelCount) {
    if (modelCount == 0) {
      navigateUp()
    }
  }

  BackHandler { navigateUp() }

  Scaffold(
    modifier = modifier,
    topBar = {
      GalleryTopAppBar(
        title = title,
        leftAction = AppBarAction(actionType = AppBarActionType.NAVIGATE_UP, actionFn = navigateUp),
        rightAction =
          AppBarAction(
            actionType = AppBarActionType.IMPORT_FROM_URL,
            actionFn = { importLauncher.launch(arrayOf("*/*")) },
          ),
      )
    },
  ) { innerPadding ->
    ModelList(
      task = task,
      modelManagerViewModel = viewModel,
      contentPadding = innerPadding,
      enableAnimation = enableAnimation,
      onModelClicked = onModelClicked,
      onBenchmarkClicked = onBenchmarkClicked,
      modifier = Modifier.fillMaxSize(),
    )
  }

  pendingImportUri?.let { uri ->
    ModelImportDialog(
      uri = uri,
      huggingFaceApiClient = viewModel.huggingFaceApiClient,
      onDismiss = { pendingImportUri = null },
      onDone = { imported ->
        pendingImportUri = null
        importing = uri to imported
      },
    )
  }

  // Copy the file into app storage before adding the model to the list.
  importing?.let { (uri, info) ->
    ModelImportingDialog(
      uri = uri,
      info = info,
      onDismiss = { importing = null },
      onDone = {
        viewModel.addImportedLlmModel(it)
        importing = null
      },
    )
  }
}