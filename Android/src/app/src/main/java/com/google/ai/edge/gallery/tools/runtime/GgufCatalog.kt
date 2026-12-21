package com.google.ai.edge.gallery.tools.runtime

import android.app.ActivityManager
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class GgufPreset(
  val id: String,
  val title: String,
  val minRamGb: Int,
  val sizeGb: Double,
  val sizeLabel: String,
  val codingNote: String,
  val filename: String,
  val downloadUrl: String,
)

object GgufCatalog {
  /** Best coding GGUF presets ordered for 8 GB RAM mobile devices. */
  val codingPresets: List<GgufPreset> = listOf(
    GgufPreset(
      id = "qwen3.5-4b",
      title = "Qwen3.5 4B (Top 8GB Coding Pick)",
      minRamGb = 6,
      sizeGb = 3.4,
      sizeLabel = "3.4 GB Â· 6GB+ RAM",
      codingNote = "Best all-round coding, tool calling & reasoning on 8 GB RAM.",
      filename = "Qwen3.5-4B-Q4_K_M.gguf",
      downloadUrl = "https://huggingface.co/unsloth/Qwen3.5-4B-GGUF/resolve/main/Qwen3.5-4B-Q4_K_M.gguf",
    ),
    GgufPreset(
      id = "qwen3-4b-2507",
      title = "Qwen3 4B Instruct (2507)",
      minRamGb = 4,
      sizeGb = 2.5,
      sizeLabel = "2.5 GB Â· 4GB+ RAM",
      codingNote = "Fast 4B coding & tool calling with zero thinking lag.",
      filename = "Qwen3-4B-Instruct-2507-Q4_K_M.gguf",
      downloadUrl = "https://huggingface.co/unsloth/Qwen3-4B-Instruct-2507-GGUF/resolve/main/Qwen3-4B-Instruct-2507-Q4_K_M.gguf",
    ),
    GgufPreset(
      id = "qwen2.5-coder-3b",
      title = "Qwen2.5 Coder 3B Instruct",
      minRamGb = 4,
      sizeGb = 2.0,
      sizeLabel = "2.0 GB Â· 4GB+ RAM",
      codingNote = "Dedicated lightweight coding model for fast local edits.",
      filename = "Qwen2.5-Coder-3B-Instruct-abliterated.Q4_K_M.gguf",
      downloadUrl = "https://huggingface.co/MaziyarPanahi/Qwen2.5-Coder-3B-Instruct-abliterated-GGUF/resolve/main/Qwen2.5-Coder-3B-Instruct-abliterated.Q4_K_M.gguf",
    ),
    GgufPreset(
      id = "qwen3-1.7b",
      title = "Qwen3 1.7B (Ultra-Fast)",
      minRamGb = 3,
      sizeGb = 1.1,
      sizeLabel = "1.1 GB Â· 3GB+ RAM",
      codingNote = "Fastest mobile CPU prefill for quick coding & shell steps.",
      filename = "Qwen3-1.7B-Q4_K_M.gguf",
      downloadUrl = "https://huggingface.co/unsloth/Qwen3-1.7B-GGUF/resolve/main/Qwen3-1.7B-Q4_K_M.gguf",
    ),
    GgufPreset(
      id = "phi-3.5-mini",
      title = "Phi-3.5 Mini 3.8B",
      minRamGb = 4,
      sizeGb = 2.2,
      sizeLabel = "2.2 GB Â· 4GB+ RAM",
      codingNote = "Lightweight coding and structured reasoning.",
      filename = "Phi-3.5-mini-instruct-Q4_K_M.gguf",
      downloadUrl = "https://huggingface.co/bartowski/Phi-3.5-mini-instruct-GGUF/resolve/main/Phi-3.5-mini-instruct-Q4_K_M.gguf",
    ),
    GgufPreset(
      id = "qwen3-8b",
      title = "Qwen3 8B",
      minRamGb = 8,
      sizeGb = 5.0,
      sizeLabel = "5.0 GB Â· 8GB+ RAM",
      codingNote = "High-accuracy coding; close background apps on 8 GB RAM.",
      filename = "Qwen3-8B-Q4_K_M.gguf",
      downloadUrl = "https://huggingface.co/Qwen/Qwen3-8B-GGUF/resolve/main/Qwen3-8B-Q4_K_M.gguf",
    ),
    GgufPreset(
      id = "qwen3.5-9b",
      title = "Qwen3.5 9B",
      minRamGb = 8,
      sizeGb = 5.7,
      sizeLabel = "5.7 GB Â· 8-12GB RAM",
      codingNote = "Flagship compact multi-file coder (tight fit on 8 GB RAM).",
      filename = "Qwen3.5-9B-Q4_K_M.gguf",
      downloadUrl = "https://huggingface.co/unsloth/Qwen3.5-9B-GGUF/resolve/main/Qwen3.5-9B-Q4_K_M.gguf",
    ),
  )

  fun getTotalRamGb(context: Context): Double {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val info = ActivityManager.MemoryInfo()
    am.getMemoryInfo(info)
    return info.totalMem / (1024.0 * 1024.0 * 1024.0)
  }

  fun compatibilityLabel(ramGb: Double, preset: GgufPreset): Pair<String, Long> = when {
    ramGb >= preset.minRamGb + 1.5 -> "Compatible" to 0xFF81C995L
    ramGb >= preset.minRamGb - 0.5 -> "Tight fit Â· Close apps" to 0xFFF59E0BL
    else -> "Needs ${preset.minRamGb + 2}GB+ RAM" to 0xFFEF4444L
  }

