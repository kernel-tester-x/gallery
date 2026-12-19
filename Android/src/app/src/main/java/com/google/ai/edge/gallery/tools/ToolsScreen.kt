package com.google.ai.edge.gallery.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

data class DevToolItem(
  val id: String,
  val title: String,
  val description: String,
  val preinstalled: Boolean = false,
)

private val defaultTools = listOf(
  DevToolItem(
    id = "web",
    title = "Web (JavaScript / TypeScript)",
    description = "Node.js and npm",
    preinstalled = true,
  ),
  DevToolItem(
    id = "python",
    title = "Python",
    description = "python3, pip, venv, build tools",
  ),
  DevToolItem(
    id = "android",
    title = "Android (Java / Kotlin)",
    description = "JDK 17, ARM64 Android SDK 36, Build Tools 35",
  ),
  DevToolItem(
    id = "cpp",
    title = "C/C++",
    description = "gcc, g++, make, cmake, gdb",
  ),
  DevToolItem(
    id = "php",
    title = "PHP",
    description = "php-cli, common extensions, Composer",
  ),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsScreen(
  onBack: () -> Unit,
  onOpenTerminal: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val statusMap = remember {
    mutableStateMapOf<String, String>().apply {
      defaultTools.forEach { put(it.id, if (it.preinstalled) "installed" else "ready") }
    }
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = MaterialTheme.colorScheme.background,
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
          .padding(horizontal = 16.dp, vertical = 16.dp),
        shape = RoundedCornerShape(16.dp),
      ) {
        Icon(Icons.Rounded.Terminal, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text("Terminal")
      }
    },
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        Text(
          text = "Developer tools and Ubuntu runtime",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(bottom = 4.dp),
        )
      }
      items(defaultTools, key = { it.id }) { tool ->
        val status = statusMap[tool.id] ?: "ready"
        Card(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(20.dp),
          colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
          ),
        ) {
          Column(modifier = Modifier.padding(16.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                Icons.Rounded.Code,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp),
              )
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = tool.title,
                  style = MaterialTheme.typography.titleMedium,
                )
                Text(
                  text = tool.description,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Spacer(modifier = Modifier.width(8.dp))
              when (status) {
                "installed" -> {
                  Icon(
                    Icons.Rounded.CheckCircle,
                    contentDescription = "Installed",
                    tint = MaterialTheme.colorScheme.primary,
                  )
                }
                "installing" -> {
                  Text(
                    "Pending...",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
                else -> {
                  FilledTonalButton(
                    onClick = { statusMap[tool.id] = "installing" },
                    shape = RoundedCornerShape(12.dp),
                  ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add")
                  }
                }
              }
            }
            if (status == "installing") {
              Spacer(modifier = Modifier.height(10.dp))
              LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
          }
        }
      }
      item { Spacer(modifier = Modifier.height(12.dp)) }
    }
  }
}