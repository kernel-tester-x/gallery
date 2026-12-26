package com.google.ai.edge.gallery.tools

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.google.ai.edge.gallery.tools.runtime.SandboxRuntime
import com.google.ai.edge.gallery.tools.rust.RustEngineBridge
import com.google.ai.edge.gallery.ui.glass.Feel
import com.google.ai.edge.gallery.ui.glass.FloatingGlassBar
import com.google.ai.edge.gallery.ui.glass.GlassCircle
import com.google.ai.edge.gallery.ui.glass.GlassSurface
import com.google.ai.edge.gallery.ui.glass.GlassTokens
import com.google.ai.edge.gallery.ui.glass.GlassToolHeader
import com.google.ai.edge.gallery.ui.glass.RoundedRectangle
import com.google.ai.edge.gallery.ui.glass.rememberFeel
import com.google.ai.edge.gallery.ui.glass.typingLayer
import com.google.ai.edge.gallery.ui.theme.ClearType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ToolsTerminalScreen(onBack: () -> Unit) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val palette = GlassTokens.palette()
  val feel = rememberFeel()
  val scrollState = rememberScrollState()
  val clipboard = remember(context) {
    context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
  }
  var logText by remember { mutableStateOf("Running sandbox runtime check...\n") }
  var commandInput by remember { mutableStateOf("") }
  var running by remember { mutableStateOf(false) }
  var copyNotice by remember { mutableStateOf<String?>(null) }

  fun flashNotice(msg: String) {
    copyNotice = msg
    scope.launch {
      delay(1400)
      if (copyNotice == msg) copyNotice = null
    }
  }

  fun copyLog() {
    clipboard?.setPrimaryClip(ClipData.newPlainText("Terminal output", logText))
    feel(Feel.Confirm)
    flashNotice("Copied output")
  }

  fun pasteCommand() {
    val clip = clipboard?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
    if (!clip.isNullOrEmpty()) {
      commandInput += clip
      feel(Feel.Tap)
    } else {
      feel(Feel.Reject)
      flashNotice("Clipboard empty")
    }
  }

  fun runProbe() {
    if (running) return
    running = true
    scope.launch {
      val report = withContext(Dispatchers.IO) {
        val r = SandboxRuntime.probe(context)
        val rustStatus = if (RustEngineBridge.isNativeLoaded) {
          "LOADED (libgallery_engine.so v${RustEngineBridge.engineVersion()})"
        } else {
          "KOTLIN FALLBACK"
        }
        buildString {
          appendLine("=== Sandbox Runtime Probe ===")
          appendLine("arm64Supported: ${r.arm64Supported}")
          appendLine("targetSdk: ${r.targetSdk}")
          appendLine("rustEngine: $rustStatus")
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
    containerColor = Color.Transparent,
    topBar = {
      GlassToolHeader(
        title = "Terminal",
        subtitle = copyNotice ?: if (running) "Running..." else "PRoot shell · selectable",
        onBackClick = onBack,
        trailingExtraContent = {
          GlassCircle(onClick = { copyLog() }, size = 40.dp, label = "Copy output") {
            Icon(
              Icons.Rounded.ContentCopy,
              contentDescription = "Copy output",
              tint = palette.ink,
              modifier = Modifier.size(18.dp),
            )
          }
        },
        trailingActionLabel = if (running) "Stop" else "Re-check",
        onTrailingActionClick = {
          if (running) SandboxRuntime.interruptActive() else runProbe()
        },
        modifier = Modifier.statusBarsPadding(),
      )
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .navigationBarsPadding()
        .imePadding()
        .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
      GlassSurface(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        shape = RoundedRectangle(24.dp),
        elevation = 8.dp,
        palette = palette,
      ) {
        SelectionContainer {
          Text(
            text = logText,
            fontFamily = FontFamily.Monospace,
            color = palette.ink,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier
              .fillMaxSize()
              .verticalScroll(scrollState)
              .padding(14.dp),
          )
        }
      }
      Spacer(modifier = Modifier.height(10.dp))
      FloatingGlassBar(
        contentPadding = PaddingValues(start = 8.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        palette = palette,
      ) {
        GlassCircle(onClick = { pasteCommand() }, size = 40.dp, label = "Paste") {
          Icon(
            Icons.Rounded.ContentPaste,
            contentDescription = "Paste command",
            tint = palette.ink,
            modifier = Modifier.size(18.dp),
          )
        }
        BasicTextField(
          value = commandInput,
          onValueChange = { commandInput = it },
          modifier = Modifier.weight(1f).typingLayer(),
          singleLine = true,
          textStyle = TextStyle(
            color = palette.ink,
            fontFamily = FontFamily.Monospace,
          ),
          cursorBrush = SolidColor(palette.accentSky),
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
          keyboardActions = KeyboardActions(onSend = { submitCommand() }),
          decorationBox = { innerTextField ->
            if (commandInput.isEmpty()) {
              Text(
                text = "Run shell command...",
                style = ClearType.Body,
                color = palette.inkSoft,
              )
            }
            innerTextField()
          },
        )
        Spacer(modifier = Modifier.width(2.dp))
        GlassCircle(
          onClick = {
            if (!running && commandInput.isNotBlank()) submitCommand()
          },
          size = 40.dp,
          tint = if (!running && commandInput.isNotBlank()) palette.accentSky else Color.Unspecified,
          label = "Run",
        ) {
          Icon(
            Icons.AutoMirrored.Rounded.Send,
            contentDescription = "Run",
            tint = if (!running && commandInput.isNotBlank()) Color.White else palette.inkSoft,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  }
}
