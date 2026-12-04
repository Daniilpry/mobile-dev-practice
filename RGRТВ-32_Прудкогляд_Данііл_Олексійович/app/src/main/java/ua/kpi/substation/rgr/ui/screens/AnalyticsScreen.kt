package ua.kpi.substation.rgr.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import ua.kpi.substation.rgr.ui.AnalyticsUiState
import ua.kpi.substation.rgr.ui.components.ChartSeries
import ua.kpi.substation.rgr.ui.components.LineChart
import ua.kpi.substation.rgr.ui.components.MetricTile
import ua.kpi.substation.rgr.ui.components.SectionCard
import ua.kpi.substation.rgr.ui.theme.StatusColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Завдання 5: аналітика режимів — завантаження, енергія, втрати, якість напруги, економічний режим. */
@Composable
fun AnalyticsScreen(state: AnalyticsUiState, onHours: (Int) -> Unit, onExport: () -> Unit) {
    val r = state.report
    val tf = SimpleDateFormat("HH:mm", Locale.getDefault())
    fun f(v: Double, d: Int = 1) = String.format(Locale.US, "%.${d}f", v)
    LazyColumn(Modifier.fillMaxSize().testTag("analytics"), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(1, 6, 12, 24).forEach { h -> FilterChip(state.hours == h, { onHours(h) }, { Text("$h год") }) }
            }
        }
        if (r == null) {
            item { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Text("Недостатньо даних для аналізу") } }
            return@LazyColumn
        }
        val pts = state.points
        val labels = if (pts.size > 4) (0..4).map { tf.format(Date(pts[it * (pts.size - 1) / 4].timestamp)) } else emptyList()
        item {
            SectionCard("Графік завантаження трансформаторів, %") {
                LineChart(listOf(ChartSeries("Т1", StatusColors.t1, pts.map { it.t1LoadPct.toFloat() }),
                    ChartSeries("Т2", StatusColors.t2, pts.map { it.t2LoadPct.toFloat() })),
                    xLabels = labels, yMin = 0f, limits = listOf(100f to StatusColors.alarm))
            }
        }
        item {
            SectionCard("Активна потужність секцій, МВт") {
                LineChart(listOf(ChartSeries("P С1", StatusColors.t1, pts.map { it.p1.toFloat() }),
                    ChartSeries("P С2", StatusColors.t2, pts.map { it.p2.toFloat() })), xLabels = labels, yMin = 0f)
            }
        }
        item {
            SectionCard("Показники за ${f(r.periodHours)} год (${r.points} зрізів)") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile("Енергія", f(r.energyMwh), "МВт·год", modifier = Modifier.weight(1f))
                    MetricTile("cos φ сер.", f(r.avgPowerFactor, 3), "", modifier = Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile("U в ±5 %", f(r.voltageWithin5Pct * 100), "%", modifier = Modifier.weight(1f))
                    MetricTile("U в ±10 %", f(r.voltageWithin10Pct * 100), "%",
                        if (r.voltageWithin10Pct >= 0.95) StatusColors.normal else StatusColors.alarm, Modifier.weight(1f))
                }
            }
        }
        r.transformers.forEach { t ->
            item {
                SectionCard("Т${t.id}: завантаження та втрати") {
                    Text("Середнє ${f(t.avgLoadPct)} %, максимум ${f(t.peakLoadPct)} % о ${tf.format(Date(t.peakTime))}")
                    Text("Коефіцієнт заповнення графіка Kзп = ${f(t.fillFactor, 3)}")
                    Text("Втрати енергії ΔW = ${f(t.lossesMwh, 3)} МВт·год; час перевантаження ${f(t.overloadHours, 2)} год")
                    Text("Максимальна температура масла ${f(t.maxOilC)} °C")
                }
            }
        }
        item {
            SectionCard("Економічний режим трансформаторів") {
                Text("S_ек = Sном·√(2·P0/Pк) = 25·√(2·25/120) = ${f(r.economicThresholdMva, 2)} МВА")
                Text("Частка часу з S < S_ек при двох Т у роботі: ${f(r.lowLoadShare * 100)} %")
                Text("Можлива економія втрат: ${f(r.possibleSavingMwh, 3)} МВт·год за період")
            }
        }
        item {
            SectionCard("Рекомендації") {
                r.recommendations.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
            }
        }
        item {
            Button(onClick = onExport, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.FileDownload, null); Text("  Експорт у CSV")
            }
        }
    }
}
