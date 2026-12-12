package com.muse.kantorai.ui.screens

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.muse.kantorai.data.FileAttachment
import com.muse.kantorai.data.FileKind
import com.muse.kantorai.data.KantorFile
import com.muse.kantorai.data.KantorFileService
import com.muse.kantorai.ui.theme.Gold
import com.muse.kantorai.ui.theme.GoldLight
import com.muse.kantorai.ui.theme.OnDark
import com.muse.kantorai.ui.theme.OnDarkMuted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Tampilan lampiran file di dalam gelembung chat.
 * Gambar → thumbnail (diunduh ke cache, didekode diperkecil).
 * Audio/voice note → tombol putar (MediaPlayer, file cache lokal).
 * Video/file lain → kartu nama + ukuran + tombol Buka/Unduh.
 * File di server otomatis terhapus setelah 24 jam — pesan yang
 * lampirannya sudah tidak ada di server menampilkan keterangan itu.
 */
@Composable
fun AttachmentContent(attachment: FileAttachment) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    when (attachment.kind) {
        FileKind.IMAGE -> {
            val bitmap = rememberThumbnailBitmap(attachment)
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = attachment.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            scope.launch {
                                openAttachmentFile(context, attachment)
                            }
                        }
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = Gold,
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Memuat gambar…",
                        style = MaterialTheme.typography.bodySmall,
                        color = OnDarkMuted
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "${attachment.name} • ${KantorFileService.formatSize(attachment.size)}",
                style = MaterialTheme.typography.bodySmall,
                color = OnDarkMuted
            )
        }
        FileKind.AUDIO, FileKind.VOICE -> {
            AudioPlayRow(attachment)
        }
        FileKind.VIDEO, FileKind.FILE -> {
            FileCardRow(attachment)
        }
    }
}

/** Cache thumbnail di memori supaya tidak unduh ulang tiap recompose. */
private object ThumbnailCache {
    private val cache = LinkedHashMap<String, ImageBitmap>(16, 0.75f, true)
    fun get(id: String): ImageBitmap? = synchronized(cache) { cache[id] }
    fun put(id: String, bitmap: ImageBitmap) {
        synchronized(cache) {
            cache[id] = bitmap
            while (cache.size > 20) {
                val first = cache.keys.firstOrNull() ?: break
                cache.remove(first)
            }
        }
    }
}

@Composable
private fun rememberThumbnailBitmap(attachment: FileAttachment): ImageBitmap? {
    val context = LocalContext.current
    var bitmap by remember(attachment.id) {
        mutableStateOf(ThumbnailCache.get(attachment.id))
    }
    LaunchedEffect(attachment.id) {
        if (bitmap != null) return@LaunchedEffect
        val file = KantorFileService.downloadToCache(
            context, attachment.id, attachment.name
        ).getOrNull() ?: return@LaunchedEffect
        val decoded = withContext(Dispatchers.IO) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            var sample = 1
            while (bounds.outWidth / sample > 1024 || bounds.outHeight / sample > 1024) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        } ?: return@LaunchedEffect
        val imageBitmap = decoded.asImageBitmap()
        ThumbnailCache.put(attachment.id, imageBitmap)
        bitmap = imageBitmap
    }
    return bitmap
}

