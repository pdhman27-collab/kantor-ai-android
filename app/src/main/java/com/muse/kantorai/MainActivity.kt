package com.muse.kantorai

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.People
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.muse.kantorai.ui.KantorViewModel
import com.muse.kantorai.ui.screens.ChatScreen
import com.muse.kantorai.ui.screens.EmployeesScreen
import com.muse.kantorai.ui.screens.FileScreen
import com.muse.kantorai.ui.screens.GateScreen
import com.muse.kantorai.ui.screens.InvitesScreen
import com.muse.kantorai.ui.screens.OfficeScreen
import com.muse.kantorai.ui.screens.ReportScreen
import com.muse.kantorai.ui.screens.SetupScreen
import com.muse.kantorai.ui.theme.CardSurface
import com.muse.kantorai.ui.theme.GoldDeep
import com.muse.kantorai.ui.theme.GoldGradient
import com.muse.kantorai.ui.theme.GoldLight
import com.muse.kantorai.ui.theme.KantorAiTheme
import com.muse.kantorai.ui.theme.OnDarkMuted

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Target layar dari tap notifikasi ("office"/"chat"/"report").
        val startRoute = intent.getStringExtra("target")?.takeIf {
            it in setOf("office", "chat", "employees", "invites", "report", "files")
        } ?: "office"
        setContent {
            KantorAiTheme {
                val vm: KantorViewModel = viewModel(factory = KantorViewModel.Factory(application))
                val state by vm.state.collectAsStateWithLifecycle()
                val setupNeeded by vm.setupNeeded.collectAsStateWithLifecycle()
                val setupRequested by vm.setupRequested.collectAsStateWithLifecycle()
                if (!state.activated) {
                    // Gerbang dulu; layar "Siapkan Kantormu" hanya muncul
                    // setelah gerbang lolos DAN pemilik menekan
                    // "Aktifkan Kantor" (v1.1.5 — install baru saja).
                    if (setupNeeded && setupRequested) SetupScreen(vm)
                    else GateScreen(vm)
                } else {
                    MainScaffold(vm, startRoute)
                }
            }
        }
    }
}

private data class NavDestination(val route: String, val label: String, val icon: ImageVector)

@Composable
fun MainScaffold(vm: KantorViewModel, startRoute: String = "office") {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route ?: startRoute
    val destinations = listOf(
        NavDestination("office", "Kantor", Icons.Filled.Business),
        NavDestination("chat", "Obrolan", Icons.Filled.Chat),
        NavDestination("employees", "Karyawan", Icons.Filled.People),
        NavDestination("invites", "Undangan", Icons.Filled.Key),
        NavDestination("files", "File", Icons.Filled.Folder),
        NavDestination("report", "Laporan", Icons.Filled.Assessment)
    )

    // Minta izin notifikasi (Android 13+) sekali, dengan sopan, saat
    // kantor pertama dibuka. Tanpa izin ini, pengingat & laporan harian
    // tetap dibuat — hanya notifikasinya yang tidak muncul.
    val context = LocalContext.current
    val permissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* hasil dicatat sistem; tidak ada aksi paksa */ }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        bottomBar = {
            Column {
                // Garis emas tipis di atas navigasi bawah.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(GoldGradient)
                )
                NavigationBar(
                    containerColor = CardSurface
                ) {
                    destinations.forEach { dest ->
                        NavigationBarItem(
                            selected = route == dest.route,
                            onClick = { if (route != dest.route) nav.navigate(dest.route) },
                            icon = { Icon(dest.icon, contentDescription = dest.label) },
                            label = { Text(dest.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = GoldDeep,
                                selectedTextColor = GoldLight,
                                indicatorColor = Color(0x33D4AF37),
                                unselectedIconColor = OnDarkMuted,
                                unselectedTextColor = OnDarkMuted
                            )
                        )
                    }
                }
            }
        }
    ) { inner ->
        NavHost(
            navController = nav,
            startDestination = startRoute,
            modifier = Modifier.padding(inner)
        ) {
            composable("office") {
                OfficeScreen(vm, onOpenChat = { nav.navigate("chat") })
            }
            composable("chat") { ChatScreen(vm) }
            composable("employees") { EmployeesScreen(vm) }
            composable("invites") { InvitesScreen(vm) }
            composable("files") { FileScreen(vm) }
            composable("report") { ReportScreen(vm) }
        }
    }
}
