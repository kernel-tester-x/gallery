package com.google.ai.edge.gallery.tools.runtime

import android.content.Context
import android.system.Os
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.zstandard.ZstdCompressorInputStream

internal data class ToolBundleSpec(
  val id: String,
  val label: String,
  val fileName: String,
  val sha256: String,
  val sizeBytes: Long,
)

internal data class InstallStatus(
  val message: String,
  val fraction: Float,
)

internal object SandboxBundleInstaller {
  private const val BASE_URL =
    "https://github.com/techjarves/Mobile-Harness/releases/download/runtime-2026.09.4"

  val CORE_BUNDLE = ToolBundleSpec(
    id = "web",
    label = "Ubuntu + Web",
    fileName = "pocketdev-core-arm64-2026.09.5.tar.zst",
    sha256 = "df0cf7251c74f82d424231e3804114a4ca66b16130eea9abab11e220dc7ac012",
    sizeBytes = 72_185_773L,
  )

  val BUNDLES = mapOf(
    "web" to CORE_BUNDLE,
    "python" to ToolBundleSpec(
      id = "python",
      label = "Python",
      fileName = "pocketdev-python-arm64-2026.09.2.tar.zst",
      sha256 = "6b3f56f7743fec142bc045db3ea561ee83fe89af87c2799165ef60351164ef85",
      sizeBytes = 55_419_626L,
    ),
    "android" to ToolBundleSpec(
      id = "android",
      label = "Android",
      fileName = "pocketdev-android-arm64-2026.09.1.tar.zst",
      sha256 = "01bea058ebcb17416d1eb08c0211b3782da3228eb3c8348eb3719f2d61dd3ec6",
      sizeBytes = 569_652_007L,
    ),
  )

  fun ensureRootfsLinks(rootfs: File) {
    val links = mapOf("bin" to "usr/bin", "lib" to "usr/lib", "sbin" to "usr/sbin")
    for ((name, target) in links) {
      val link = File(rootfs, name)
      val isSymlink = java.nio.file.Files.isSymbolicLink(link.toPath())
      if (!isSymlink && !link.exists()) {
        runCatching { Os.symlink(target, link.absolutePath) }
      }
    }
    runCatching {
      val resolv = File(rootfs, "etc/resolv.conf")
      if (java.nio.file.Files.isSymbolicLink(resolv.toPath()) || !resolv.exists() || resolv.length() == 0L) {
        resolv.parentFile?.mkdirs()
        resolv.delete()
        resolv.writeText("nameserver 8.8.8.8\nnameserver 1.1.1.1\n")
      }
    }
  }

  fun rootfsDir(context: Context): File = File(context.filesDir, "runtime/ubuntu")

  suspend fun installStack(
    context: Context,
    id: String,
    onProgress: suspend (InstallStatus) -> Unit,
  ): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
      val rootfs = rootfsDir(context).apply { mkdirs() }
      val downloads = File(context.cacheDir, "runtime_dl").apply { mkdirs() }

      if (!SandboxToolState.ubuntuRootfsReady(context)) {
        downloadAndExtract(CORE_BUNDLE, downloads, rootfs, onProgress)
      }

      val bundle = BUNDLES[id]
      if (bundle != null && id != "web") {
        downloadAndExtract(bundle, downloads, rootfs, onProgress)
      } else if (id == "cpp" || id == "php") {
        onProgress(InstallStatus("Installing $id packages...", 0.5f))
        val pkgs = if (id == "cpp") "gcc g++ make cmake gdb" else "php-cli php-xml php-curl php-mbstring php-zip composer"
        val nativeDir = File(context.applicationInfo.nativeLibraryDir)
        val proot = File(nativeDir, "libproot.so")
        val (exit, out) = SandboxRuntime.runCommand(
          context = context,
          argv = arrayOf(
            proot.absolutePath,
            "--link2symlink",
            "-0",
            "-r", rootfs.absolutePath,
            "-b", "/dev",
            "-b", "/proc",
            "-b", "/sys",
            "-w", "/root",
            "/usr/bin/env",
            "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin", "HOME=/root", "LANG=C.UTF-8", "TERM=xterm-256color", "GLIBC_TUNABLES=glibc.pthread.rseq=0",
            "DEBIAN_FRONTEND=noninteractive",
            "/bin/sh", "-c",
            "apt-get -o DPkg::Lock::Timeout=120 -f install -y && apt-get -o DPkg::Lock::Timeout=120 update && apt-get -o DPkg::Lock::Timeout=120 install -y --no-install-recommends $pkgs",
          ),
          extraEnv = arrayOf(
            "PROOT_LOADER=${File(nativeDir, "libprootloader.so").absolutePath}",
            "PROOT_TMP_DIR=${File(context.cacheDir, "proot-tmp").apply { mkdirs() }.absolutePath}",
            "PROOT_NO_SECCOMP=1",
            "LD_LIBRARY_PATH=${nativeDir.absolutePath}",
          ),
        )
        check(exit == 0) { "apt-get failed ($exit): $out" }
      }

