package com.google.ai.edge.gallery.tools.runtime

import android.content.Context
import java.io.File
import org.json.JSONArray

object SandboxToolState {
  private fun stateFile(context: Context): File = File(context.filesDir, "tools_state.json")

  fun readInstalled(context: Context): Set<String> {
    val file = stateFile(context)
    if (!file.exists() || !File(context.filesDir, "runtime/ubuntu/.gallery-rootfs-v2").exists()) return setOf("web")
    return runCatching {
      val arr = JSONArray(file.readText(Charsets.UTF_8))
      buildSet {
        add("web")
        for (i in 0 until arr.length()) add(arr.getString(i))
      }
    }.getOrDefault(setOf("web"))
  }

  fun markInstalled(context: Context, id: String) {
    val updated = readInstalled(context) + id
    val arr = JSONArray()
    updated.sorted().forEach { arr.put(it) }
    stateFile(context).writeText(arr.toString(), Charsets.UTF_8)
  }

  fun ubuntuRootfsReady(context: Context): Boolean =
    File(context.filesDir, "runtime/ubuntu/usr/bin/bash").exists() &&
      File(context.filesDir, "runtime/ubuntu/.gallery-rootfs-v2").exists()
}