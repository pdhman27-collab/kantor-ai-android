package com.muse.kantorai.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muse.kantorai.data.ChatMessage
import com.muse.kantorai.data.SeedData
import com.muse.kantorai.ui.FileUploadState
import com.muse.kantorai.ui.KantorViewModel
import com.muse.kantorai.ui.theme.BrandTealDark
import com.muse.kantorai.ui.theme.CardSurface
import com.muse.kantorai.ui.theme.DangerSoft
import com.muse.kantorai.ui.theme.EmployeeAvatar
import com.muse.kantorai.ui.theme.Gold
import com.muse.kantorai.ui.theme.GoldBorder
import com.muse.kantorai.ui.theme.GoldLight
import com.muse.kantorai.ui.theme.KantorBackground
import com.muse.kantorai.ui.theme.OnDark
import com.muse.kantorai.ui.theme.OnDarkMuted
import kotlinx.coroutines.delay
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState

/**
 * Obrolan Kantor: perintah pemilik diklasifikasi Director, hasil kerja muncul di chat.
 * Berbagi file (v1.1.3): tombol lampir (gambar/video/audio/file, maks 25 MB)
 * dan voice note (rekam di aplikasi). File tersimpan di server file VPS
 * milik pengguna dan OTOMATIS TERHAPUS setelah 24 jam — keterangan itu
 * ditulis jelas di bawah kolom tulis. Bila token server tidak ada di
 * build ini, tombol lampir/voice note disembunyikan dengan rapi.
 */
