package ua.kpi.substation.rgr

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ToggleOn
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import ua.kpi.substation.rgr.data.repo.ConnectionState
import ua.kpi.substation.rgr.data.repo.SubstationRepository
import ua.kpi.substation.rgr.ui.AnalyticsViewModel
import ua.kpi.substation.rgr.ui.AppViewModel
import ua.kpi.substation.rgr.ui.AutomationViewModel
import ua.kpi.substation.rgr.ui.ControlViewModel
import ua.kpi.substation.rgr.ui.EventsViewModel
import ua.kpi.substation.rgr.ui.MonitoringViewModel
import ua.kpi.substation.rgr.ui.components.StatusDot
import ua.kpi.substation.rgr.ui.label
import ua.kpi.substation.rgr.ui.screens.AnalyticsScreen
import ua.kpi.substation.rgr.ui.screens.AutomationScreen
import ua.kpi.substation.rgr.ui.screens.ControlScreen
import ua.kpi.substation.rgr.ui.screens.EventsScreen
import ua.kpi.substation.rgr.ui.screens.MonitoringScreen
import ua.kpi.substation.rgr.ui.theme.StatusColors
import ua.kpi.substation.rgr.ui.theme.SubstationTheme

/** Пункти нижньої навігації: п'ять екранів відповідають п'яти завданням РГР. */
enum class Dest(val route: String, val title: String, val icon: ImageVector) {
    MONITORING("monitoring", "Моніторинг", Icons.Filled.Dashboard),
    CONTROL("control", "Керування", Icons.Filled.ToggleOn),
    AUTOMATION("automation", "Автоматика", Icons.Filled.Settings),
    EVENTS("events", "Журнал", Icons.Filled.ListAlt),
    ANALYTICS("analytics", "Аналітика", Icons.Filled.Analytics)
}

/** Фабрика ViewModel, що передає спільний репозиторій із контейнера застосунку. */
class VmFactory(private val repo: SubstationRepository) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when (modelClass) {
        AppViewModel::class.java -> AppViewModel(repo)
        MonitoringViewModel::class.java -> MonitoringViewModel(repo)
        ControlViewModel::class.java -> ControlViewModel(repo)
        AutomationViewModel::class.java -> AutomationViewModel(repo)
        EventsViewModel::class.java -> EventsViewModel(repo)
        AnalyticsViewModel::class.java -> AnalyticsViewModel(repo)
        else -> throw IllegalArgumentException("Невідома ViewModel: $modelClass")
    } as T
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val factory = VmFactory((application as SubstationApp).container.repository)
        setContent { SubstationTheme { SubstationRoot(factory) } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubstationRoot(factory: ViewModelProvider.Factory) {
    val nav = rememberNavController()
    val appVm: AppViewModel = viewModel(factory = factory)
    val connection by appVm.connection.collectAsState()
    val unacked by appVm.unacked.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val entry by nav.currentBackStackEntryAsState()
    val current = Dest.entries.firstOrNull { it.route == entry?.destination?.route } ?: Dest.MONITORING

    Scaffold(
        topBar = {
            TopAppBar(title = {
                Column {
                    Text("ПС 110/10 кВ «Північна» · ${current.title}", style = MaterialTheme.typography.titleMedium)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusDot(when (connection) {
                            is ConnectionState.Online -> StatusColors.normal
                            ConnectionState.Connecting -> StatusColors.warning
                            is ConnectionState.Offline -> StatusColors.alarm
                        }, 8.dp)
                        Spacer(Modifier.width(6.dp))
                        Text(connection.label(), style = MaterialTheme.typography.labelMedium, modifier = Modifier.testTag("connection"))
                    }
                }
            })
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar {
                Dest.entries.forEach { d ->
                    NavigationBarItem(
                        selected = d == current,
                        onClick = {
                            nav.navigate(d.route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true; restoreState = true
                            }
                        },
                        icon = {
                            if (d == Dest.EVENTS && unacked > 0) BadgedBox(badge = { Badge { Text("$unacked") } }) { Icon(d.icon, d.title) }
                            else Icon(d.icon, d.title)
                        },
                        label = { Text(d.title, maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("tab_${d.route}")
                    )
                }
            }
        }
    ) { padding ->
        NavHost(nav, startDestination = Dest.MONITORING.route, modifier = Modifier.padding(padding)) {
            composable(Dest.MONITORING.route) {
                val vm: MonitoringViewModel = viewModel(factory = factory)
                val state by vm.state.collectAsState()
                MonitoringScreen(state)
            }
            composable(Dest.CONTROL.route) {
                val vm: ControlViewModel = viewModel(factory = factory)
                val state by vm.state.collectAsState()
                val msg by vm.message.collectAsState()
                LaunchedEffect(msg) { msg?.let { vm.messageShown(); snackbar.showSnackbar(it) } }
                ControlScreen(state, vm::request, vm::confirm, vm::dismiss)
            }
            composable(Dest.AUTOMATION.route) {
                val vm: AutomationViewModel = viewModel(factory = factory)
                val state by vm.state.collectAsState()
                val msg by vm.message.collectAsState()
                LaunchedEffect(msg) { msg?.let { vm.messageShown(); snackbar.showSnackbar(it) } }
                AutomationScreen(state, vm::edit, vm::save, vm::reset, vm::setScenario, vm::stepTap)
            }
            composable(Dest.EVENTS.route) {
                val vm: EventsViewModel = viewModel(factory = factory)
                val events by vm.events.collectAsState()
                val filter by vm.filter.collectAsState()
                EventsScreen(events, filter, vm::setQuery, vm::setSeverity, vm::setCategory,
                    vm::toggleUnacked, vm::toggleSort, vm::acknowledge, vm::acknowledgeAll)
            }
            composable(Dest.ANALYTICS.route) {
                val vm: AnalyticsViewModel = viewModel(factory = factory)
                val state by vm.state.collectAsState()
                val context = LocalContext.current
                // Експорт CSV через Storage Access Framework — користувач сам обирає місце збереження.
                val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
                    if (uri != null) {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(vm.csv().toByteArray()) }
                        Toast.makeText(context, "CSV збережено", Toast.LENGTH_SHORT).show()
                    }
                }
                AnalyticsScreen(state, vm::setHours) { saver.launch("substation_${state.hours}h.csv") }
            }
        }
    }
}
