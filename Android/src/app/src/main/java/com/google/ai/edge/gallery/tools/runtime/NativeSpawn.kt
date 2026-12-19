package com.google.ai.edge.gallery.tools.runtime

internal object NativeSpawn {
  const val STILL_RUNNING = -2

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
  ): IntArray

  external fun waitFor(pid: Int, noHang: Boolean): Int

  external fun kill(pid: Int, signal: Int): Int
}