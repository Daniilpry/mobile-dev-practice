package ua.kpi.substation.pw04.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ua.kpi.substation.pw04.logic.AlarmLevel
import ua.kpi.substation.pw04.logic.Snapshot
import ua.kpi.substation.pw04.logic.Telemetry

/** ПЗ 13: потік телеметрії підстанції (Flow + Coroutines, StateFlow, скасування, catch/retry). */
@Composable
fun Lesson13Screen(vm: TelemetryViewModel = viewModel()) {
    // collectAsStateWithLifecycle збирає StateFlow лише коли екран у стані STARTED.
    val ui by vm.ui.collectAsStateWithLifecycle()
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 8.dp)) {
        ScreenTitle("Телеметрія підстанції", "Flow + Coroutines: напруга (hot) • струм • температура → combine")
        val cur = ui.current
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Metric("Напруга", cur?.voltageKv?.let { "$it кВ" } ?: "—", Modifier.weight(1f))
            Metric("Струм", cur?.currentA?.let { "$it А" } ?: "—", Modifier.weight(1f))
            Metric("Темп. масла", cur?.tempC?.let { "$it °C" } ?: "—", Modifier.weight(1f))
        }
        LevelCard(cur, ui.running, ui.failures)
        Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (ui.running) OutlinedButton(onClick = vm::stop, modifier = Modifier.weight(1f)) { Text("Зупинити") }
            else Button(onClick = vm::start, modifier = Modifier.weight(1f)) { Text("Запустити") }
            OutlinedButton(onClick = vm::injectFailure, enabled = ui.running, modifier = Modifier.weight(1f)) { Text("Збій датчика") }
        }
        ui.fatalError?.let { Text("Потік завершився помилкою: $it", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp)) }
        Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Column(Modifier.padding(12.dp)) {
                Text("Температура (останні ${ui.history.size} відліків)", style = MaterialTheme.typography.titleSmall)
                TempChart(ui.history, Modifier.fillMaxWidth().height(130.dp).padding(top = 6.dp))
            }
        }
        Card(Modifier.fillMaxWidth().padding(16.dp, 8.dp)) {
            Column(Modifier.padding(12.dp)) {
                Text("Журнал подій", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                if (ui.log.isEmpty()) Text("—", style = MaterialTheme.typography.bodySmall)
                ui.log.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 2.dp)) }
            }
        }
    }
}

@Composable
private fun Metric(title: String, value: String, modifier: Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(10.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}

/** Картка зведеного стану: рівень небезпеки, потужність S, кількість збоїв. */
@Composable
private fun LevelCard(s: Snapshot?, running: Boolean, failures: Int) {
    val color = when (s?.level) {
        AlarmLevel.ALARM -> Color(0xFFC62828)
        AlarmLevel.WARNING -> Color(0xFFF9A825)
        else -> Color(0xFF2E7D32)
    }
    Card(Modifier.fillMaxWidth().padding(16.dp, 8.dp), colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.15f))) {
        Column(Modifier.padding(12.dp)) {
            Text("Стан: ${s?.level?.label ?: "очікування даних…"}", color = color, fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium)
            Text("Повна потужність S = √3·U·I: ${s?.apparentMva?.let { String.format("%.1f", it) } ?: "—"} МВА",
                style = MaterialTheme.typography.bodyMedium)
            Text("Збір: ${if (running) "активний" else "зупинено"} • збоїв/повторів: $failures",
                style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Лінійний графік температури з порогами попередження/аварії. */
@Composable
private fun TempChart(history: List<Snapshot>, modifier: Modifier) {
    val line = MaterialTheme.colorScheme.primary
    Canvas(modifier) {
        val lo = 30.0; val hi = 100.0
        fun y(v: Double) = (size.height * (1 - (v - lo) / (hi - lo))).toFloat()
        drawLine(Color(0xFFF9A825), Offset(0f, y(Telemetry.TEMP_WARN)), Offset(size.width, y(Telemetry.TEMP_WARN)), 2f)
        drawLine(Color(0xFFC62828), Offset(0f, y(Telemetry.TEMP_ALARM)), Offset(size.width, y(Telemetry.TEMP_ALARM)), 2f)
        if (history.size < 2) return@Canvas
        val path = Path()
        history.forEachIndexed { i, s ->
            val x = size.width * i / 29f
            if (i == 0) path.moveTo(x, y(s.tempC)) else path.lineTo(x, y(s.tempC))
        }
        drawPath(path, line, style = Stroke(4f))
    }
}
