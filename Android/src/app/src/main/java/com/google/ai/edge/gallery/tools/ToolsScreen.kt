package com.google.ai.edge.gallery.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.ai.edge.gallery.tools.runtime.SandboxBundleInstaller
import com.google.ai.edge.gallery.tools.runtime.SandboxToolState
import com.google.ai.edge.gallery.ui.glass.FloatingGlassBar
import com.google.ai.edge.gallery.ui.glass.GlassPillButton
import com.google.ai.edge.gallery.ui.glass.GlassSurface
import com.google.ai.edge.gallery.ui.glass.GlassTokens
import com.google.ai.edge.gallery.ui.glass.GlassToolHeader
import kotlinx.coroutines.launch

private data class ToolStack(
  val id: String,
  val title: String,
  val subtitle: String,
)

private val TOOL_STACKS = listOf(
  ToolStack("web", "Web (JS / TS)", "Ubuntu runtime, Node.js and npm"),
  ToolStack("python", "Python", "python3, pip, venv, build tools"),
  ToolStack("android", "Android (Java / Kotlin)", "JDK 17, ARM64 SDK 36, Build Tools"),
  ToolStack("cpp", "C/C++", "gcc, g++, make, cmake, gdb"),
  ToolStack("php", "PHP", "php-cli, common extensions, Composer"),
)

@Composable
fun ToolsScreen(
  onBack: () -> Unit,
  onOpenTerminal: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val palette = GlassTokens.palette()
  var installed by remember { mutableStateOf(SandboxToolState.readInstalled(context)) }
  var installingId by remember { mutableStateOf<String?>(null) }
  var statusText by remember { mutableStateOf<String?>(null) }
  var progress by remember { mutableFloatStateOf(0f) }
  var rootfsReady by remember { mutableStateOf(SandboxToolState.ubuntuRootfsReady(context)) }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    topBar = {
      GlassToolHeader(
        title = "Tools",
        subtitle = if (rootfsReady) "Ubuntu runtime ready" else "On-device PRoot runtimes",
        onBackClick = onBack,
        modifier = Modifier.statusBarsPadding(),
      )
    },
    bottomBar = {
      FloatingGlassBar(
        modifier = Modifier
          .navigationBarsPadding()
          .padding(horizontal = 16.dp, vertical = 10.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        palette = palette,
      ) {
        Icon(
          Icons.Rounded.Terminal,
          contentDescription = null,
          tint = palette.ink,
          modifier = Modifier.padding(start = 6.dp),
        )
        Text(
          text = if (rootfsReady) "PRoot Shell Ready" else "Open Terminal Probe",
          style = MaterialTheme.typography.bodyMedium,
          color = palette.inkSoft,
          modifier = Modifier.weight(1f),
        )
        GlassPillButton(
          label = "Terminal",
          onClick = onOpenTerminal,
          accent = palette.accentSky,
        )
      }
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .padding(horizontal = 16.dp),
    ) {
      if (statusText != null) {
        Text(
          text = statusText.orEmpty(),
          style = MaterialTheme.typography.bodySmall,
          color = if (installingId != null) {
            palette.accentSky
          } else {
            MaterialTheme.colorScheme.error
          },
          modifier = Modifier.padding(top = 4.dp),
        )
        if (installingId != null) {
          Spacer(modifier = Modifier.height(6.dp))
          LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth(),
          )
        }
        Spacer(modifier = Modifier.height(10.dp))
      }
      LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 6.dp, bottom = 14.dp),
        modifier = Modifier.weight(1f),
      ) {
        items(TOOL_STACKS, key = { it.id }) { stack ->
          val isInstalled = (stack.id == "web" && rootfsReady) || (stack.id != "web" && stack.id in installed)
          val isInstalling = installingId == stack.id
          GlassSurface(
            modifier = Modifier.fillMaxWidth(),
            shape = CircleShape,
            elevation = 10.dp,
            palette = palette,
            borderWidth = 1.dp,
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                Icons.Rounded.Code,
                contentDescription = null,
                tint = palette.accentSky,
                modifier = Modifier.size(22.dp),
              )
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  stack.title,
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.SemiBold,
                  color = palette.ink,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                  stack.subtitle,
                  style = MaterialTheme.typography.bodySmall,
                  color = palette.inkSoft,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              Spacer(modifier = Modifier.width(8.dp))
              if (isInstalled) {
                Icon(
                  Icons.Rounded.CheckCircle,
                  contentDescription = "Installed",
                  tint = palette.accentSky,
                  modifier = Modifier.padding(end = 10.dp).size(24.dp),
                )
              } else {
                GlassPillButton(
                  label = if (isInstalling) "..." else "Add",
                  enabled = installingId == null,
                  accent = palette.accentSky,
                  leadingContent = {
                    Icon(
                      Icons.Rounded.Add,
                      contentDescription = null,
                      tint = Color.White,
                      modifier = Modifier.size(18.dp),
                    )
                  },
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
                )
              }
            }
          }
        }
      }
    }
  }
}
