package com.google.ai.edge.gallery.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.ai.edge.gallery.tools.runtime.SandboxBundleInstaller
import com.google.ai.edge.gallery.tools.runtime.SandboxToolState
import kotlinx.coroutines.launch

private data class ToolStack(
  val id: String,
  val title: String,
  val subtitle: String,
)

private val TOOL_STACKS = listOf(
  ToolStack("web", "Web (JavaScript / TypeScript)", "Ubuntu runtime, Node.js and npm"),
  ToolStack("python", "Python", "python3, pip, venv, build tools"),
  ToolStack("android", "Android (Java / Kotlin)", "JDK 17, ARM64 Android SDK 36, Build Tools 35"),
  ToolStack("cpp", "C/C++", "gcc, g++, make, cmake, gdb"),
  ToolStack("php", "PHP", "php-cli, common extensions, Composer"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsScreen(
  onBack: () -> Unit,
  onOpenTerminal: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var installed by remember { mutableStateOf(SandboxToolState.readInstalled(context)) }
  var installingId by remember { mutableStateOf<String?>(null) }
  var statusText by remember { mutableStateOf<String?>(null) }
  var progress by remember { mutableFloatStateOf(0f) }
  var rootfsReady by remember { mutableStateOf(SandboxToolState.ubuntuRootfsReady(context)) }

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("Tools") },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
          }
        },
      )
    },
    bottomBar = {
      Button(
        onClick = onOpenTerminal,
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 12.dp),
      ) {
        Icon(Icons.Rounded.Terminal, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text("Terminal")
      }
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .padding(horizontal = 16.dp),
    ) {
      Text(
        text = if (rootfsReady) {
          "Ubuntu runtime ready inside PRoot"
        } else {
          "Tap + Add on Web or any tool to download the Ubuntu runtime"
        },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 8.dp),
      )
      if (statusText != null) {
        Text(
          text = statusText.orEmpty(),
          style = MaterialTheme.typography.bodySmall,
          color = if (installingId != null) {
            MaterialTheme.colorScheme.primary
          } else {
            MaterialTheme.colorScheme.error
          },
        )
        if (installingId != null) {
          Spacer(modifier = Modifier.height(4.dp))
          LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth(),
          )
        }
        Spacer(modifier = Modifier.height(8.dp))
      }
      LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.weight(1f),
      ) {
        items(TOOL_STACKS, key = { it.id }) { stack ->
          val isInstalled = (stack.id == "web" && rootfsReady) || (stack.id != "web" && stack.id in installed)
          val isInstalling = installingId == stack.id
          Card(modifier = Modifier.fillMaxWidth()) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                Icons.Rounded.Code,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
              )
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(stack.title, style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  stack.subtitle,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Spacer(modifier = Modifier.width(8.dp))
              if (isInstalled) {
                Icon(
                  Icons.Rounded.CheckCircle,
                  contentDescription = "Installed",
                  tint = MaterialTheme.colorScheme.primary,
                )
              } else {
                FilledTonalButton(
                  enabled = installingId == null,
                  onClick = {
                    installingId = stack.id
                    progress = 0.02f
                    statusText = "Starting ${stack.title}..."
                    scope.launch {
                      val res = SandboxBundleInstaller.installStack(context, stack.id) { st ->
                        statusText = st.message
                        progress = st.fraction
                      }
                      res.onSuccess {
                        installed = SandboxToolState.readInstalled(context)
                        rootfsReady = SandboxToolState.ubuntuRootfsReady(context)
                        statusText = null
                      }.onFailure { err ->
                        statusText = err.message ?: "Install failed"
                      }
                      installingId = null
                    }
                  },
                ) {
                  Icon(Icons.Rounded.Add, contentDescription = null)
                  Spacer(modifier = Modifier.width(4.dp))
                  Text(if (isInstalling) "..." else "Add")
                }
              }
            }
          }
        }
      }
    }
  }
}