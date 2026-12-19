package com.google.ai.edge.gallery.tools.runtime

internal object NativeSpawn {
  const val STILL_RUNNING = -1

  init {
    System.loadLibrary("pocketspawn")
  }

  external fun spawn(
    argv: Array<String>,
    env: Array<String>,
    cwd: String,
    outputPath: String,
    usePty: Boolean,
    ptyRows: Int,
    ptyColumns: Int,
  ): Int

  external fun waitFor(pid: Int, noHang: Boolean): Int

  external fun kill(pid: Int, signal: Int): Int
}