package com.muse.kantorai.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muse.kantorai.data.KantorFile
import com.muse.kantorai.data.KantorFileService
import com.muse.kantorai.ui.KantorViewModel
import com.muse.kantorai.ui.theme.GoldLight
import com.muse.kantorai.ui.theme.KantorBackground
import com.muse.kantorai.ui.theme.KantorCard
import com.muse.kantorai.ui.theme.OnDark
import com.muse.kantorai.ui.theme.OnDarkMuted
import kotlinx.coroutines.launch

/**
 * File Kantor: semua file yang dibagikan di chat, dari server file VPS.
 * Batas ditulis jujur: maks 25 MB per file, otomatis terhapus setelah 1 hari.
 * Unduh menyimpan ke folder Download; Buka memakai aplikasi lain;
 * Hapus hanya untuk pemilik (pengguna aplikasi ini adalah pemilik kantor).
 * Bila token server tidak ada di build ini, layar menampilkan keterangan
 * bahwa berbagi file tidak aktif.
 */
@Composable
fun FileScreen(vm: KantorViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val files by vm.files.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        vm.refreshFiles()
    }

    // Nama pengirim diambil dari pesan chat yang membawa file itu.
    val senderByFileId = rememberSenderMap(state)

    KantorBackground {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "File Kantor",
                    style = MaterialTheme.typography.headlineSmall,
                    color = OnDark,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { vm.refreshFiles() }) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Muat ulang", tint = GoldLight)
                }
            }
            Text(
                "Maks 25 MB per file • file otomatis terhapus setelah 1 hari",
                style = MaterialTheme.typography.bodySmall,
                color = OnDarkMuted,
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
            )
            if (!vm.fileSharingEnabled) {
                KantorCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "Berbagi file tidak aktif di build ini (server file kantor belum disambungkan).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = OnDark,
                        modifier = Modifier.padding(16.dp)
                    )
                }
                return@Column
            }
            if (files.isEmpty()) {
                KantorCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "Belum ada file. File yang dibagikan di Obrolan muncul di sini.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = OnDarkMuted,
                        modifier = Modifier.padding(16.dp)
                    )
                }
                return@Column
            }
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(files) { file ->
                    FileRow(
                        file = file,
                        senderName = senderByFileId[file.id] ?: "—",
                        onDownload = {
                            KantorFileService.downloadToDownloads(context, file)
                            Toast.makeText(
                                context, "Mengunduh ke folder Download…",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        onOpen = {
                            scope.launch {
                                val cached = KantorFileService.downloadToCache(
                                    context, file.id, file.name
                                ).getOrNull()
                                if (cached == null) {
                                    Toast.makeText(
                                        context,
                                        "File tidak ditemukan di server (mungkin sudah terhapus setelah 24 jam).",
                                        Toast.LENGTH_LONG
                                    ).show()
                                    return@launch
                                }
                                val mime = guessMime(file.name)
                                runCatching {
                                    KantorFileService.openFile(context, cached, mime)
                                }.onFailure {
                                    Toast.makeText(
                                        context,
                                        "Tidak ada aplikasi untuk membuka file ini.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        },
                        onDelete = { vm.deleteFile(file.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun rememberSenderMap(
    state: com.muse.kantorai.data.OfficeState
): Map<String, String> {
    return state.messages.mapNotNull { msg ->
        msg.attachment?.let { it.id to it.senderName }
    }.toMap()
}

@Composable
private fun FileRow(
    file: KantorFile,
    senderName: String,
    onDownload: () -> Unit,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    KantorCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FileKindIcon(
                kind = KantorFileService.kindFor(null, file.name),
                modifier = Modifier.size(36.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    file.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = OnDark,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "${KantorFileService.formatSize(file.size)} • $senderName" +
                        if (file.created.isNotBlank()) " • ${file.created}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = OnDarkMuted
                )
            }
            IconButton(onClick = onOpen) {
                Icon(Icons.Filled.OpenInNew, contentDescription = "Buka", tint = GoldLight)
            }
            IconButton(onClick = onDownload) {
                Icon(Icons.Filled.Download, contentDescription = "Unduh", tint = GoldLight)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "Hapus", tint = GoldLight)
            }
        }
    }
}

private fun guessMime(name: String): String {
    return when (name.substringAfterLast('.', "").lowercase()) {
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "mp4" -> "video/mp4"
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "ogg" -> "audio/ogg"
        "wav" -> "audio/wav"
        "pdf" -> "application/pdf"
        "txt" -> "text/plain"
        else -> "application/octet-stream"
    }
}