@Composable
fun ChatScreen(vm: KantorViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val uploadState by vm.uploadState.collectAsStateWithLifecycle()
    val isRecording by vm.isRecording.collectAsStateWithLifecycle()
    var text by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val context = LocalContext.current

    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.size - 1)
        }
    }

    // Pemilih file sistem (gambar/video/audio/file apa pun).
    val pickFile = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let { vm.sharePickedFile(it) }
    }

    // Izin rekam voice note — diminta hanya saat tombol mic ditekan.
    val recordPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            vm.startVoiceRecording()
        } else {
            Toast.makeText(
                context,
                "Izin mikrofon dibutuhkan untuk voice note.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    // Timer rekaman (detik).
    var recSeconds by remember { mutableStateOf(0) }
    LaunchedEffect(isRecording) {
        if (!isRecording) {
            recSeconds = 0
            return@LaunchedEffect
        }
        while (true) {
            delay(1000)
            recSeconds++
        }
    }

    KantorBackground {
        Column(modifier = Modifier.fillMaxSize()) {
            Text(
                "Obrolan Kantor",
                style = MaterialTheme.typography.headlineSmall,
                color = OnDark,
                modifier = Modifier.padding(16.dp, 16.dp, 16.dp, 8.dp)
            )
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.messages) { message ->
                    MessageBubble(message)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "Buatkan kampanye serum niacinamide",
                    "Posting sekarang",
                    "Halo"
                ).forEach { suggestion ->
                    SuggestionChip(
                        onClick = { vm.sendMessage(suggestion) },
                        label = { Text(suggestion) },
                        colors = SuggestionChipDefaults.suggestionChipColors(
                            containerColor = CardSurface,
                            labelColor = OnDark
                        ),
                        border = androidx.compose.foundation.BorderStroke(1.dp, GoldBorder)
                    )
                }
            }

            if (isRecording) {
                // Baris rekaman: titik merah + timer + berhenti + batal.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "● Merekam ${recSeconds / 60}:${"%02d".format(recSeconds % 60)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = DangerSoft,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { vm.cancelVoiceRecording() }) {
                        Icon(Icons.Filled.Close, contentDescription = "Batal", tint = OnDarkMuted)
                    }
                    FilledIconButton(
                        onClick = { vm.stopVoiceRecordingAndSend() },
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = Gold,
                            contentColor = Color(0xFF241A05)
                        )
                    ) {
                        Icon(Icons.Filled.Stop, contentDescription = "Berhenti & kirim")
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (vm.fileSharingEnabled) {
                        IconButton(onClick = { pickFile.launch("*/*") }) {
                            Icon(
                                Icons.Filled.AttachFile,
                                contentDescription = "Lampirkan file",
                                tint = GoldLight
                            )
                        }
                    }
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("Tulis perintah...") },
                        singleLine = false,
                        maxLines = 3,
                        shape = RoundedCornerShape(24.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = OnDark,
                            unfocusedTextColor = OnDark,
                            focusedPlaceholderColor = OnDarkMuted,
                            unfocusedPlaceholderColor = OnDarkMuted,
                            focusedContainerColor = CardSurface,
                            unfocusedContainerColor = CardSurface,
                            focusedBorderColor = Gold,
                            unfocusedBorderColor = Color(0xFF4A6076),
                            cursorColor = Gold
                        )
                    )
                    Spacer(Modifier.width(4.dp))
                    if (vm.fileSharingEnabled) {
                        IconButton(onClick = {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                vm.startVoiceRecording()
                            } else {
                                recordPermission.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }) {
                            Icon(
                                Icons.Filled.Mic,
                                contentDescription = "Voice note",
                                tint = GoldLight
                            )
                        }
                    }
                    FilledIconButton(
                        onClick = {
                            vm.sendMessage(text)
                            text = ""
                        },
                        enabled = text.isNotBlank(),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = Gold,
                            contentColor = Color(0xFF241A05),
                            disabledContainerColor = Color(0xFF3A4A5E),
                            disabledContentColor = Color(0xFF8FA3B8)
                        )
                    ) {
                        Icon(Icons.Filled.Send, contentDescription = "Kirim")
                    }
                }
            }

            // Status upload + batas file (jujur soal 24 jam).
            when (val s = uploadState) {
                FileUploadState.Uploading -> {
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = Gold
                        )
                        Text(
                            "Mengunggah file…",
                            style = MaterialTheme.typography.bodySmall,
                            color = OnDarkMuted,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                }
                is FileUploadState.Error -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            s.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = DangerSoft,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { vm.clearUploadError() }) {
                            Text("Tutup", color = GoldLight)
                        }
                    }
                }
                FileUploadState.Idle -> {
                    if (vm.fileSharingEnabled) {
                        Text(
                            "Lampiran maks 25 MB per file • file otomatis terhapus setelah 1 hari",
                            style = MaterialTheme.typography.bodySmall,
                            color = OnDarkMuted,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
fun MessageBubble(message: ChatMessage) {
    if (message.isSystem) {
        Text(
            message.text,
            style = MaterialTheme.typography.bodySmall,
            color = OnDarkMuted,
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
        )
        return
    }
    val isOwner = message.senderId == SeedData.OWNER_ID
    // Gelembung pemilik berwarna tosca gelap — teksnya harus putih
    // (OnDark kini gelap, tidak terbaca di atas tosca gelap).
    val bubbleTextColor = if (isOwner) Color.White else OnDark
    val mentionColor = if (isOwner) Color(0xFFE9C767) else GoldLight
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isOwner) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        // Avatar karakter pengirim (gambar 3D bila ada, inisial bila tidak).
        if (!isOwner) {
            EmployeeAvatar(
                name = message.senderName,
                size = 32.dp,
                employeeId = message.senderId
            )
            Spacer(Modifier.width(8.dp))
        }
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (isOwner) BrandTealDark else CardSurface
            ),
            modifier = Modifier.fillMaxWidth(if (isOwner) 0.85f else 0.78f)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                if (!isOwner) {
                    Text(
                        message.senderName,
                        style = MaterialTheme.typography.labelLarge,
                        color = GoldLight
                    )
                }
                // Pesan berlampiran menyimpan teks "📎 nama file" supaya
                // notifikasi dan perangkat lama tetap paham — di sini
                // teks itu disembunyikan karena lampirannya sudah tampil.
                val showText = !(message.attachment != null &&
                    message.text.startsWith("📎"))
                if (showText) {
                    Text(
                        annotatedWithMentions(message.text, mentionColor),
                        style = MaterialTheme.typography.bodyMedium,
                        color = bubbleTextColor
                    )
                }
                message.attachment?.let { attachment ->
                    if (showText) Spacer(Modifier.height(6.dp))
                    AttachmentContent(attachment)
                }
            }
        }
    }
}

/** Tebalkan dan warnai @Nama di dalam teks pesan. */
fun annotatedWithMentions(text: String, mentionColor: Color): AnnotatedString {
    val regex = Regex("@(Ara|Bimo|Citra|Damar|Elara|Faris|Galih|Muse)")
    return buildAnnotatedString {
        var last = 0
        for (match in regex.findAll(text)) {
            if (match.range.first > last) {
                append(text.substring(last, match.range.first))
            }
            withStyle(SpanStyle(color = mentionColor, fontWeight = FontWeight.Bold)) {
                append(match.value)
            }
            last = match.range.last + 1
        }
        if (last < text.length) {
            append(text.substring(last))
        }
    }
}
