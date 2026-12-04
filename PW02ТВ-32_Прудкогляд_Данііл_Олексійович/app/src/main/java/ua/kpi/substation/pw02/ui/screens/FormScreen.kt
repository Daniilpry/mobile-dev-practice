package ua.kpi.substation.pw02.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ua.kpi.substation.pw02.logic.Field
import ua.kpi.substation.pw02.logic.MeasurementValidator
import ua.kpi.substation.pw02.logic.Stations
import ua.kpi.substation.pw02.ui.components.ScreenScaffold
import ua.kpi.substation.pw02.ui.components.SectionCard
import ua.kpi.substation.pw02.ui.components.StationSelector
import ua.kpi.substation.pw02.viewmodel.FormUiState
import ua.kpi.substation.pw02.viewmodel.FormViewModel

/**
 * Розділ ПЗ 6: форма реєстрації вимірювання. Екран «stateful»: підписується на StateFlow ViewModel
 * і передає вниз лише дані та лямбди. Після успішного збереження викликає [onSaved] з повідомленням
 * (воно повертається у головне меню через back stack).
 */
@Composable
fun FormScreen(viewModel: FormViewModel, onBack: () -> Unit, onSaved: (String) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    // Успішне збереження → повідомити навігацію й «спожити» подію
    LaunchedEffect(state.savedMessage) {
        state.savedMessage?.let { onSaved(it); viewModel.consumeSaved() }
    }

    ScreenScaffold(title = "Реєстрація вимірювання", onBack = onBack) { padding ->
        // Центрований стовпець обмеженої ширини: на планшеті форма не розтягується на весь екран
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            FormContent(state, viewModel, Modifier.widthIn(max = 560.dp).fillMaxWidth())
        }
    }
}

/** Вміст форми (без залежності від навігації) — окрема функція для повторного використання/тестування. */
@Composable
private fun FormContent(state: FormUiState, vm: FormViewModel, modifier: Modifier = Modifier) {
    val station = Stations.byId(state.input.stationId)
    val errors = state.visibleErrors
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard("Підстанція") {
            StationSelector(selectedId = state.input.stationId, onSelect = { it?.let(vm::onStation) })
        }
        SectionCard("Параметри вимірювання") {
            NumberField("Напруга", state.input.voltage, "кВ", vm::onVoltage,
                errors[Field.VOLTAGE], MeasurementValidator.hint(Field.VOLTAGE, station), !state.isSaving)
            // Row: струм і температура поруч (логічне групування елементів)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField("Струм", state.input.current, "А", vm::onCurrent,
                    errors[Field.CURRENT], MeasurementValidator.hint(Field.CURRENT, station), !state.isSaving, Modifier.weight(1f))
                NumberField("Температура", state.input.temperature, "°C", vm::onTemperature,
                    errors[Field.TEMPERATURE], MeasurementValidator.hint(Field.TEMPERATURE, station), !state.isSaving, Modifier.weight(1f))
            }
            OutlinedTextField(
                value = state.input.comment, onValueChange = vm::onComment, enabled = !state.isSaving,
                label = { Text("Коментар") }, placeholder = { Text("Наприклад: плановий обхід") },
                isError = errors[Field.COMMENT] != null,
                supportingText = { Text(errors[Field.COMMENT] ?: MeasurementValidator.hint(Field.COMMENT, station)) },
                modifier = Modifier.fillMaxWidth()
            )
        }
        WarningsCard(state)
        state.saveError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        // Кнопки: «Скинути» та «Зберегти» (із індикатором завантаження)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = vm::reset, enabled = !state.isSaving, modifier = Modifier.weight(1f)) { Text("Скинути") }
            Button(onClick = vm::submit, enabled = !state.isSaving, modifier = Modifier.weight(2f)) {
                if (state.isSaving) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    Text("  Збереження…")
                } else Text("Зберегти вимірювання")
            }
        }
    }
}

/** Повторно використовуване числове поле: підказка (helper) або помилка під полем, одиниця виміру як суфікс. */
@Composable
private fun NumberField(
    label: String, value: String, unit: String, onChange: (String) -> Unit,
    error: String?, hint: String, enabled: Boolean, modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value, onValueChange = onChange, enabled = enabled, singleLine = true,
        label = { Text(label) }, suffix = { Text(unit) }, placeholder = { Text("0") },
        isError = error != null,
        supportingText = { Text(error ?: hint) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier.fillMaxWidth()
    )
}

/** Картка попереджень (бізнес-логіка: значення допустимі, але виходять за норму). */
@Composable
private fun WarningsCard(state: FormUiState) {
    val warnings = state.validation.warnings
    if (warnings.isEmpty()) return
    SectionCard("Попередження (збереження можливе)") {
        warnings.forEach { Text("• $it", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
    }
}