      SandboxToolState.markInstalled(context, id)
      onProgress(InstallStatus("Installed", 1f))
    }
  }

  private suspend fun downloadAndExtract(
    bundle: ToolBundleSpec,
    downloads: File,
    rootfs: File,
    onProgress: suspend (InstallStatus) -> Unit,
  ) {
    val archive = File(downloads, bundle.fileName)
    onProgress(InstallStatus("Downloading ${bundle.label}...", 0.05f))

    val conn = (URL("$BASE_URL/${bundle.fileName}").openConnection() as HttpURLConnection).apply {
      instanceFollowRedirects = true
      connectTimeout = 15_000
      readTimeout = 60_000
    }
    check(conn.responseCode in 200..299) {
      "Download failed (${conn.responseCode}) for ${bundle.label}"
    }

    val digest = MessageDigest.getInstance("SHA-256")
    var total = 0L
    conn.inputStream.use { input ->
      FileOutputStream(archive).use { output ->
        val buf = ByteArray(64 * 1024)
        while (true) {
          val n = input.read(buf)
          if (n <= 0) break
          output.write(buf, 0, n)
          digest.update(buf, 0, n)
          total += n
          val frac = (total.toFloat() / bundle.sizeBytes.coerceAtLeast(1L)).coerceIn(0f, 1f)
          onProgress(
            InstallStatus(
              "Downloading ${bundle.label} (${total / (1024 * 1024)} / ${bundle.sizeBytes / (1024 * 1024)} MB)",
              frac * 0.7f,
            )
          )
        }
      }
    }
    conn.disconnect()

    val sha = digest.digest().joinToString("") { "%02x".format(it) }
    if (sha != bundle.sha256) {
      archive.delete()
      error("SHA-256 mismatch for ${bundle.label}")
    }

    onProgress(InstallStatus("Extracting ${bundle.label}...", 0.75f))
    extractTarZst(archive, rootfs)
    if (!File(rootfs, "usr/bin/env").exists()) {
      val nested = rootfs.listFiles()?.firstOrNull { it.isDirectory && File(it, "usr/bin/env").exists() }
      if (nested != null) {
        nested.listFiles()?.forEach { child ->
          val target = File(rootfs, child.name)
          if (!target.exists()) child.renameTo(target)
        }
        nested.deleteRecursively()
      }
    }
    ensureRootfsLinks(rootfs)
    File(rootfs, ".gallery-rootfs-v2").writeText("2")
    archive.delete()
  }

  private fun extractTarZst(archive: File, dest: File) {
    val rootCanonical = dest.canonicalPath
    BufferedInputStream(archive.inputStream()).use { raw ->
      ZstdCompressorInputStream(raw).use { zstd ->
        TarArchiveInputStream(zstd).use { tar ->
          while (true) {
            val entry = tar.nextEntry ?: break
            val clean = entry.name.removePrefix("./")
            if (clean.isEmpty() || clean.startsWith("._") || clean.contains("/._")) continue
            val outFile = File(dest, clean)
            if (!outFile.canonicalPath.startsWith(rootCanonical)) continue
            when {
              entry.isDirectory -> outFile.mkdirs()
              entry.isLink -> {
                outFile.parentFile?.mkdirs()
                val src = File(dest, entry.linkName.removePrefix("./"))
                if (src.isFile) {
                  outFile.delete()
                  src.copyTo(outFile, overwrite = true)
                  if (src.canExecute()) outFile.setExecutable(true, false)
                }
              }
              entry.isSymbolicLink -> {
                outFile.parentFile?.mkdirs()
                outFile.delete()
                runCatching { Os.symlink(entry.linkName, outFile.absolutePath) }
              }
              else -> {
                outFile.parentFile?.mkdirs()
                FileOutputStream(outFile).use { out -> tar.copyTo(out) }
                if ((entry.mode and 0b001001001) != 0) {
                  outFile.setExecutable(true, false)
                }
              }
            }
          }
        }
      }
    }
  }
}