package ua.kpi.substation.rgr.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import ua.kpi.substation.rgr.domain.AlarmLogic
import ua.kpi.substation.rgr.domain.AutomationSettings
import ua.kpi.substation.rgr.domain.SectionTelemetry
import ua.kpi.substation.rgr.domain.Severity
import ua.kpi.substation.rgr.domain.TransformerTelemetry
import ua.kpi.substation.rgr.ui.MonitoringUiState
import ua.kpi.substation.rgr.ui.components.ChartSeries
import ua.kpi.substation.rgr.ui.components.LineChart
import ua.kpi.substation.rgr.ui.components.LoadBar
import ua.kpi.substation.rgr.ui.components.MetricTile
import ua.kpi.substation.rgr.ui.components.SectionCard
import ua.kpi.substation.rgr.ui.theme.StatusColors
import java.util.Locale
import kotlin.math.abs

private fun f(v: Double, d: Int = 2) = String.format(Locale.US, "%.${d}f", v)

/** Завдання 1: моніторинг режимних параметрів підстанції в реальному часі. */
@Composable
fun MonitoringScreen(state: MonitoringUiState) {
    val tel = state.telemetry
    if (tel == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(); Spacer(Modifier.height(8.dp)); Text("Отримання телеметрії…")
            }
        }
        return
    }
    val s = state.settings
    var chart by rememberSaveable { mutableIntStateOf(0) }
    LazyColumn(Modifier.fillMaxSize().testTag("monitoring"), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            SectionCard("Живлення 110 кВ і частота") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile("W1", f(tel.line1Kv, 1), "кВ", if (tel.line1Kv > 1) StatusColors.normal else StatusColors.alarm, Modifier.weight(1f))
                    MetricTile("W2", f(tel.line2Kv, 1), "кВ", if (tel.line2Kv > 1) StatusColors.normal else StatusColors.alarm, Modifier.weight(1f))
                    val df = abs(tel.frequencyHz - 50.0)
                    MetricTile("f", f(tel.frequencyHz, 3), "Гц", if (df > s.frequencyDeviationHz) StatusColors.warning else StatusColors.normal, Modifier.weight(1f))
                }
            }
        }
        items(tel.sections.size) { i -> SectionBlock(tel.sections[i], s) }
        items(tel.transformers.size) { i -> TransformerBlock(tel.transformers[i], s) }
        item {
            SectionCard("Тренд за ${state.history.size * 2} с") {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Напруга", "Потужність", "Завантаження").forEachIndexed { i, l ->
                        FilterChip(selected = chart == i, onClick = { chart = i }, label = { Text(l) })
                    }
                }
                val h = state.history
                when (chart) {
                    0 -> LineChart(
                        listOf(ChartSeries("U С1", StatusColors.t1, h.map { it.section(1).voltageKv.toFloat() }),
                            ChartSeries("U С2", StatusColors.t2, h.map { it.section(2).voltageKv.toFloat() })),
                        limits = listOf(s.uMinKv.toFloat() to StatusColors.warning, s.uMaxKv.toFloat() to StatusColors.warning,
                            s.rpnSetpointKv.toFloat() to StatusColors.normal), unit = "кВ")
                    1 -> LineChart(
                        listOf(ChartSeries("P С1", StatusColors.t1, h.map { it.section(1).activeMw.toFloat() }),
                            ChartSeries("P С2", StatusColors.t2, h.map { it.section(2).activeMw.toFloat() })), yMin = 0f, unit = "МВт")
                    else -> LineChart(
                        listOf(ChartSeries("Т1", StatusColors.t1, h.map { it.transformer(1).loadPercent.toFloat() }),
                            ChartSeries("Т2", StatusColors.t2, h.map { it.transformer(2).loadPercent.toFloat() })),
                        limits = listOf(s.overloadPercent.toFloat() to StatusColors.alarm), yMin = 0f, unit = "%")
                }
            }
        }
    }
}

@Composable
private fun SectionBlock(sec: SectionTelemetry, s: AutomationSettings) {
    val title = "Секція С${sec.section} 10 кВ" + (sec.suppliedBy?.let { " · живлення від Т$it" } ?: " · ЗНЕСТРУМЛЕНА")
    SectionCard(title, trailing = {
        Text(if (sec.energized) "під напругою" else "без напруги", style = MaterialTheme.typography.labelMedium,
            color = if (sec.energized) StatusColors.energized else StatusColors.alarm)
    }) {
        val uSev = if (!sec.energized) Severity.ALARM else AlarmLogic.voltageSeverity(sec.voltageKv, s)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricTile("U", f(sec.voltageKv), "кВ", StatusColors.of(uSev), Modifier.weight(1f))
            MetricTile("I", f(sec.currentA, 0), "А", StatusColors.normal, Modifier.weight(1f))
            MetricTile("cos φ", f(sec.powerFactor, 2), "", if (sec.powerFactor in 0.01..0.89) StatusColors.warning else StatusColors.normal, Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricTile("P", f(sec.activeMw), "МВт", StatusColors.normal, Modifier.weight(1f))
            MetricTile("Q", f(sec.reactiveMvar), "Мвар", StatusColors.normal, Modifier.weight(1f))
            val dev = if (sec.energized) (sec.voltageKv - 10.0) / 10.0 * 100 else -100.0
            MetricTile("δU", f(dev, 1), "%", StatusColors.of(uSev), Modifier.weight(1f))
        }
    }
}

@Composable
private fun TransformerBlock(t: TransformerTelemetry, s: AutomationSettings) {
    SectionCard("Трансформатор Т${t.id} ТРДН-25000/110", trailing = {
        Text(if (t.energized) "у роботі" else "відключений", style = MaterialTheme.typography.labelMedium,
            color = if (t.energized) StatusColors.normal else StatusColors.off)
    }) {
        val sev = AlarmLogic.loadSeverity(t.loadPercent, s)
        Text("Завантаження ${f(t.loadPercent, 1)} % (${f(t.loadMva)} МВА)", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(4.dp))
        LoadBar(t.loadPercent, s.overloadPercent, StatusColors.of(sev))
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricTile("Масло", f(t.oilTempC, 1), "°C", if (t.oilTempC > s.oilTempMaxC) StatusColors.alarm else StatusColors.normal, Modifier.weight(1f))
            MetricTile("РПН", (if (t.tap > 0) "+" else "") + t.tap, "відп.", StatusColors.normal, Modifier.weight(1f))
        }
        Spacer(Modifier.padding(2.dp))
    }
}
