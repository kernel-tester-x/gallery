package com.google.ai.edge.gallery.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.google.ai.edge.gallery.tools.runtime.SandboxRuntime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsTerminalScreen(onBack: () -> Unit) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val scrollState = rememberScrollState()
  var logText by remember { mutableStateOf("Running sandbox runtime check...\n") }
  var commandInput by remember { mutableStateOf("") }
  var running by remember { mutableStateOf(false) }

  fun runProbe() {
    if (running) return
    running = true
    scope.launch {
      val report = withContext(Dispatchers.IO) {
        val r = SandboxRuntime.probe(context)
        buildString {
          appendLine("=== Sandbox Runtime Probe ===")
          appendLine("arm64Supported: ${r.arm64Supported}")
          appendLine("targetSdk: ${r.targetSdk}")
          appendLine("nativeDir: ${r.nativeDir}")
          r.binaries.forEach { (name, ok) ->
            appendLine("  $name: ${if (ok) "OK (exec)" else "MISSING / NOT EXEC"}")
          }
          appendLine("\nproot --version exit: ${r.prootExitCode}")
          appendLine(r.prootOutput)
          appendLine("\nllama-server --version exit: ${r.llamaExitCode}")
          appendLine(r.llamaOutput)
        }
      }
      logText = report + "\n"
      running = false
    }
  }

  fun submitCommand() {
    val cmd = commandInput.trim()
    if (running || cmd.isEmpty()) return
    commandInput = ""
    running = true
    logText += "$ $cmd\n"
    scope.launch {
      val (exit, out) = withContext(Dispatchers.IO) {
        SandboxRuntime.runShell(context, cmd)
      }
      logText += "$out\n[exit=$exit]\n\n"
      running = false
    }
  }

  LaunchedEffect(Unit) { runProbe() }
  LaunchedEffect(logText) { scrollState.animateScrollTo(scrollState.maxValue) }

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("Terminal") },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
          }
        },
        actions = {
          if (running) {
            IconButton(onClick = { SandboxRuntime.interruptActive() }) {
              Icon(Icons.Rounded.Stop, contentDescription = "Ctrl+C")
            }
          }
          Button(
            onClick = { runProbe() },
            enabled = !running,
            modifier = Modifier.padding(end = 8.dp),
          ) {
            Text("Re-check")
          }
        },
      )
    }
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .padding(12.dp),
    ) {
      Surface(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = MaterialTheme.shapes.medium,
      ) {
        Text(
          text = logText,
          fontFamily = FontFamily.Monospace,
          style = MaterialTheme.typography.bodySmall,
          modifier = Modifier
            .verticalScroll(scrollState)
            .padding(12.dp),
        )
      }
      Spacer(modifier = Modifier.height(8.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = commandInput,
          onValueChange = { commandInput = it },
          modifier = Modifier.weight(1f),
          singleLine = true,
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
          keyboardActions = KeyboardActions(onSend = { submitCommand() }),
          placeholder = { Text("Run shell command...") },
        )
        IconButton(
          enabled = !running && commandInput.isNotBlank(),
          onClick = { submitCommand() },
        ) {
          Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Run")
        }
      }
    }
  }
}