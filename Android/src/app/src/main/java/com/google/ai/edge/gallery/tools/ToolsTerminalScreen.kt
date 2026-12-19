package com.google.ai.edge.gallery.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsTerminalScreen(
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val scope = rememberCoroutineScope()
  val scrollState = rememberScrollState()
  var command by remember { mutableStateOf("") }
  var output by remember { mutableStateOf("Sandbox terminal ready.\n") }

  fun runCommand(cmd: String) {
    val trimmed = cmd.trim()
    if (trimmed.isEmpty()) return
    command = ""
    output += "$ $trimmed\n"
    scope.launch {
      val result = withContext(Dispatchers.IO) {
        try {
          val proc = ProcessBuilder("/system/bin/sh", "-c", trimmed)
            .directory(File(System.getProperty("java.io.tmpdir") ?: "/data/local/tmp"))
            .redirectErrorStream(true)
            .start()
          proc.inputStream.bufferedReader().readText()
        } catch (e: Exception) {
          "Error: ${e.message}\n"
        }
      }
      output += if (result.endsWith("\n")) result else "$result\n"
      scrollState.animateScrollTo(scrollState.maxValue)
    }
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = MaterialTheme.colorScheme.background,
    topBar = {
      TopAppBar(
        title = { Text("Terminal") },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
          }
        },
      )
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .padding(16.dp),
    ) {
      Text(
        text = output,
        fontFamily = FontFamily.Monospace,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
          .background(MaterialTheme.colorScheme.surfaceContainerLowest)
          .padding(12.dp)
          .verticalScroll(scrollState),
      )
      Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedTextField(
          value = command,
          onValueChange = { command = it },
          placeholder = { Text("Enter command") },
          singleLine = true,
          modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(8.dp))
        IconButton(onClick = { runCommand(command) }) {
          Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Run")
        }
      }
    }
  }
}