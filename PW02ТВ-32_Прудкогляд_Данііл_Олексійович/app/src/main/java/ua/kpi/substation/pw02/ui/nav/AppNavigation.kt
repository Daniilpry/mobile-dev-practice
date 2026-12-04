package ua.kpi.substation.pw02.ui.nav

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import ua.kpi.substation.pw02.data.AppContainer
import ua.kpi.substation.pw02.logic.SimulatedTelemetrySource
import ua.kpi.substation.pw02.logic.Stations
import ua.kpi.substation.pw02.ui.screens.DetailScreen
import ua.kpi.substation.pw02.ui.screens.FormScreen
import ua.kpi.substation.pw02.ui.screens.InfoScreen
import ua.kpi.substation.pw02.ui.screens.MenuScreen
import ua.kpi.substation.pw02.ui.screens.MonitorScreen
import ua.kpi.substation.pw02.ui.screens.StorageScreen
import ua.kpi.substation.pw02.viewmodel.FormViewModel
import ua.kpi.substation.pw02.viewmodel.MeasurementsViewModel
import ua.kpi.substation.pw02.viewmodel.MonitoringViewModel

/**
 * Навігаційний граф застосунку (ПЗ 5): NavHost зі стартовим екраном-меню та п'ятьма маршрутами.
 * Тут же створюються ViewModel (через фабрики з репозиторієм) і виконуються переходи —
 * самі екрани отримують лише лямбди, тому не залежать від NavController.
 */
@Composable
fun AppNavigation() {
    val navController = rememberNavController()
    val context = LocalContext.current.applicationContext
    // Репозиторій над Room — один на весь застосунок
    val repository = remember { AppContainer.repository(context) }

    // ViewModel сховища створюється на рівні Activity: ним користуються і меню (лічильник), і сховище
    val storageVm: MeasurementsViewModel = viewModel(factory = viewModelFactory {
        initializer { MeasurementsViewModel(repository) }
    })
    val storage by storageVm.state.collectAsStateWithLifecycle()

    // Поточний back stack — показується на екрані «Навігація»
    val stack by navController.currentBackStack.collectAsStateWithLifecycle()

    NavHost(navController = navController, startDestination = Routes.MENU) {

        // ---- Головне меню (стартовий екран) ----
        composable(Routes.MENU) { entry ->
            // Результат, який форма поклала в savedStateHandle цього запису стеку
            val saved by entry.savedStateHandle.getStateFlow<String?>(Routes.KEY_SAVED, null).collectAsStateWithLifecycle()
            MenuScreen(
                storage = storage,
                savedMessage = saved,
                onMessageShown = { entry.savedStateHandle[Routes.KEY_SAVED] = null },
                onNavigate = { route -> navController.navigate(route) { launchSingleTop = true } }
            )
        }

        // ---- ПЗ 5: інформація про навігацію (обов'язковий аргумент шляху) ----
        composable(
            Routes.INFO,
            arguments = listOf(navArgument(Routes.ARG_STATION) { type = NavType.StringType })
        ) { entry ->
            val stationId = entry.arguments?.getString(Routes.ARG_STATION).orEmpty()
            InfoScreen(
                stationId = stationId,
                backStack = stack.mapNotNull { it.destination.route }.filter { it != "" }
                    .map { it.substringBefore("/{").substringBefore("?") },
                onBack = { navController.popBackStack() },
                // popUpTo(MENU): видаляє зі стеку все, що вище за меню
                onToMenu = { navController.navigate(Routes.MENU) { popUpTo(Routes.MENU) { inclusive = false } } },
                // Те саме призначення з іншим аргументом: стек росте (немає launchSingleTop)
                onOpenSelf = {
                    val next = Stations.all[(Stations.all.indexOfFirst { it.id == stationId } + 1) % Stations.all.size]
                    navController.navigate(Routes.info(next.id))
                }
            )
        }

        // ---- ПЗ 6: форма (необов'язковий аргумент запиту із значенням за замовчуванням) ----
        composable(
            Routes.FORM,
            arguments = listOf(navArgument(Routes.ARG_STATION) { type = NavType.StringType; defaultValue = Stations.all.first().id })
        ) { entry ->
            val stationId = entry.arguments?.getString(Routes.ARG_STATION) ?: Stations.all.first().id
            val vm: FormViewModel = viewModel(factory = viewModelFactory {
                initializer { FormViewModel(repository, stationId) }
            })
            FormScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onSaved = { message ->
                    // Передаємо результат на попередній екран через його savedStateHandle і повертаємось
                    navController.previousBackStackEntry?.savedStateHandle?.set(Routes.KEY_SAVED, message)
                    navController.popBackStack()
                }
            )
        }

        // ---- ПЗ 7: моніторинг (ViewModel отримує підстанцію з аргументу) ----
        composable(
            Routes.MONITOR,
            arguments = listOf(navArgument(Routes.ARG_STATION) { type = NavType.StringType })
        ) { entry ->
            val station = Stations.byId(entry.arguments?.getString(Routes.ARG_STATION))
            val vm: MonitoringViewModel = viewModel(factory = viewModelFactory {
                initializer { MonitoringViewModel(station, SimulatedTelemetrySource()) }
            })
            MonitorScreen(vm, onBack = { navController.popBackStack() })
        }

        // ---- ПЗ 8: сховище ----
        composable(Routes.STORAGE) {
            StorageScreen(
                viewModel = storageVm,
                onBack = { navController.popBackStack() },
                onAdd = { navController.navigate(Routes.form(Stations.all.first().id)) },
                onOpen = { id -> navController.navigate(Routes.detail(id)) }
            )
        }

        // ---- Деталі запису (числовий аргумент) ----
        composable(
            Routes.DETAIL,
            arguments = listOf(navArgument(Routes.ARG_ID) { type = NavType.LongType })
        ) { entry ->
            val id = entry.arguments?.getLong(Routes.ARG_ID) ?: -1L
            DetailScreen(
                record = storage.all.firstOrNull { it.id == id },
                onBack = { navController.popBackStack() },
                onDelete = { storageVm.delete(id); navController.popBackStack() }
            )
        }
    }
}
