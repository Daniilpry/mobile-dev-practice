package ua.kpi.substation.pw01.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ua.kpi.substation.pw01.logic.LoadStatus
import ua.kpi.substation.pw01.logic.SubstationCalculator
import ua.kpi.substation.pw01.logic.SubstationResult

/**
 * Практичне заняття №2 — проєкт для предметної галузі енергетики.
 * Введення параметрів (U, I, cosφ, номінальна потужність) та розрахунок
 * потужностей і завантаження трансформатора. Логіка винесена в SubstationCalculator.
 */
@Composable
fun Lesson2Screen() {
    var voltage by rememberSaveable { mutableStateOf("110") }
    var current by rememberSaveable { mutableStateOf("120") }
    var cosPhi by rememberSaveable { mutableStateOf("0.92") }
    var rated by rememberSaveable { mutableStateOf("25000") }
    var result by remember { mutableStateOf<SubstationResult?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Розрахунок параметрів підстанції", style = MaterialTheme.typography.titleLarge)

        NumberField("Напруга U, кВ", voltage) { voltage = it }
        NumberField("Струм I, А", current) { current = it }
        NumberField("Коефіцієнт потужності cosφ (0…1)", cosPhi) { cosPhi = it }
        NumberField("Номінальна потужність трансформатора, кВА", rated) { rated = it }

        Button(onClick = {
            val u = SubstationCalculator.parsePositive(voltage)
            val i = SubstationCalculator.parsePositive(current)
            val c = SubstationCalculator.parsePositive(cosPhi)
            val r = SubstationCalculator.parsePositive(rated)
            if (u == null || i == null || c == null || r == null || c > 1.0) {
                error = "Усі поля мають бути додатними числами; cosφ — від 0 до 1."
                result = null
            } else {
                error = null
                result = SubstationCalculator.calculate(u, i, c, r)
            }
        }) { Text("Розрахувати") }

        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        result?.let { ResultCard(it) }
    }
}

@Composable
private fun NumberField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) },
        singleLine = true, modifier = Modifier.fillMaxWidth(),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Decimal)
    )
}

@Composable
private fun ResultCard(r: SubstationResult) {
    val color = when (r.status) {
        LoadStatus.NORMAL -> MaterialTheme.colorScheme.tertiary
        LoadStatus.WARNING -> MaterialTheme.colorScheme.secondary
        LoadStatus.OVERLOAD -> MaterialTheme.colorScheme.error
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Повна потужність S: %.0f кВА".format(r.apparentKva))
            Text("Активна потужність P: %.0f кВт".format(r.activeKw))
            Text("Реактивна потужність Q: %.0f квар".format(r.reactiveKvar))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Завантаження: %.1f %%  — ".format(r.loadPercent))
                Text(r.status.label, color = color, style = MaterialTheme.typography.titleSmall)
            }
            LinearProgressIndicator(
                progress = { (r.loadPercent / 100.0).toFloat().coerceIn(0f, 1f) },
                color = color, modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
