package ua.kpi.substation.pw02.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ua.kpi.substation.pw02.logic.Stations
import ua.kpi.substation.pw02.ui.components.ScreenScaffold
import ua.kpi.substation.pw02.ui.components.SectionCard
import ua.kpi.substation.pw02.ui.components.StationSelector
import ua.kpi.substation.pw02.ui.fmt1
import ua.kpi.substation.pw02.ui.formatTime
import ua.kpi.substation.pw02.viewmodel.StorageUiState

/** Опис пункту головного меню: заголовок, пояснення, іконка і маршрут (залежить від обраної підстанції). */
private data class MenuEntry(val title: String, val subtitle: String, val icon: ImageVector, val route: (String) -> String)

private val entries = listOf(
    MenuEntry("Навігація (ПЗ 5)", "Аргументи маршрутів і стек переходів", Icons.Default.Route) { ua.kpi.substation.pw02.ui.nav.Routes.info(it) },
    MenuEntry("Реєстрація (ПЗ 6)", "Форма вимірювання з валідацією", Icons.Default.EditNote) { ua.kpi.substation.pw02.ui.nav.Routes.form(it) },
    MenuEntry("Моніторинг (ПЗ 7)", "Телеметрія в реальному часі (MVVM)", Icons.Default.MonitorHeart) { ua.kpi.substation.pw02.ui.nav.Routes.monitor(it) },
    MenuEntry("Сховище (ПЗ 8)", "Вимірювання в базі Room", Icons.Default.Storage) { ua.kpi.substation.pw02.ui.nav.Routes.STORAGE }
)

/**
 * Головне меню (стартовий екран NavHost, ПЗ 5).
 * Містить вибір підстанції (передається як аргумент у наступні екрани), картку-зведення з бази
 * (динамічно оновлюється при поверненні зі сховища/форми) та адаптивну сітку пунктів меню:
 * на вузькому екрані — 1–2 колонки, на широкому — більше.
 *
 * @param savedMessage повідомлення, повернене формою через savedStateHandle (показується в Snackbar)
 */
@Composable
fun MenuScreen(
    storage: StorageUiState,
    savedMessage: String?,
    onMessageShown: () -> Unit,
    onNavigate: (route: String) -> Unit
) {
    // Обрана підстанція переживає поворот екрана (rememberSaveable) і передається в аргументи маршрутів
    var stationId by rememberSaveable { mutableStateOf(Stations.all.first().id) }
    val snackbar = remember { SnackbarHostState() }

    // Результат, переданий із форми через back stack: показуємо та «споживаємо»
    LaunchedEffect(savedMessage) {
        if (savedMessage != null) {
            snackbar.showSnackbar(savedMessage)
            onMessageShown()
        }
    }

    ScreenScaffold(title = "Підстанція — головне меню", snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 170.dp),
            modifier = Modifier.padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) { SummaryCard(storage) }
            item(span = { GridItemSpan(maxLineSpan) }) {
                SectionCard("Поточна підстанція (аргумент навігації)") {
                    StationSelector(selectedId = stationId, onSelect = { stationId = it ?: stationId })
                }
            }
            items(entries) { entry ->
                MenuCard(entry) { onNavigate(entry.route(stationId)) }
            }
        }
    }
}

/** Картка-зведення: кількість записів у БД та останній запис (реагує на зміни Room через StateFlow). */
@Composable
private fun SummaryCard(storage: StorageUiState) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary)
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(Icons.Default.Bolt, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.secondary)
            Column {
                Text("Збережено вимірювань: ${storage.totalCount}", style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
                val last = storage.lastRecord
                Text(
                    if (last == null) "Записів ще немає — додайте через форму або сховище"
                    else "Останній: ${last.station.name}, ${fmt1(last.reading.voltageKv)} кВ, ${fmt1(last.reading.temperatureC)} °C (${formatTime(last.createdAt)})",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
    }
}

/** Повторно використовувана картка пункту меню. */
@Composable
private fun MenuCard(entry: MenuEntry, onClick: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(entry.icon, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
            Text(entry.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(entry.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
