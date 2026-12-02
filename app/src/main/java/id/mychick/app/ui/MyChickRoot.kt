package id.mychick.app.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import id.mychick.app.MainViewModel

object Routes {
    const val HOME = "home"
    const val CONTROL = "control"
    const val CYCLE = "cycle"
    const val DATA = "data"
    const val ALARM = "alarm"
    const val PRODUCTION = "data/production"
    const val DAILY = "data/daily"
    const val PERFORMANCE = "data/performance"
    const val FEED = "data/feed"
    const val SIMULATION = "data/simulation"
    const val CONNECTION = "connection"
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.HOME, "Beranda", Icons.Filled.Home),
    Tab(Routes.CONTROL, "Kontrol", Icons.Filled.Tune),
    Tab(Routes.CYCLE, "Siklus", Icons.Filled.Autorenew),
    Tab(Routes.DATA, "Data", Icons.Filled.Storage),
    Tab(Routes.ALARM, "Alarm", Icons.Filled.Notifications)
)

private val titles = mapOf(
    Routes.PRODUCTION to "Data produksi",
    Routes.DAILY to "Data harian",
    Routes.PERFORMANCE to "Performa",
    Routes.FEED to "Kalkulator pakan",
    Routes.SIMULATION to "Simulasi produksi",
    Routes.CONNECTION to "Koneksi"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyChickRoot(vm: MainViewModel) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val message by vm.message.collectAsState()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            vm.consumeMessage()
        }
    }

    val isTab = route == null || tabs.any { it.route == route }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            if (!isTab) {
                TopAppBar(
                    title = { Text(titles[route] ?: "") },
                    navigationIcon = {
                        IconButton(onClick = { nav.popBackStack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                        }
                    }
                )
            }
        },
        bottomBar = {
            if (isTab) {
                NavigationBar {
                    for (t in tabs) {
                        NavigationBarItem(
                            selected = route == t.route,
                            onClick = {
                                nav.navigate(t.route) {
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(t.icon, contentDescription = t.label) },
                            label = { Text(t.label) }
                        )
                    }
                }
            }
        }
    ) { padding ->
        NavHost(nav, startDestination = Routes.HOME, modifier = Modifier.padding(padding)) {
            composable(Routes.HOME) { HomeScreen(vm) }
            composable(Routes.CONTROL) { ControlScreen(vm) }
            composable(Routes.CYCLE) { CycleScreen(vm) }
            composable(Routes.DATA) { DataHubScreen { nav.navigate(it) } }
            composable(Routes.ALARM) { AlarmScreen(vm) { nav.navigate(Routes.CONNECTION) } }
            composable(Routes.PRODUCTION) { ProductionScreen(vm) }
            composable(Routes.DAILY) { DailyScreen(vm) }
            composable(Routes.PERFORMANCE) { PerformanceScreen(vm) }
            composable(Routes.FEED) { FeedCalcScreen(vm) }
            composable(Routes.SIMULATION) { SimulationScreen() }
            composable(Routes.CONNECTION) { ConnectionScreen(vm) }
        }
    }
}
