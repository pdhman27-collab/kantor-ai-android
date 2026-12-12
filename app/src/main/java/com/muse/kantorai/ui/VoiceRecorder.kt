package com.muse.kantorai.ui

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File

/**
 * Perekam voice note di dalam aplikasi (MediaRecorder, AAC/MPEG-4).
 * Rekaman disimpan di cache aplikasi lalu diupload ke server file kantor
 * sebagai pesan suara. Izin RECORD_AUDIO diminta UI sebelum [start].
 */
class VoiceRecorder(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null

    val isRecording: Boolean
        get() = recorder != null

    /** Mulai merekam. Gagal bila MediaRecorder tidak bisa disiapkan. */
    fun start(): Boolean {
        if (recorder != null) return false
        return try {
            val dir = File(context.cacheDir, "voice-notes").apply { mkdirs() }
            val file = File(dir, "voice-${System.currentTimeMillis()}.m4a")
            val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            rec.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                // Bitrate rendah supaya voice note tetap kecil (server
                // menghapus file otomatis setelah 24 jam; hemat kuota).
                setAudioEncodingBitRate(64_000)
                setAudioSamplingRate(44_100)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            recorder = rec
            outputFile = file
            true
        } catch (_: Exception) {
            recorder?.release()
            recorder = null
            outputFile = null
            false
        }
    }

    /** Berhenti merekam dan kembalikan file audionya (null bila gagal). */
    fun stop(): File? {
        val rec = recorder ?: return null
        recorder = null
        return try {
            rec.stop()
            rec.release()
            outputFile?.takeIf { it.exists() && it.length() > 0 }
        } catch (_: Exception) {
            rec.release()
            outputFile?.delete()
            null
        } finally {
            outputFile = null
        }
    }

    /** Batalkan rekaman (berhenti + hapus file). */
    fun cancel() {
        val rec = recorder ?: return
        recorder = null
        try {
            rec.stop()
        } catch (_: Exception) {
            // Rekaman terlalu pendek / belum mulai — abaikan.
        }
        rec.release()
        outputFile?.delete()
        outputFile = null
    }
}
