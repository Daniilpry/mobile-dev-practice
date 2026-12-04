package ua.kpi.substation.rgr.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import ua.kpi.substation.rgr.domain.AutomationSettings
import ua.kpi.substation.rgr.domain.Scenario
import ua.kpi.substation.rgr.ui.AutomationUiState
import ua.kpi.substation.rgr.ui.components.SectionCard
import ua.kpi.substation.rgr.ui.theme.StatusColors
import java.util.Locale
import kotlin.math.roundToInt

/** Завдання 3: автоматичне керування (АВР, АРН/РПН), уставки та імітація аварійних режимів. */
@Composable
fun AutomationScreen(
    state: AutomationUiState,
    onEdit: ((AutomationSettings) -> AutomationSettings) -> Unit,
    onSave: () -> Unit,
    onReset: () -> Unit,
    onScenario: ((Scenario) -> Scenario) -> Unit,
    onTap: (Int, Int) -> Unit
) {
    val d = state.draft
    LazyColumn(Modifier.fillMaxSize().testTag("automation"), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            SectionCard("Стан автоматики") {
                val st = state.status
                if (st == null) Text("Очікування телеметрії…")
                else (st.abr + st.rpn).forEach { line ->
                    val color = when {
                        "спрацював" in line || "перемикання" in line -> StatusColors.warning
                        "пуск" in line || "поза зоною" in line || "знеструм" in line -> StatusColors.alarm
                        else -> StatusColors.normal
                    }
                    Text("• $line", color = color, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        item {
            SectionCard("АВР секцій 10 кВ", trailing = { Switch(d.abrEnabled, { v -> onEdit { it.copy(abrEnabled = v) } }, Modifier.testTag("abrSwitch")) }) {
                Text("При зникненні напруги на секції (U < уставки) і наявності напруги на сусідній секції після витримки часу " +
                    "вимикається ввід Q3/Q4 і вмикається секційний вимикач QB.", style = MaterialTheme.typography.bodySmall)
                SettingSlider("Уставка пуску", d.abrUndervoltageKv, 3.0..9.0, 0.5, "кВ") { v -> onEdit { it.copy(abrUndervoltageKv = v) } }
                SettingSlider("Витримка часу", d.abrDelaySec.toDouble(), 1.0..15.0, 1.0, "с") { v -> onEdit { it.copy(abrDelaySec = v.roundToInt()) } }
            }
        }
        item {
            SectionCard("АРН — регулювання напруги РПН", trailing = { Switch(d.rpnEnabled, { v -> onEdit { it.copy(rpnEnabled = v) } }) }) {
                SettingSlider("Уставка напруги", d.rpnSetpointKv, 9.8..10.8, 0.05, "кВ") { v -> onEdit { it.copy(rpnSetpointKv = v) } }
                SettingSlider("Зона нечутливості ±", d.rpnDeadbandKv, 0.05..0.5, 0.05, "кВ") { v -> onEdit { it.copy(rpnDeadbandKv = v) } }
                SettingSlider("Витримка часу", d.rpnDelaySec.toDouble(), 2.0..30.0, 1.0, "с") { v -> onEdit { it.copy(rpnDelaySec = v.roundToInt()) } }
                HorizontalDivider()
                Text("Ручне керування РПН", style = MaterialTheme.typography.labelLarge)
                for (t in 1..2) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Т$t: відпайка ${state.taps.getOrElse(t - 1) { 0 }}", Modifier.weight(1f))
                    OutlinedButton(onClick = { onTap(t, -1) }) { Text("−") }
                    Spacer(Modifier.width(6.dp))
                    OutlinedButton(onClick = { onTap(t, +1) }) { Text("+") }
                }
            }
        }
        item {
            SectionCard("Уставки сигналізації") {
                SettingSlider("Umin", d.uMinKv, 9.0..10.2, 0.05, "кВ") { v -> onEdit { it.copy(uMinKv = v) } }
                SettingSlider("Umax", d.uMaxKv, 10.4..11.5, 0.05, "кВ") { v -> onEdit { it.copy(uMaxKv = v) } }
                SettingSlider("Перевантаження", d.overloadPercent, 80.0..140.0, 5.0, "%") { v -> onEdit { it.copy(overloadPercent = v) } }
                SettingSlider("Температура масла", d.oilTempMaxC, 60.0..105.0, 1.0, "°C") { v -> onEdit { it.copy(oilTempMaxC = v) } }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onSave, enabled = state.dirty, modifier = Modifier.testTag("saveSettings")) { Text("Зберегти уставки") }
                    OutlinedButton(onClick = onReset, enabled = state.dirty) { Text("Скасувати") }
                }
            }
        }
        item {
            SectionCard("Імітація режимів (навчальний стенд)") {
                val sc = state.scenario
                ToggleRow("Напруга на лінії W1", sc.line1Present) { v -> onScenario { it.copy(line1Present = v) } }
                ToggleRow("Напруга на лінії W2", sc.line2Present) { v -> onScenario { it.copy(line2Present = v) } }
                ToggleRow("Втрата зв'язку зі SCADA", sc.linkFailure) { v -> onScenario { it.copy(linkFailure = v) } }
                SettingSlider("Коефіцієнт навантаження", sc.loadMultiplier, 0.4..1.8, 0.1, "×", commitOnRelease = true) { v ->
                    onScenario { it.copy(loadMultiplier = v) }
                }
                FilledTonalButton(onClick = { onScenario { Scenario() } }) { Text("Нормальний режим") }
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f)); Switch(value, onChange)
    }
}

/**
 * Повзунок уставки. При [commitOnRelease] значення передається лише після відпускання повзунка
 * (щоб не надсилати десятки команд на сервер під час перетягування).
 */
@Composable
private fun SettingSlider(
    label: String, value: Double, range: ClosedFloatingPointRange<Double>, step: Double, unit: String,
    commitOnRelease: Boolean = false, onChange: (Double) -> Unit
) {
    var local by remember(value) { mutableDoubleStateOf(value) }
    Column {
        Row {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text(String.format(Locale.US, if (step < 1) "%.2f %s" else "%.0f %s", local, unit), style = MaterialTheme.typography.bodyMedium)
        }
        val steps = (((range.endInclusive - range.start) / step).roundToInt() - 1).coerceAtLeast(0)
        Slider(
            value = local.toFloat(),
            onValueChange = { v ->
                local = (Math.round(v / step) * step).let { (it * 1000).roundToInt() / 1000.0 }
                if (!commitOnRelease) onChange(local)
            },
            onValueChangeFinished = { if (commitOnRelease) onChange(local) },
            valueRange = range.start.toFloat()..range.endInclusive.toFloat(),
            steps = steps
        )
    }
}
