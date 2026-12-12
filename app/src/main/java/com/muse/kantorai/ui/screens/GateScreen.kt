package com.muse.kantorai.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muse.kantorai.R
import com.muse.kantorai.ui.KantorViewModel
import com.muse.kantorai.ui.theme.Gold
import com.muse.kantorai.ui.theme.GoldLight
import com.muse.kantorai.ui.theme.KantorBackground
import com.muse.kantorai.ui.theme.KantorCard
import com.muse.kantorai.ui.theme.KantorPrimaryButton
import com.muse.kantorai.ui.theme.OnDark
import com.muse.kantorai.ui.theme.OnDarkMuted
import com.muse.kantorai.ui.theme.SuccessGreen

/**
 * Gerbang Pemeriksaan Keamanan Instalasi.
 * Ditampilkan saat pertama dibuka; kantor hanya aktif setelah semua
 * cek lulus dan pemilik menekan "Aktifkan Kantor".
 */
@Composable
fun GateScreen(vm: KantorViewModel) {
    val checks by vm.gateChecks.collectAsStateWithLifecycle()
    val setupNeeded by vm.setupNeeded.collectAsStateWithLifecycle()
    val allPassed = checks.isNotEmpty() && checks.all { it.passed }
    val anyFailed = checks.any { !it.passed }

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
                "Kantor Muse",
                style = MaterialTheme.typography.headlineMedium,
                color = OnDark
            )
            Text(
                "Pemeriksaan Keamanan Instalasi",
                style = MaterialTheme.typography.titleMedium,
                color = GoldLight
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Sebelum kantor dibuka, aplikasi memeriksa dirinya sendiri — data disinkron ke Firebase saat online, dan tetap tersimpan lokal di perangkat saat offline.",
                style = MaterialTheme.typography.bodyMedium,
                color = OnDarkMuted
            )
            Spacer(Modifier.height(16.dp))

            if (checks.isEmpty()) {
                Text(
                    "Pemeriksaan belum dijalankan. Tekan tombol di bawah untuk memulai.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = OnDarkMuted
                )
            } else {
                LazyColumn(modifier = Modifier.weight(1f)) {
                    items(checks) { check ->
                        KantorCard(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    if (check.passed) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                                    contentDescription = null,
                                    tint = if (check.passed) SuccessGreen
                                    else MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(28.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(
                                        check.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = OnDark
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        check.detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = OnDarkMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (anyFailed) {
                KantorCard(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                ) {
                    Row(modifier = Modifier.padding(16.dp)) {
                        Icon(
                            Icons.Filled.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Ada pemeriksaan yang gagal — kantor terkunci. Perbaiki penyebabnya lalu jalankan pemeriksaan lagi.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = OnDark
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            KantorPrimaryButton(
                onClick = { vm.runGateChecks() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (checks.isEmpty()) "Jalankan Pemeriksaan" else "Jalankan Ulang Pemeriksaan")
            }
            Spacer(Modifier.height(10.dp))
            KantorPrimaryButton(
                // Install baru (v1.1.5): tombol ini membuka layar
                // "Siapkan Kantormu" — aktivasi baru jalan setelah
                // pemilik membuat kantornya sendiri.
                onClick = { if (setupNeeded) vm.requestOwnerSetup() else vm.activate() },
                enabled = allPassed,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Aktifkan Kantor")
            }
        }
    }
}
