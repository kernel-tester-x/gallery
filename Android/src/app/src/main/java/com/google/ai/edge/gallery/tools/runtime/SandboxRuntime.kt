package com.google.ai.edge.gallery.tools.runtime

import android.content.Context
import android.os.Build
import android.os.ParcelFileDescriptor
import java.io.File

internal data class SandboxProbeResult(
  val arm64Supported: Boolean,
  val targetSdk: Int,
  val nativeDir: String,
  val binaries: Map<String, Boolean>,
  val prootExitCode: Int?,
  val prootOutput: String,
  val llamaExitCode: Int?,
  val llamaOutput: String,
)

internal object SandboxRuntime {
  private val REQUIRED_LIBS = listOf(
    "libpocketspawn.so",
    "libproot.so",
    "libprootloader.so",
    "libtalloc.so",
    "libandroid-shmem.so",
    "libllama_server.so",
  )

  @Volatile private var activeShellPid: Int = -1

  private fun prootTmp(context: Context): String =
    File(context.cacheDir, "proot-tmp").apply { mkdirs() }.absolutePath

  fun interruptActive() {
    val pid = activeShellPid
    if (pid > 0) {
      runCatching { NativeSpawn.kill(pid, 2) }
    }
  }

  fun probe(context: Context): SandboxProbeResult {
    val arm64 = supportsArm64Runtime(Build.SUPPORTED_ABIS, System.getProperty("os.arch"))
    val nativeDir = File(context.applicationInfo.nativeLibraryDir)
    val binaries = REQUIRED_LIBS.associateWith {
      File(nativeDir, it).let { f -> f.exists() && f.canExecute() }
    }
    val prootFile = File(nativeDir, "libproot.so")
    val (prootExit, prootOut) =
      if (arm64 && prootFile.exists()) {
        runCommand(
          context = context,
          argv = arrayOf(prootFile.absolutePath, "--version"),
          extraEnv = arrayOf(
            "PROOT_LOADER=${File(nativeDir, "libprootloader.so").absolutePath}",
            "PROOT_TMP_DIR=${prootTmp(context)}",
            "PROOT_NO_SECCOMP=1",
            "LD_LIBRARY_PATH=${nativeDir.absolutePath}",
          ),
        )
      } else {
        null to "Skipped: arm64=$arm64, libproot.so exists=${prootFile.exists()}"
      }

    val llamaFile = File(nativeDir, "libllama_server.so")
    val (llamaExit, llamaOut) =
      if (arm64 && llamaFile.exists()) {
        runCommand(
          context = context,
          argv = arrayOf(llamaFile.absolutePath, "--version"),
          extraEnv = arrayOf("LD_LIBRARY_PATH=${nativeDir.absolutePath}"),
        )
      } else {
        null to "Skipped: arm64=$arm64, libllama_server.so exists=${llamaFile.exists()}"
      }

    return SandboxProbeResult(
      arm64Supported = arm64,
      targetSdk = context.applicationInfo.targetSdkVersion,
      nativeDir = nativeDir.absolutePath,
      binaries = binaries,
      prootExitCode = prootExit,
      prootOutput = prootOut,
      llamaExitCode = llamaExit,
      llamaOutput = llamaOut,
    )
  }

  fun runShell(context: Context, command: String): Pair<Int, String> {
    if (SandboxToolState.ubuntuRootfsReady(context)) {
      val nativeDir = File(context.applicationInfo.nativeLibraryDir)
      val proot = File(nativeDir, "libproot.so")
      val rootfs = SandboxBundleInstaller.rootfsDir(context)
      SandboxBundleInstaller.ensureRootfsLinks(rootfs)
      val workspace = File(context.filesDir, "sandbox_workspace").apply { mkdirs() }
      if (proot.exists() && rootfs.exists() && !command.trimStart().startsWith("!host ")) {
        val envBin = File(rootfs, "usr/bin/env")
        val shBin = File(rootfs, "usr/bin/sh").takeIf { it.exists() } ?: File(rootfs, "bin/sh")
        if (!envBin.exists() || !shBin.exists()) {
          val listing = rootfs.listFiles()?.joinToString(", ") { it.name + if (it.isDirectory) "/" else "" } ?: "(empty)"
          return 127 to "Ubuntu rootfs is incomplete (missing usr/bin/env or sh).\nrootfs contents: $listing\nTap Add on Web in Tools again to re-extract."
        }
        val tmp = prootTmp(context)
        return runCommand(
          context = context,
          argv = arrayOf(
            proot.absolutePath,
            "--link2symlink",
            "-0",
            "-r", rootfs.absolutePath,
            "-b", "/dev",
            "-b", "/proc",
            "-b", "/sys",
            "-b", "${workspace.absolutePath}:/workspace",
            "-w", "/workspace",
            "/usr/bin/env",
            "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin",
            "HOME=/root",
            "LANG=C.UTF-8",
            "TERM=xterm-256color",
            "GLIBC_TUNABLES=glibc.pthread.rseq=0",
            "/bin/sh", "-c",
            command,
          ),
          extraEnv = arrayOf(
            "PROOT_LOADER=${File(nativeDir, "libprootloader.so").absolutePath}",
            "PROOT_TMP_DIR=$tmp",
            "TMPDIR=$tmp",
            "PROOT_NO_SECCOMP=1",
            "LD_LIBRARY_PATH=${nativeDir.absolutePath}",
          ),
        )
      }
    }
    val (code, out) = runCommand(
      context = context,
      argv = arrayOf("/system/bin/sh", "-c", command.trimStart().removePrefix("!host ")),
    )
    if (code == 127) {
      return Pair(code, out + "\n[Ubuntu is not installed yet. Open Tools, tap Add on Web, wait for Installed, then try again.]")
    }
    return Pair(code, out)
  }

  internal fun runCommand(
    context: Context,
    argv: Array<String>,
    extraEnv: Array<String> = emptyArray(),
  ): Pair<Int, String> {
    val outFile = File(context.cacheDir, "sandbox_out_${System.nanoTime()}.log")
    return try {
      val env = arrayOf(
        "HOME=${context.filesDir.absolutePath}",
        "TMPDIR=${context.cacheDir.absolutePath}",
        "PATH=/system/bin:/system/xbin",
      ) + extraEnv
      val spawned = NativeSpawn.spawn(
        argv = argv,
        env = env,
        cwd = context.filesDir.absolutePath,
        outputPath = outFile.absolutePath,
        usePty = false,
        ptyRows = 24,
        ptyColumns = 80,
      )
      if (spawned.size < 3 || spawned[0] <= 0) {
        return -1 to "NativeSpawn.spawn failed: ${spawned.joinToString()}"
      }
      val pid = spawned[0]
      activeShellPid = pid
      runCatching { ParcelFileDescriptor.adoptFd(spawned[1]).close() }
      if (spawned[2] >= 0) {
        runCatching { ParcelFileDescriptor.adoptFd(spawned[2]).close() }
      }
      val exit = NativeSpawn.waitFor(pid, false)
      val text = if (outFile.exists()) outFile.readText(Charsets.UTF_8).trim() else ""
      exit to text.ifEmpty { "(no output)" }
    } catch (t: Throwable) {
      -1 to "${t.javaClass.simpleName}: ${t.message}"
    } finally {
      activeShellPid = -1
      outFile.delete()
    }
  }
}