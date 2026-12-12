package com.muse.kantorai.data

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.core.content.FileProvider
import com.muse.kantorai.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Klien server file kantor — layanan Python di VPS milik pengguna
 * (https://kantor.manstore.dpdns.org, lewat Cloudflare Tunnel).
 * Gratis, tanpa Google Cloud: Firebase Storage butuh paket Blaze
 * berbayar, jadi file kantor disimpan di VPS sendiri.
 *
 * Auth: token acak dari BuildConfig.KANTOR_FILE_TOKEN — token itu
 * ditulis CI dari GitHub secret ke local.properties (ada di .gitignore,
 * tidak pernah masuk repo) lalu diteruskan sebagai BuildConfig field.
 * Bila token kosong (build lokal tanpa local.properties), [isEnabled]
 * false dan fitur berbagi file nonaktif dengan rapi.
 *
 * Batas server: tiap file maks 25 MB, total kuota 2 GB, dan file
 * OTOMATIS TERHAPUS setelah 24 jam (kebijakan server — diterapkan
 * di VPS, bukan di aplikasi). UI wajib menampilkan batas ini.
 */
object KantorFileService {

    const val BASE_URL = "https://kantor.manstore.dpdns.org"
    const val MAX_FILE_BYTES = 25L * 1024L * 1024L
    const val QUOTA_BYTES = 2L * 1024L * 1024L * 1024L

    /** Token auth — TIDAK PERNAH ditampilkan di log/UI. */
    val token: String
        get() = BuildConfig.KANTOR_FILE_TOKEN

    /** True bila token tersedia (build CI) — fitur berbagi file aktif. */
    val isEnabled: Boolean
        get() = token.isNotBlank()

    /** URL download file (token lewat query — hanya untuk GET unduhan). */
    fun downloadUrl(fileId: String): String =
        "$BASE_URL/f/$fileId?t=" + URLEncoder.encode(token, "UTF-8")

    /** Jenis lampiran dari MIME atau nama file. */
    fun kindFor(mime: String?, name: String): FileKind {
        val m = (mime ?: "").lowercase()
        val ext = name.substringAfterLast('.', "").lowercase()
        return when {
            m.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "gif", "webp") ->
                FileKind.IMAGE
            m.startsWith("video/") || ext in setOf("mp4", "mov", "mkv", "webm") ->
                FileKind.VIDEO
            m.startsWith("audio/") || ext in setOf("mp3", "m4a", "ogg", "wav", "aac") ->
                FileKind.AUDIO
            else -> FileKind.FILE
        }
    }

    /** Format ukuran file yang ramah dibaca, mis. "2,4 MB". */
    fun formatSize(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return "%.1f KB".format(kb)
        val mb = kb / 1024.0
        if (mb < 1024) return "%.1f MB".format(mb)
        return "%.2f GB".format(mb / 1024.0)
    }

    private fun connection(path: String): HttpURLConnection {
        val conn = URL("$BASE_URL$path").openConnection() as HttpURLConnection
        conn.setRequestProperty("X-Kantor-Token", token)
        conn.connectTimeout = 30_000
        conn.readTimeout = 120_000
        return conn
    }

    /** Cek server hidup (tanpa token). Dipakai diagnostik, bukan wajib. */
    suspend fun checkHealth(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val conn = URL("$BASE_URL/health").openConnection() as HttpURLConnection
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            conn.responseCode == 200
        }.getOrDefault(false)
    }

    /**
     * Upload bytes mentah ke server. [onProgress] tidak dipakai server
     * (tanpa chunked) — upload dilakukan sekali jalan.
     * Balasan sukses: metadata file dari server.
     */
    suspend fun upload(
        bytes: ByteArray,
        name: String,
        mime: String
    ): Result<FileAttachment> = withContext(Dispatchers.IO) {
        if (!isEnabled) return@withContext Result.failure(
            IllegalStateException("Berbagi file tidak aktif di build ini.")
        )
        if (bytes.size > MAX_FILE_BYTES) return@withContext Result.failure(
            IllegalStateException("File terlalu besar (maks 25 MB).")
        )
        runCatching {
            val conn = connection("/upload")
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty(
                "X-Filename",
                URLEncoder.encode(name, "UTF-8")
            )
            conn.setRequestProperty("Content-Type", mime)
            conn.setFixedLengthStreamingMode(bytes.size)
            conn.outputStream.use { it.write(bytes) }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.readText().orEmpty()
            if (code !in 200..299) {
                val msg = runCatching { JSONObject(body).optString("error") }
                    .getOrDefault("")
                    .ifBlank { "Upload gagal (HTTP $code)." }
                throw IllegalStateException(msg)
            }
            val json = JSONObject(body)
            FileAttachment(
                id = json.getString("id"),
                name = json.getString("name"),
                mime = mime,
                size = json.getLong("size"),
                kind = kindFor(mime, name)
            )
        }
    }

    /** Daftar semua file kantor dari server. */
    suspend fun listFiles(): Result<List<KantorFile>> = withContext(Dispatchers.IO) {
        if (!isEnabled) return@withContext Result.success(emptyList())
        runCatching {
            val conn = connection("/list")
            conn.requestMethod = "GET"
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.readText().orEmpty()
            if (code !in 200..299) throw IllegalStateException("Gagal memuat daftar file.")
            val json = JSONObject(body)
            val arr = json.optJSONArray("files") ?: return@runCatching emptyList<KantorFile>()
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                KantorFile(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    size = o.getLong("size"),
                    created = o.optString("created", "")
                )
            }
        }
    }

    /** Hapus file di server (pemilik/pengirim). */
    suspend fun deleteFile(fileId: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (!isEnabled) return@withContext Result.failure(
            IllegalStateException("Berbagi file tidak aktif di build ini.")
        )
        runCatching {
            val conn = connection("/f/$fileId")
            conn.requestMethod = "DELETE"
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("Gagal menghapus file.")
        }
    }

    /**
     * Unduh file ke cache aplikasi (kantor-files/) dan kembalikan File-nya.
     * Dipakai untuk thumbnail, pemutar audio, dan "Buka".
     */
    suspend fun downloadToCache(
        context: Context,
        fileId: String,
        fileName: String
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "kantor-files").apply { mkdirs() }
            val safe = fileName.replace(Regex("[^A-Za-z0-9._\\- ]"), "_").take(100)
            val out = File(dir, "${fileId}_$safe")
            if (out.exists() && out.length() > 0) return@runCatching out
            val conn = connection("/f/$fileId")
            conn.requestMethod = "GET"
            if (conn.responseCode !in 200..299) {
                throw IllegalStateException("Gagal mengunduh file.")
            }
            conn.inputStream.use { input ->
                FileOutputStream(out).use { output -> input.copyTo(output) }
            }
            out
        }
    }

    /**
     * Unduh ke folder Download perangkat (pakai DownloadManager sistem,
     * dengan header token). Dipakai tombol "Unduh" di layar File.
     */
    fun downloadToDownloads(context: Context, file: KantorFile) {
        val request = DownloadManager.Request(Uri.parse(downloadUrl(file.id)))
            .addRequestHeader("X-Kantor-Token", token)
            .setTitle(file.name)
            .setNotificationVisibility(
                DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
            )
            .setDestinationInExternalPublicDir(
                Environment.DIRECTORY_DOWNLOADS, file.name
            )
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        dm.enqueue(request)
    }

    /** Buka file cache dengan aplikasi lain (FileProvider). */
    fun openFile(context: Context, file: File, mime: String) {
        val uri = FileProvider.getUriForFile(
            context, "com.muse.kantorai.fileprovider", file
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Buka ${file.name}")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }
}
