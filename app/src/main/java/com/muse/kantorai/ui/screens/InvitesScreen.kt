package com.muse.kantorai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muse.kantorai.data.Invite
import com.muse.kantorai.ui.KantorViewModel
import com.muse.kantorai.ui.theme.CardSurface
import com.muse.kantorai.ui.theme.Gold
import com.muse.kantorai.ui.theme.GoldLight
import com.muse.kantorai.ui.theme.KantorBackground
import com.muse.kantorai.ui.theme.KantorCard
import com.muse.kantorai.ui.theme.KantorPrimaryButton
import com.muse.kantorai.ui.theme.OnDark
import com.muse.kantorai.ui.theme.OnDarkMuted
import com.muse.kantorai.ui.theme.SuccessGreen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Undangan sekali pakai untuk Muse eksternal + simulasi bergabung lewat kode. */
@Composable
fun InvitesScreen(vm: KantorViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    var codeInput by remember { mutableStateOf("") }
    var joinResult by remember { mutableStateOf<String?>(null) }

    KantorBackground {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    "Undangan Muse",
                    style = MaterialTheme.typography.headlineSmall,
                    color = OnDark
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Muse lain hanya bisa bergabung dengan kode undangan sekali pakai dari pemilik. " +
                        "Token akses disimpan sebagai hash. Muse eksternal hanya melihat tugas dan pesan yang dibagikan, " +
                        "dan aksesnya bisa dicabut kapan saja.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = OnDarkMuted
                )
            }

            item {
                KantorPrimaryButton(
                    onClick = { vm.generateInvite() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Buat Kode Undangan")
                }
            }

            if (state.invites.isEmpty()) {
                item {
                    Text(
                        "Belum ada undangan dibuat.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = OnDarkMuted
                    )
                }
            }
            items(state.invites.size) { index ->
                InviteCard(
                    invite = state.invites[index],
                    onCopy = { clipboard.setText(AnnotatedString(state.invites[index].code)) }
                )
            }

            item {
                Text(
                    "Gabung sebagai Muse",
                    style = MaterialTheme.typography.titleMedium,
                    color = GoldLight
                )
                Text(
                    "Masukkan kode undangan untuk bergabung sebagai Muse eksternal. Kode diperiksa lewat hash di server, jadi undangan yang dibuat di perangkat lain juga bisa dipakai.",
                    style = MaterialTheme.typography.bodySmall,
                    color = OnDarkMuted
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = codeInput,
                    onValueChange = { codeInput = it.uppercase() },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Contoh: K7X2PQ") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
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
                Spacer(Modifier.height(8.dp))
                KantorPrimaryButton(
                    onClick = {
                        val ok = vm.joinWithCode(codeInput)
                        joinResult = if (ok) {
                            "Berhasil bergabung sebagai Muse eksternal."
                        } else {
                            "Kode tidak valid, sudah dipakai, dicabut, atau kedaluwarsa."
                        }
                        codeInput = ""
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = codeInput.isNotBlank()
                ) {
                    Text("Gabung sebagai Muse")
                }
                joinResult?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (it.startsWith("Berhasil")) SuccessGreen
                        else MaterialTheme.colorScheme.error
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
fun InviteCard(invite: Invite, onCopy: () -> Unit) {
    val now = System.currentTimeMillis()
    val status = when {
        invite.revoked -> "Dicabut"
        invite.used -> "Terpakai"
        invite.expiresAt <= now -> "Kedaluwarsa"
        else -> "Aktif"
    }
    val dateFormat = SimpleDateFormat("dd MMM HH:mm", Locale("id", "ID"))
    KantorCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                "Kode: ${invite.code}",
                style = MaterialTheme.typography.titleMedium,
                color = Gold,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
            Text(
                "Status: $status",
                style = MaterialTheme.typography.bodySmall,
                color = if (status == "Aktif") SuccessGreen else OnDarkMuted
            )
            Text(
                "Berlaku sampai: ${dateFormat.format(Date(invite.expiresAt))}",
                style = MaterialTheme.typography.bodySmall,
                color = OnDarkMuted
            )
            Text(
                "Token hash: ${invite.tokenHash.take(16)}…",
                style = MaterialTheme.typography.bodySmall,
                color = OnDarkMuted
            )
            Spacer(Modifier.height(4.dp))
            IconButton(onClick = onCopy) {
                Icon(
                    Icons.Filled.ContentCopy,
                    contentDescription = "Salin kode",
                    tint = GoldLight
                )
            }
        }
    }
}
