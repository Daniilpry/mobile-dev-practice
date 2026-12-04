package ua.kpi.substation.pw05.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ua.kpi.substation.pw05.logic.*

/**
 * ПЗ 17 — інтерактивна панель моніторингу датчиків (просунутий рівень):
 * вибір датчиків, редагування порогів, фільтрація (походження, рівень) та сортування (назва/значення/рівень).
 * Дані приходять зі StateFlow ViewModel — інтерфейс оновлюється реактивно щосекунди.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Lesson17Screen(vm: TelemetryViewModel = viewModel()) {
    val history by vm.history.collectAsStateWithLifecycle()
    val th by vm.thresholds.collectAsStateWithLifecycle()
    val overload by vm.overload.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val rejected by vm.rejected.collectAsStateWithLifecycle()

    var sourceFilter by remember { mutableStateOf(SourceFilter.ALL) }
    var levels by remember { mutableStateOf(Level.values().toSet()) }
    var sort by remember { mutableStateOf(SortKey.NAME) }
    var ascending by remember { mutableStateOf(true) }

    val latest = history.lastOrNull()
    val rows = if (latest == null) emptyList() else
        filterSortRows(buildRows(latest, th), selected, sourceFilter, levels, sort, ascending)

    LazyColumn(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item { ScreenTitle("Моніторинг підстанції", "Датчики телефону + симуляція струму, напруги та температури масла") }

        // --- які апаратні датчики є на пристрої ---
        item {
            SectionCard("Датчики пристрою") {
                SensorKind.values().filter { it.androidType != null }.forEach { k ->
                    val name = vm.hardwareNames[k]
                    Text(
                        if (name != null) "✔ ${k.label}: $name" else "✘ ${k.label}: датчика немає — використано симуляцію",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (name != null) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
                    )
                }
                Text("Струм, напруга й температура масла — симульовані (апаратних датчиків немає).",
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                Text("Відкинуто некоректних показань: $rejected", style = MaterialTheme.typography.labelSmall)
            }
        }

        // --- керування: вибір датчиків, перевантаження, пороги ---
        item {
            SectionCard("Відображати датчики") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SensorKind.values().forEach { k ->
                        FilterChip(selected = k in selected, onClick = { vm.toggleSelected(k) },
                            label = { Text(shortName(k)) })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Імітувати перевантаження", Modifier.weight(1f))
                    Switch(checked = overload, onCheckedChange = vm::setOverload)
                }
            }
        }
        item {
            SectionCard("Порогові значення (для сповіщень)") {
                ThresholdSlider("Температура масла: попередження", th.tempWarn, 40f..th.tempAlarm - 1f, "°C") { vm.setThresholds(th.copy(tempWarn = it)) }
                ThresholdSlider("Температура масла: аварія", th.tempAlarm, th.tempWarn + 1f..120f, "°C") { vm.setThresholds(th.copy(tempAlarm = it)) }
                ThresholdSlider("Навантаження: попередження", th.loadWarn, 40f..th.loadAlarm - 1f, "%") { vm.setThresholds(th.copy(loadWarn = it)) }
                ThresholdSlider("Навантаження: аварія", th.loadAlarm, th.loadWarn + 1f..120f, "%") { vm.setThresholds(th.copy(loadAlarm = it)) }
            }
        }

        // --- фільтрація та сортування таблиці ---
        item {
            SectionCard("Фільтри та сортування") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SourceFilter.values().forEach { f ->
                        FilterChip(selected = sourceFilter == f, onClick = { sourceFilter = f }, label = { Text(f.label) })
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Level.values().forEach { l ->
                        FilterChip(selected = l in levels,
                            onClick = { levels = if (l in levels) levels - l else levels + l },
                            label = { Text(l.label) })
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.Center) {
                    SortKey.values().forEach { s ->
                        FilterChip(selected = sort == s, onClick = { sort = s }, label = { Text("Сорт.: ${s.label}") })
                    }
                    TextButton(onClick = { ascending = !ascending }) { Text(if (ascending) "↑ зростання" else "↓ спадання") }
                }
                Text("Показано ${rows.size} з ${selected.size} обраних", style = MaterialTheme.typography.labelMedium)
            }
        }

        // --- картки датчиків ---
        if (rows.isEmpty()) item {
            Text("Немає датчиків за обраними фільтрами", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(rows, key = { it.kind.name }) { r ->
            val series = history.takeLast(60).mapNotNull { it.values[r.kind] }
            SensorCard(r, series)
        }
        item { Text("", Modifier.height(8.dp)) }
    }
}

private fun shortName(k: SensorKind) = when (k) {
    SensorKind.OIL_TEMP -> "Масло"
    SensorKind.CURRENT -> "Струм"
    SensorKind.VOLTAGE -> "Напруга"
    SensorKind.AMBIENT_TEMP -> "Середовище"
    SensorKind.LIGHT -> "Світло"
    SensorKind.VIBRATION -> "Вібрація"
}

@Composable
private fun ThresholdSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, unit: String, onChange: (Float) -> Unit) {
    Column {
        Text("$label: ${"%.0f".format(value)} $unit", style = MaterialTheme.typography.bodySmall)
        Slider(value = value.coerceIn(range.start, range.endInclusive), onValueChange = onChange, valueRange = range)
    }
}

/** Картка одного датчика: значення, рівень, походження даних, міні-графік останніх 60 с. */
@Composable
private fun SensorCard(r: SensorRow, series: List<Float>) {
    val color = levelColor(r.level)
    Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(r.kind.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text("%.1f %s".format(r.value, r.kind.unit), style = MaterialTheme.typography.headlineSmall, color = color)
                Text(r.level.label, color = color, style = MaterialTheme.typography.labelLarge)
                AssistChip(onClick = {}, label = { Text(r.source.label) })
            }
            Sparkline(series, color, Modifier.weight(1f).height(70.dp))
        }
    }
}

/** Міні-графік на Canvas: нормалізований ряд малюється ламаною лінією. */
@Composable
fun Sparkline(values: List<Float>, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        if (values.size < 2) return@Canvas
        val norm = ChartMath.normalize(values)
        val path = Path()
        norm.forEachIndexed { i, n ->
            val x = size.width * i / (norm.size - 1)
            val y = size.height * (1f - n) * 0.9f + size.height * 0.05f
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color, style = Stroke(width = 3f))
        drawLine(color.copy(alpha = 0.3f), Offset(0f, size.height), Offset(size.width, size.height), 2f)
    }
}
