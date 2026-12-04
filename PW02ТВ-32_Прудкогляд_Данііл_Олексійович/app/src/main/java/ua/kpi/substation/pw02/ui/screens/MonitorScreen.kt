package ua.kpi.substation.pw02.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ua.kpi.substation.pw02.ui.components.MetricTile
import ua.kpi.substation.pw02.ui.components.ScreenScaffold
import ua.kpi.substation.pw02.ui.components.SectionCard
import ua.kpi.substation.pw02.ui.components.Sparkline
import ua.kpi.substation.pw02.ui.components.StatusBadge
import ua.kpi.substation.pw02.ui.fmt1
import ua.kpi.substation.pw02.ui.statusColor
import ua.kpi.substation.pw02.viewmodel.MonitorUiState
import ua.kpi.substation.pw02.viewmodel.MonitoringViewModel

/**
 * Розділ ПЗ 7: «реактивний» екран моніторингу. Екран не містить логіки — він лише відображає
 * один з трьох станів [MonitorUiState] (Loading / Error / Success) та передає дії у ViewModel.
 */
@Composable
fun MonitorScreen(viewModel: MonitoringViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val events by viewModel.events.collectAsStateWithLifecycle()

    ScreenScaffold(title = "Моніторинг: ${viewModel.station.name}", onBack = onBack) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(Modifier.widthIn(max = 640.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (val s = state) {
                    MonitorUiState.Loading -> LoadingBlock()
                    is MonitorUiState.Error -> ErrorBlock(s.message, onRetry = viewModel::start)
                    is MonitorUiState.Success -> {
                        SuccessBlock(s)
                        Controls(s, viewModel)
                    }
                }
                EventLog(events)
            }
        }
    }
}

/** Стан «Завантаження»: індикатор під час підключення до RTU. */
@Composable
private fun LoadingBlock() {
    Column(Modifier.fillMaxWidth().padding(48.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CircularProgressIndicator()
        Text("Підключення до телеметрії…")
    }
}

/** Стан «Помилка»: повідомлення та кнопка повтору. */
@Composable
private fun ErrorBlock(message: String, onRetry: () -> Unit) {
    SectionCard("Помилка зв'язку") {
        Text(message, color = MaterialTheme.colorScheme.error)
        Button(onClick = onRetry) { Text("Повторити підключення") }
    }
}

/** Стан «Успіх»: статус, показники, завантаження та графіки останніх вимірювань. */
@Composable
private fun SuccessBlock(s: MonitorUiState.Success) {
    val color = statusColor(s.status)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(if (s.running) "Онлайн · оновлення щосекунди" else "Пауза", style = MaterialTheme.typography.bodyMedium)
        StatusBadge(s.status)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MetricTile("Напруга", fmt1(s.reading.voltageKv), "кВ", Modifier.weight(1f))
        MetricTile("Струм", fmt1(s.reading.currentA), "А", Modifier.weight(1f))
        MetricTile("Температура", fmt1(s.reading.temperatureC), "°C", Modifier.weight(1f), accent = color)
    }
    SectionCard("Завантаження трансформатора: ${fmt1(s.loadPercent)} %") {
        LinearProgressIndicator(progress = { (s.loadPercent / 120.0).coerceIn(0.0, 1.0).toFloat() },
            modifier = Modifier.fillMaxWidth(), color = color)
    }
    SectionCard("Температура, °C (останні ${s.history.size} вимірювань)") {
        Sparkline(s.history.map { it.temperatureC }, color)
    }
    SectionCard("Струм, А") {
        Sparkline(s.history.map { it.currentA }, MaterialTheme.colorScheme.primary)
    }
}

/** Кнопки керування: пауза/продовження, імітація навантаження, імітація збою зв'язку. */
@Composable
private fun Controls(s: MonitorUiState.Success, vm: MonitoringViewModel) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { if (s.running) vm.pause() else vm.start() }, modifier = Modifier.weight(1f)) {
            Text(if (s.running) "Пауза" else "Продовжити")
        }
        OutlinedButton(onClick = vm::toggleStress, modifier = Modifier.weight(1f)) {
            Text(if (s.stress) "Зняти навантаж." else "Перегрів")
        }
        OutlinedButton(onClick = vm::simulateLinkFailure, modifier = Modifier.weight(1f)) { Text("Збій") }
    }
}

/** Журнал подій: зміни статусу та дії оператора. */
@Composable
private fun EventLog(events: List<String>) {
    SectionCard("Журнал подій") {
        if (events.isEmpty()) Text("Подій поки немає", color = MaterialTheme.colorScheme.onSurfaceVariant)
        events.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}
