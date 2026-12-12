package com.muse.kantorai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.People
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.muse.kantorai.ui.KantorViewModel
import com.muse.kantorai.ui.screens.ChatScreen
import com.muse.kantorai.ui.screens.EmployeesScreen
import com.muse.kantorai.ui.screens.GateScreen
import com.muse.kantorai.ui.screens.InvitesScreen
import com.muse.kantorai.ui.screens.OfficeScreen
import com.muse.kantorai.ui.theme.BrandAmber
import com.muse.kantorai.ui.theme.KantorAiTheme
import com.muse.kantorai.ui.theme.OnDarkMuted

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            KantorAiTheme {
                val vm: KantorViewModel = viewModel(factory = KantorViewModel.Factory(application))
                val state by vm.state.collectAsStateWithLifecycle()
                if (!state.activated) {
                    GateScreen(vm)
                } else {
                    MainScaffold(vm)
                }
            }
        }
    }
}

private data class NavDestination(val route: String, val label: String, val icon: ImageVector)

@Composable
fun MainScaffold(vm: KantorViewModel) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route ?: "office"
    val destinations = listOf(
        NavDestination("office", "Kantor", Icons.Filled.Business),
        NavDestination("chat", "Obrolan", Icons.Filled.Chat),
        NavDestination("employees", "Karyawan", Icons.Filled.People),
        NavDestination("invites", "Undangan", Icons.Filled.Key)
    )
    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        bottomBar = {
            NavigationBar(
                containerColor = androidx.compose.ui.graphics.Color(0xFF0A1B2E)
            ) {
                destinations.forEach { dest ->
                    NavigationBarItem(
                        selected = route == dest.route,
                        onClick = { if (route != dest.route) nav.navigate(dest.route) },
                        icon = { Icon(dest.icon, contentDescription = dest.label) },
                        label = { Text(dest.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = BrandAmber,
                            selectedTextColor = BrandAmber,
                            indicatorColor = androidx.compose.ui.graphics.Color(0xFF14324A),
                            unselectedIconColor = OnDarkMuted,
                            unselectedTextColor = OnDarkMuted
                        )
                    )
                }
            }
        }
    ) { inner ->
        NavHost(
            navController = nav,
            startDestination = "office",
            modifier = Modifier.padding(inner)
        ) {
            composable("office") { OfficeScreen(vm) }
            composable("chat") { ChatScreen(vm) }
            composable("employees") { EmployeesScreen(vm) }
            composable("invites") { InvitesScreen(vm) }
        }
    }
}