  fun importsDir(context: Context): File =
    File(context.getExternalFilesDir(null) ?: context.filesDir, "__imports").apply { mkdirs() }

  fun findLocalFile(context: Context, filename: String): File? {
    val candidates = listOfNotNull(
      context.getExternalFilesDir(null)?.let { File(it, "__imports/$filename") },
      context.getExternalFilesDir(null)?.let { File(it, "imports/$filename") },
      File(context.filesDir, "__imports/$filename"),
      File(context.filesDir, "imports/$filename"),
    )
    return candidates.firstOrNull { it.isFile && it.length() > 1024L * 1024L }
  }

  private fun readUrlText(url: String, timeoutMs: Int = 12000): String {
    val conn = (URL(url).openConnection() as HttpURLConnection).apply {
      connectTimeout = timeoutMs
      readTimeout = timeoutMs
      setRequestProperty("Accept", "application/json")
    }
    try {
      if (conn.responseCode !in 200..299) error("HTTP ${conn.responseCode}")
      return conn.inputStream.bufferedReader().use { it.readText() }
    } finally {
      conn.disconnect()
    }
  }

  suspend fun searchHuggingFaceGguf(query: String): List<GgufPreset> = withContext(Dispatchers.IO) {
    val q = URLEncoder.encode(query.ifBlank { "Qwen2.5 Coder GGUF" }, "UTF-8")
    val api = "https://huggingface.co/api/models?search=$q&filter=gguf&sort=downloads&direction=-1&limit=10"
    val arr = JSONArray(readUrlText(api))
    val out = mutableListOf<GgufPreset>()
    for (i in 0 until arr.length()) {
      val obj = arr.getJSONObject(i)
      val repo = obj.optString("id")
      val downloads = obj.optInt("downloads", 0)
      if (repo.isBlank()) continue
      runCatching {
        val info = JSONObject(readUrlText("https://huggingface.co/api/models/$repo?blobs=true", 10000))
        val siblings = info.optJSONArray("siblings") ?: return@runCatching
        var pickName = ""
        var pickSize = 0L
        for (j in 0 until siblings.length()) {
          val sib = siblings.getJSONObject(j)
          val fn = sib.optString("rfilename")
          if (fn.endsWith(".gguf", true)) {
            val sz = sib.optLong("size", 0L)
            if (pickName.isEmpty() || fn.contains("Q4_K_M", true)) {
              pickName = fn
              pickSize = sz
              if (fn.contains("Q4_K_M", true)) break
            }
          }
        }
        if (pickName.isEmpty()) return@runCatching
        val gb = if (pickSize > 0) pickSize / (1024.0 * 1024.0 * 1024.0) else 3.5
        val minRam = when { gb >= 5.0 -> 8; gb >= 3.0 -> 6; else -> 4 }
        val shortFile = pickName.substringAfterLast("/")
        out += GgufPreset(
          id = repo,
          title = repo.substringAfter("/"),
          minRamGb = minRam,
          sizeGb = gb,
          sizeLabel = String.format("%.2f GB Â· %dGB+ RAM", gb, minRam),
          codingNote = "Hugging Face Â· %,d downloads Â· %s".format(downloads, repo),
          filename = shortFile,
          downloadUrl = "https://huggingface.co/$repo/resolve/main/$pickName",
        )
      }
    }
    out
  }

  suspend fun downloadModel(
    context: Context,
    preset: GgufPreset,
    onProgress: (Int) -> Unit,
  ): File = withContext(Dispatchers.IO) {
    val destDir = importsDir(context)
    val dest = File(destDir, preset.filename)
    val tmp = File(destDir, "${preset.filename}.part")
    var lastErr: Throwable? = null
    val urls = listOf(
      preset.downloadUrl,
      preset.downloadUrl.replace("https://huggingface.co/", "https://hf-mirror.com/"),
    )
    for (u in urls) {
      val res = runCatching { downloadWithResume(u, dest, tmp, onProgress) }
      if (res.isSuccess) return@withContext res.getOrThrow()
      lastErr = res.exceptionOrNull()
      tmp.delete()
    }
    throw (lastErr ?: IllegalStateException("Download failed from all mirrors"))
  }

  private fun downloadWithResume(
    url: String,
    dest: File,
    tmp: File,
    onProgress: (Int) -> Unit,
  ): File {
    val existing = if (tmp.exists()) tmp.length() else 0L
    val conn = (URL(url).openConnection() as HttpURLConnection).apply {
      instanceFollowRedirects = true
      connectTimeout = 15000
      readTimeout = 30000
      setRequestProperty("Accept-Encoding", "identity")
      if (existing > 0) setRequestProperty("Range", "bytes=$existing-")
    }
    try {
      val code = conn.responseCode
      val append = code == 206 && existing > 0
      if (code !in 200..299) error("HTTP $code")
      val contentLen = conn.contentLengthLong
      val total = if (append && contentLen > 0) existing + contentLen else contentLen
      var copied = if (append) existing else 0L
      conn.inputStream.use { input ->
        FileOutputStream(tmp, append).buffered(1024 * 1024).use { output ->
          val buf = ByteArray(1024 * 1024)
          while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            output.write(buf, 0, n)
            copied += n
            if (total > 0) onProgress(((copied * 100) / total).toInt().coerceIn(0, 100))
          }
        }
      }
      if (dest.exists()) dest.delete()
      tmp.renameTo(dest)
      onProgress(100)
      return dest
    } finally {
      conn.disconnect()
    }
  }
}