package com.google.ai.edge.gallery.tools.agent

import android.content.Context
import com.google.ai.edge.gallery.tools.runtime.SandboxRuntime
import java.io.File
import org.json.JSONObject

data class SandboxToolCall(
  val tool: String,
  val args: JSONObject,
)

object SandboxToolLayer {
  fun workspaceDir(context: Context): File =
    File(context.filesDir, "sandbox_workspace").apply { mkdirs() }

  private fun safeResolve(context: Context, relativePath: String): File {
    val root = workspaceDir(context).canonicalFile
    val target = File(root, relativePath.trimStart('/')).canonicalFile
    require(target.path == root.path || target.path.startsWith(root.path + File.separator)) {
      "Blocked path outside sandbox: $relativePath"
    }
    return target
  }

  fun execute(context: Context, call: SandboxToolCall): Result<String> {
    return runCatching {
      when (call.tool) {
        "write_file" -> {
          val file = safeResolve(context, call.args.getString("path"))
          file.parentFile?.mkdirs()
          file.writeText(call.args.getString("content"), Charsets.UTF_8)
          "Wrote ${file.relativeTo(workspaceDir(context)).path} (${file.length()} bytes)"
        }
        "read_file" -> {
          val file = safeResolve(context, call.args.getString("path"))
          require(file.exists() && file.isFile) { "File not found: ${call.args.getString("path")}" }
          file.readText(Charsets.UTF_8)
        }
        "list_files" -> {
          val dir = safeResolve(context, call.args.optString("path", ""))
          val items = dir.listFiles()?.sortedBy { it.name }?.map {
            if (it.isDirectory) "${it.name}/" else it.name
          }.orEmpty()
          if (items.isEmpty()) "(empty)" else items.joinToString("\n")
        }
        "run_command" -> {
          val cmd = call.args.getString("command")
          val root = workspaceDir(context).absolutePath
          val (exit, out) = SandboxRuntime.runShell(context, "cd \"$root\" && $cmd")
          "[exit=$exit]\n$out"
        }
        else -> error("Unknown sandbox tool: ${call.tool}")
      }
    }
  }

  fun parseToolCallFallback(modelOutput: String): SandboxToolCall? {
    val start = modelOutput.indexOf('{')
    val end = modelOutput.lastIndexOf('}')
    if (start < 0 || end <= start) return null
    return try {
      val obj = JSONObject(modelOutput.substring(start, end + 1))
      val name = obj.optString("tool").takeIf { it.isNotBlank() } ?: return null
      val args = obj.optJSONObject("args") ?: JSONObject()
      SandboxToolCall(tool = name, args = args)
    } catch (_: Throwable) {
      null
    }
  }
}