package ua.kpi.substation.pw04.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ua.kpi.substation.pw04.data.SubState
import ua.kpi.substation.pw04.logic.SortField

/** ПЗ 15: пошук, багаторівнева фільтрація (стан, напруга, потужність) та сортування списку. */
@Composable
fun Lesson15Screen(vm: SubstationsViewModel = viewModel()) {
    val all by vm.all.collectAsStateWithLifecycle()
    val visible by vm.visible.collectAsStateWithLifecycle()
    val c by vm.criteria.collectAsStateWithLifecycle()
    val selectedId by vm.selectedId.collectAsStateWithLifecycle()
    val voltages = all.map { it.voltageKv }.distinct().sortedDescending()

    Column {
        ScreenTitle("Пошук і фільтри", "Знайдено ${visible.size} з ${all.size}")
        OutlinedTextField(
            value = c.query, onValueChange = vm::setQuery, singleLine = true,
            label = { Text("Пошук (назва, тип, опис)") },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = { if (c.query.isNotEmpty()) IconButton(onClick = { vm.setQuery("") }) { Icon(Icons.Default.Clear, "Очистити") } },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
        )
        // Фільтри за станом (множинний вибір)
        ChipRow("Стан") {
            SubState.entries.forEach { s ->
                FilterChip(selected = s in c.states, onClick = { vm.toggleState(s) }, label = { Text(s.label) })
            }
        }
        // Фільтри за напругою та мінімальною потужністю
        ChipRow("Напруга") {
            voltages.forEach { v -> FilterChip(selected = v in c.voltages, onClick = { vm.toggleVoltage(v) }, label = { Text("$v кВ") }) }
            listOf(50, 100).forEach { p ->
                FilterChip(selected = c.minPowerMva == p, onClick = { vm.setMinPower(if (c.minPowerMva == p) 0 else p) },
                    label = { Text("≥ $p МВА") })
            }
        }
        // Сортування: поле + напрямок
        ChipRow("Сортування") {
            SortField.entries.forEach { f ->
                FilterChip(selected = c.sortField == f, onClick = { vm.setSort(f) }, label = { Text(f.label) })
            }
            TextButton(onClick = vm::toggleDirection) {
                Icon(Icons.AutoMirrored.Filled.Sort, null)
                Text(if (c.ascending) " за зростанням" else " за спаданням")
            }
        }
        if (c.isActive) TextButton(onClick = vm::resetFilters, modifier = Modifier.padding(start = 8.dp)) { Text("Скинути фільтри") }

        if (visible.isEmpty()) {
            Text("Нічого не знайдено. Змініть запит або фільтри.", modifier = Modifier.padding(24.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 12.dp), verticalArrangement = ListSpacing) {
            items(visible, key = { it.id }) { s ->
                SubstationCard(s, s.id == selectedId, onClick = { vm.select(if (s.id == selectedId) null else s.id) })
            }
        }
    }
}

/** Горизонтальний рядок чіпів із підписом групи. */
@Composable
private fun ChipRow(title: String, content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("$title:", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }
}
