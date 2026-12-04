package ua.kpi.substation.pw04.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ua.kpi.substation.pw04.data.Substation
import ua.kpi.substation.pw04.logic.SubstationFilter

/** Елемент плоского списку для LazyColumn: або заголовок групи (Map-ключ), або картка. */
private sealed interface Row14 {
    data class Header(val voltage: Int, val count: Int) : Row14
    data class Item(val s: Substation) : Row14
}

/**
 * ПЗ 14: динамічний список LazyColumn із картками та схематичною мапою.
 * Режим «Групи» використовує Map<напруга, список>. Вибір картки наближає мапу до маркера,
 * тап по маркеру прокручує список до відповідної картки та виділяє її.
 */
@Composable
fun Lesson14Screen(vm: SubstationsViewModel = viewModel()) {
    val all by vm.all.collectAsStateWithLifecycle()
    val selectedId by vm.selectedId.collectAsStateWithLifecycle()
    var grouped by rememberSaveable { mutableStateOf(false) }
    var detailId by rememberSaveable { mutableStateOf<Int?>(null) }

    // Map id -> об'єкт: швидкий доступ для екрана деталей
    val byId = remember(all) { SubstationFilter.indexById(all) }
    val detail = detailId?.let { byId[it] }
    if (detail != null) {
        BackHandler { detailId = null }
        DetailScreen(detail) { detailId = null }
        return
    }

    // Будуємо рядки списку: плоский або згрупований за Map<Int, List<Substation>>
    val rows: List<Row14> = remember(all, grouped) {
        if (grouped) SubstationFilter.groupByVoltage(all.sortedBy { it.name }).flatMap { (kv, list) ->
            listOf<Row14>(Row14.Header(kv, list.size)) + list.map { Row14.Item(it) }
        } else all.sortedBy { it.name }.map { Row14.Item(it) }
    }
    val listState = rememberLazyListState()
    // Реакція на зміну вибору (з мапи або зі списку): прокрутити до картки
    LaunchedEffect(selectedId, rows) {
        val idx = rows.indexOfFirst { it is Row14.Item && it.s.id == selectedId }
        if (idx >= 0) listState.animateScrollToItem(idx)
    }

    Column {
        ScreenTitle("Енергетичні об'єкти", "LazyColumn + Map • ${all.size} підстанцій")
        Card(Modifier.fillMaxWidth().height(230.dp).padding(horizontal = 16.dp)) {
            SubstationMap(all, selectedId, null, onMarkerClick = vm::select)
        }
        Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !grouped, onClick = { grouped = false }, label = { Text("Список") })
            FilterChip(selected = grouped, onClick = { grouped = true }, label = { Text("Групи за напругою") })
            TextButton(onClick = vm::refresh) { Text("Оновити") }
        }
        LazyColumn(
            state = listState, modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 12.dp), verticalArrangement = ListSpacing
        ) {
            items(rows, key = { if (it is Row14.Item) "s${it.s.id}" else "h${(it as Row14.Header).voltage}" }) { row ->
                when (row) {
                    is Row14.Header -> Text("Клас ${row.voltage} кВ — ${row.count} шт.", fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 6.dp))
                    is Row14.Item -> SubstationCard(row.s, row.s.id == selectedId, onClick = { vm.select(row.s.id) }) {
                        // Кнопка «Деталі» з'являється лише в обраної картки
                        if (row.s.id == selectedId) TextButton(onClick = { detailId = row.s.id }) { Text("Детальніше →") }
                    }
                }
            }
        }
    }
}

/** Окремий екран з детальною інформацією про обрану підстанцію (навігація зі списку). */
@Composable
fun DetailScreen(s: Substation, onBack: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(onClick = onBack) { Text("← До списку") }
        Text(s.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(s.kind, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                DetailRow("Стан", s.state.label)
                DetailRow("Вища напруга", "${s.voltageKv} кВ")
                DetailRow("Встановлена потужність", "${s.powerMva} МВА")
                DetailRow("Поточне навантаження", "${s.loadPercent} % (≈ ${s.powerMva * s.loadPercent / 100} МВА)")
                DetailRow("Координати", String.format("%.4f, %.4f", s.lat, s.lon))
            }
        }
        Text(s.description, style = MaterialTheme.typography.bodyMedium)
        Button(onClick = { openGeo(context, s) }) { Text("Відкрити у зовнішніх мапах") }
    }
}

@Composable
private fun DetailRow(k: String, v: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(k, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(v, fontWeight = FontWeight.Medium)
    }
}

/** Відкриває geo:-посилання в зовнішньому застосунку (якщо такого немає — мовчки ігнорує). */
fun openGeo(context: android.content.Context, s: Substation) {
    val uri = Uri.parse("geo:${s.lat},${s.lon}?q=${s.lat},${s.lon}(${Uri.encode(s.name)})")
    try { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) } catch (_: Exception) { /* немає застосунку мап */ }
}
