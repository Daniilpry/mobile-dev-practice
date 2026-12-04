package ua.kpi.substation.pw05.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ua.kpi.substation.pw05.logic.*

/**
 * ПЗ 19 — графіки та діаграми енергоспоживання на Canvas (без бібліотек):
 *  1) комбінований графік (стовпчики + лінія + ковзне середнє + середнє/пік) добового споживання,
 *     з вибором інтервалу (6/12/24 год), масштабуванням (щипок або кнопки) і підказками;
 *  2) стовпчикова діаграма потужності по фідерах; 3) кругова діаграма розподілу;
 *  4) лінійний графік «живої» потужності за останні 60 с. Дані — зі StateFlow (оновлюються щосекунди).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Lesson19Screen(vm: TelemetryViewModel = viewModel()) {
    val hourly by vm.hourly.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()

    var hours by remember { mutableIntStateOf(24) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableFloatStateOf(1f) }

    // дані обраного інтервалу (останні N годин) та підписи осі X
    val window = hourly.takeLast(hours)
    val labels = (hourly.size - window.size until hourly.size).map { "%02d".format(it) }
    val st = ChartMath.stats(window.slice(ChartMath.visibleRange(window.size, zoom, pan)))

    // живі дані
    val last = history.lastOrNull()
    val totalMw = last?.let { powerMw(it.values.getValue(SensorKind.CURRENT), it.values.getValue(SensorKind.VOLTAGE)) } ?: 0f
    val feeders = remember(last?.timeMs) { EnergyData.feeders(totalMw, ((last?.timeMs ?: 0L) / 1000L).toInt()) }
    val live = history.takeLast(60).map { powerMw(it.values.getValue(SensorKind.CURRENT), it.values.getValue(SensorKind.VOLTAGE)) }
    val palette = listOf(Color(0xFF1565C0), Color(0xFF2E7D32), Color(0xFFF9A825), Color(0xFF8E24AA), Color(0xFF00838F))

    LazyColumn(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item { ScreenTitle("Енергоспоживання ПС", "Графіки та діаграми на Compose Canvas · дані добової кривої симульовані") }

        item {
            SectionCard("Добове споживання, МВт (комбінований графік)") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(6, 12, 24).forEach { h ->
                        FilterChip(selected = hours == h, onClick = { hours = h; zoom = 1f; pan = 1f }, label = { Text("$h год") })
                    }
                    OutlinedButton(onClick = { zoom = (zoom * 1.5f).coerceAtMost(8f) }) { Text("+") }
                    OutlinedButton(onClick = { zoom = (zoom / 1.5f).coerceAtLeast(1f) }) { Text("−") }
                    OutlinedButton(onClick = { zoom = 1f; pan = 1f }) { Text("1:1") }
                }
                ValueChart(window, labels, "МВт", showBars = true, showLine = true, showMovingAvg = true, showStats = true,
                    zoom = zoom, pan = pan, onViewport = { z, p -> zoom = z; pan = p })
                Text("Масштаб ×${"%.1f".format(zoom)} · тап — підказка · щипок/перетягування — масштаб і зсув",
                    style = MaterialTheme.typography.labelSmall)
                if (st != null) Text(
                    "Середнє ${fmtAxis(st.avg)} МВт · пік ${fmtAxis(st.peak)} МВт · мін ${fmtAxis(st.min)} МВт · енергія ${fmtAxis(st.sum)} МВт·год",
                    style = MaterialTheme.typography.bodySmall)
                Legend(listOf("Споживання (стовпчики/лінія)" to Color(0xFF1565C0), "Ковзне середнє" to Color(0xFF2E7D32),
                    "Середнє" to Color(0xFF8E24AA), "Пік" to Color(0xFFC62828)))
            }
        }

        item {
            SectionCard("Потужність по фідерах, МВт (стовпчикова)") {
                ValueChart(feeders, EnergyData.feeders.map { it.take(5) }, "МВт", showBars = true, showLine = false,
                    barColor = Color(0xFF42A5F5))
                Text("Живе значення Σ = ${fmtAxis(totalMw)} МВт (розподіл по фідерах — симуляція)", style = MaterialTheme.typography.labelSmall)
            }
        }

        item {
            SectionCard("Розподіл по фідерах (кругова)") {
                PieChart(feeders, EnergyData.feeders, palette, "МВт")
                Legend(EnergyData.feeders.mapIndexed { i, n -> n to palette[i % palette.size] })
            }
        }

        item {
            SectionCard("Жива потужність, останні 60 с (лінійний)") {
                ValueChart(live, emptyList(), "МВт", showBars = false, showLine = true, lineColor = Color(0xFFEF6C00))
            }
        }
        item { Spacer(Modifier.size(8.dp)) }
    }
}

/** Легенда: кольорова крапка + підпис. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend(items: List<Pair<String, Color>>) {
    FlowRow(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items.forEach { (name, c) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.size(10.dp).background(c, CircleShape))
                Spacer(Modifier.width(4.dp))
                Text(name, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
