package com.muse.kantorai.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.muse.kantorai.R
import com.muse.kantorai.ui.KantorViewModel
import com.muse.kantorai.ui.theme.Gold
import com.muse.kantorai.ui.theme.GoldLight
import com.muse.kantorai.ui.theme.KantorBackground
import com.muse.kantorai.ui.theme.KantorCard
import com.muse.kantorai.ui.theme.KantorPrimaryButton
import com.muse.kantorai.ui.theme.OnDark
import com.muse.kantorai.ui.theme.OnDarkMuted

/**
 * Layar "Siapkan Kantormu" (v1.1.5). Ditampilkan sekali saja, pada
 * perangkat yang belum pernah aktivasi, SETELAH gerbang keamanan lolos
 * dan pemilik menekan "Aktifkan Kantor" — sebelum kantor diaktifkan.
 *
 * Pemilik wajib menulis namanya. Dari nama itu dibuat akun Creator
 * (slug dari nama) sehingga kantornya menjadi "kantor-muse-<slug>" —
 * kantor sendiri yang terpisah dari kantor pemilik lain, dan tidak
 * bisa dilihat orang lain. Setelah layar ini selesai, layar ini tidak
 * pernah muncul lagi di perangkat ini.
 */
@Composable
fun SetupScreen(vm: KantorViewModel) {
    var name by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val slug = remember(name) {
        name.trim().lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
    }

    val submit = {
        val clean = name.trim()
        if (clean.isEmpty()) {
            error = "Nama tidak boleh kosong."
        } else if (!vm.completeOwnerSetup(clean)) {
            error = "Tidak bisa membuat kantor. Coba lagi."
        }
    }

    KantorBackground {
        Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
            Image(
                painterResource(R.drawable.logo_kantor_muse),
                contentDescription = "Logo Kantor Muse",
                modifier = Modifier
                    .size(104.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .border(BorderStroke(1.5.dp, Gold), RoundedCornerShape(24.dp))
            )
            Spacer(Modifier.height(16.dp))
            Text(
                "Siapkan Kantormu",
                style = MaterialTheme.typography.headlineMedium,
                color = OnDark
            )
            Text(
                "Satu langkah sebelum masuk",
                style = MaterialTheme.typography.titleMedium,
                color = GoldLight
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Setiap pemilik punya kantor sendiri yang tidak bisa dilihat orang lain. Tulis namamu — kantormu dibuat khusus untukmu, terpisah dari kantor pemilik lain.",
                style = MaterialTheme.typography.bodyMedium,
                color = OnDarkMuted
            )
            Spacer(Modifier.height(20.dp))

            OutlinedTextField(
                value = name,
                onValueChange = { name = it; error = null },
                label = { Text("Nama pemilik") },
                placeholder = { Text("Contoh: Dwi") },
                singleLine = true,
                isError = error != null,
                supportingText = error?.let { { Text(it) } },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = OnDark,
                    unfocusedTextColor = OnDark,
                    focusedLabelColor = GoldLight,
                    unfocusedLabelColor = OnDarkMuted,
                    focusedBorderColor = Gold,
                    unfocusedBorderColor = OnDarkMuted,
                    cursorColor = Gold
                ),
                modifier = Modifier.fillMaxWidth()
            )

            if (slug.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                KantorCard(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            "Kantormu:",
                            style = MaterialTheme.typography.titleSmall,
                            color = OnDarkMuted
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "kantor-muse-$slug",
                            style = MaterialTheme.typography.titleMedium,
                            color = OnDark
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Alamat ini hanya untukmu — undangan dan data kantormu memakai alamat ini.",
                            style = MaterialTheme.typography.bodySmall,
                            color = OnDarkMuted
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            KantorPrimaryButton(
                onClick = { submit() },
                enabled = name.trim().isNotEmpty(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Buat Kantorku")
            }
        }
    }
}