/** Baris pemutar audio/voice note: unduh ke cache lalu putar lokal. */
@Composable
private fun AudioPlayRow(attachment: FileAttachment) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember(attachment.id) { mutableStateOf("siap") } // siap | unduh | putar | jeda
    val player = remember { MediaPlayer() }
    DisposableEffect(attachment.id) {
        player.setOnCompletionListener {
            state = "siap"
            runCatching { player.reset() }
        }
        onDispose {
            runCatching { player.stop() }
            player.release()
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        FilledIconButton(
            onClick = {
                scope.launch {
                    when (state) {
                        "putar" -> {
                            player.pause()
                            state = "jeda"
                        }
                        "jeda" -> {
                            player.start()
                            state = "putar"
                        }
                        else -> {
                            state = "unduh"
                            val file = KantorFileService.downloadToCache(
                                context, attachment.id, attachment.name
                            ).getOrNull()
                            if (file == null) {
                                state = "siap"
                                Toast.makeText(
                                    context,
                                    "File tidak ditemukan di server (mungkin sudah terhapus setelah 24 jam).",
                                    Toast.LENGTH_LONG
                                ).show()
                                return@launch
                            }
                            runCatching {
                                player.reset()
                                player.setDataSource(file.absolutePath)
                                player.prepare()
                                player.start()
                                state = "putar"
                            }.onFailure {
                                state = "siap"
                                Toast.makeText(
                                    context, "Audio tidak bisa diputar.", Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                }
            },
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = Gold,
                contentColor = Color(0xFF241A05)
            )
        ) {
            when (state) {
                "unduh" -> CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = Color(0xFF241A05),
                    strokeWidth = 2.dp
                )
                "putar" -> Icon(Icons.Filled.Pause, contentDescription = "Jeda")
                else -> Icon(Icons.Filled.PlayArrow, contentDescription = "Putar")
            }
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(
                if (attachment.kind == FileKind.VOICE) "Voice note" else attachment.name,
                style = MaterialTheme.typography.bodyMedium,
                color = OnDark,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                when (state) {
                    "putar" -> "Memutar…"
                    "unduh" -> "Mengunduh…"
                    else -> KantorFileService.formatSize(attachment.size)
                },
                style = MaterialTheme.typography.bodySmall,
                color = OnDarkMuted
            )
        }
        Spacer(Modifier.weight(1f))
        Icon(
            if (attachment.kind == FileKind.VOICE) Icons.Filled.Mic else Icons.Filled.Audiotrack,
            contentDescription = null,
            tint = GoldLight
        )
    }
}

/** Kartu file umum / video: nama, ukuran, tombol Buka dan Unduh. */
@Composable
private fun FileCardRow(attachment: FileAttachment) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember(attachment.id) { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (attachment.kind == FileKind.VIDEO) Icons.Filled.Videocam
            else Icons.Filled.InsertDriveFile,
            contentDescription = null,
            tint = GoldLight,
            modifier = Modifier.size(36.dp)
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                attachment.name,
                style = MaterialTheme.typography.bodyMedium,
                color = OnDark,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                KantorFileService.formatSize(attachment.size),
                style = MaterialTheme.typography.bodySmall,
                color = OnDarkMuted
            )
        }
        if (busy) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = Gold,
                strokeWidth = 2.dp
            )
        } else {
            IconButton(onClick = {
                scope.launch { openAttachmentFile(context, attachment) }
            }) {
                Icon(Icons.Filled.OpenInNew, contentDescription = "Buka", tint = GoldLight)
            }
            IconButton(onClick = {
                KantorFileService.downloadToDownloads(
                    context,
                    KantorFile(
                        id = attachment.id,
                        name = attachment.name,
                        size = attachment.size,
                        created = ""
                    )
                )
                Toast.makeText(context, "Mengunduh ke folder Download…", Toast.LENGTH_SHORT).show()
            }) {
                Icon(Icons.Filled.Download, contentDescription = "Unduh", tint = GoldLight)
            }
        }
    }
}

/** Unduh ke cache lalu buka dengan aplikasi lain (FileProvider). */
private suspend fun openAttachmentFile(context: Context, attachment: FileAttachment) {
    val file = KantorFileService.downloadToCache(
        context, attachment.id, attachment.name
    ).getOrNull()
    if (file == null) {
        Toast.makeText(
            context,
            "File tidak ditemukan di server (mungkin sudah terhapus setelah 24 jam).",
            Toast.LENGTH_LONG
        ).show()
        return
    }
    runCatching {
        KantorFileService.openFile(context, file, attachment.mime)
    }.onFailure {
        Toast.makeText(
            context,
            "Tidak ada aplikasi untuk membuka file ini.",
            Toast.LENGTH_SHORT
        ).show()
    }
}

/** Ikon jenis file (dipakai layar File). */
@Composable
fun FileKindIcon(kind: FileKind, modifier: Modifier = Modifier) {
    val icon = when (kind) {
        FileKind.IMAGE -> Icons.Filled.Image
        FileKind.VIDEO -> Icons.Filled.Videocam
        FileKind.AUDIO, FileKind.VOICE -> Icons.Filled.Audiotrack
        FileKind.FILE -> Icons.Filled.InsertDriveFile
    }
    Icon(icon, contentDescription = null, tint = GoldLight, modifier = modifier)
}
