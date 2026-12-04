package ua.kpi.substation.pw02.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ua.kpi.substation.pw02.logic.MeasurementRecord
import ua.kpi.substation.pw02.logic.SortOrder
import ua.kpi.substation.pw02.ui.components.EmptyState
import ua.kpi.substation.pw02.ui.components.ScreenScaffold
import ua.kpi.substation.pw02.ui.components.SectionCard
import ua.kpi.substation.pw02.ui.components.StationSelector
import ua.kpi.substation.pw02.ui.components.StatusBadge
import ua.kpi.substation.pw02.ui.fmt1
import ua.kpi.substation.pw02.ui.formatTime
import ua.kpi.substation.pw02.viewmodel.MeasurementsViewModel

/**
 * Розділ ПЗ 8: список вимірювань з бази Room — фільтр за підстанцією, сортування,
 * фільтр «лише аварійні/попередження», видалення запису, очищення таблиці, тестові дані.
 * Список — адаптивна сітка: 1 колонка на телефоні, кілька на планшеті.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StorageScreen(
    viewModel: MeasurementsViewModel,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onOpen: (Long) -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var confirmClear by remember { mutableStateOf(false) }

    ScreenScaffold(
        title = "Сховище вимірювань (Room)", onBack = onBack,
        actions = {
            IconButton(onClick = viewModel::seedDemo) { Icon(Icons.Default.Science, "Додати тестові дані") }
            IconButton(onClick = { confirmClear = true }, enabled = state.totalCount > 0) {
                Icon(Icons.Default.DeleteSweep, "Очистити все")
            }
        },
        floatingActionButton = { FloatingActionButton(onClick = onAdd) { Icon(Icons.Default.Add, "Додати вимірювання") } }
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 320.dp),
            modifier = Modifier.padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 88.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // --- агрегати з SQL (GROUP BY) + підсумок за поточним фільтром ---
            item(span = { GridItemSpan(maxLineSpan) }) {
                SectionCard("Зведення") {
                    if (state.perStation.isEmpty()) Text("База порожня", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    state.perStation.forEach {
                        Text("${it.station.name}: ${it.count} зап., середня T ${fmt1(it.avgTemperature)} °C, макс. I ${fmt1(it.maxCurrent)} А",
                            style = MaterialTheme.typography.bodySmall)
                    }
                    if (state.totalCount > 0) Text(
                        "За фільтром: ${state.summary.count} зап., макс. T ${fmt1(state.summary.maxTemperature)} °C",
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold
                    )
                }
            }
            // --- фільтри та сортування ---
            item(span = { GridItemSpan(maxLineSpan) }) {
                SectionCard("Фільтр і сортування") {
                    StationSelector(selectedId = state.query.stationId, onSelect = viewModel::setStation, allowAll = true)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SortOrder.entries.forEach { o ->
                            FilterChip(selected = state.query.sort == o, onClick = { viewModel.setSort(o) }, label = { Text(o.label) })
                        }
                        FilterChip(selected = state.query.onlyProblems, onClick = viewModel::toggleProblems,
                            label = { Text("Лише не норма") })
                    }
                }
            }
            if (state.visible.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    EmptyState(if (state.totalCount == 0) "Записів ще немає.\nНатисніть «+» або колбу, щоб додати тестові дані."
                    else "Немає записів за обраним фільтром")
                }
            }
            items(state.visible, key = { it.id }) { r ->
                RecordCard(r, onClick = { onOpen(r.id) }, onDelete = { viewModel.delete(r.id) })
            }
        }
    }

    // Діалог підтвердження небезпечної дії (очищення всієї таблиці)
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Очистити сховище?") },
            text = { Text("Усі ${state.totalCount} записів буде видалено без можливості відновлення.") },
            confirmButton = { TextButton(onClick = { viewModel.clear(); confirmClear = false }) { Text("Видалити все") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Скасувати") } }
        )
    }
}

/** Картка запису: підстанція, показники, статус, час і кнопка видалення. */
@Composable
private fun RecordCard(r: MeasurementRecord, onClick: () -> Unit, onDelete: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(r.station.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text("U ${fmt1(r.reading.voltageKv)} кВ · I ${fmt1(r.reading.currentA)} А · T ${fmt1(r.reading.temperatureC)} °C",
                    style = MaterialTheme.typography.bodyMedium)
                Text(formatTime(r.createdAt) + if (r.comment.isNotBlank()) " · ${r.comment}" else "",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            StatusBadge(r.status)
            IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "Видалити запис") }
        }
    }
}
