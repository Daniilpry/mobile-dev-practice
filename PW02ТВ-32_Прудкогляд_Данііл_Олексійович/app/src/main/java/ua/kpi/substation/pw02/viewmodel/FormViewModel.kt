package ua.kpi.substation.pw02.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ua.kpi.substation.pw02.data.MeasurementRepository
import ua.kpi.substation.pw02.logic.Field
import ua.kpi.substation.pw02.logic.FormInput
import ua.kpi.substation.pw02.logic.MeasurementValidator
import ua.kpi.substation.pw02.logic.ValidationResult

/** Єдиний незмінний стан форми (UDF: UI лише відображає цей об'єкт і надсилає події у ViewModel). */
data class FormUiState(
    val input: FormInput,
    val validation: ValidationResult,
    val touched: Set<Field> = emptySet(),
    val submitted: Boolean = false,
    val isSaving: Boolean = false,
    val saveError: String? = null,
    /** Текст для Snackbar після успішного збереження; не null — сигнал UI повернутись у меню. */
    val savedMessage: String? = null
) {
    /** Помилки, які слід показати прямо зараз. */
    val visibleErrors: Map<Field, String>
        get() = MeasurementValidator.visibleErrors(validation, touched, submitted)
}

/**
 * ViewModel форми реєстрації вимірювання (ПЗ 6 + MVVM).
 * Валідацію виконує [MeasurementValidator], збереження — [MeasurementRepository];
 * ViewModel лише поєднує їх і керує станом (введення → перевірка → «завантаження» → результат).
 */
class FormViewModel(
    private val repository: MeasurementRepository,
    initialStationId: String,
    private val saveDelayMs: Long = 700L
) : ViewModel() {

    private val _state = MutableStateFlow(initialState(FormInput(stationId = initialStationId)))
    val state: StateFlow<FormUiState> = _state.asStateFlow()

    private fun initialState(input: FormInput) = FormUiState(input, MeasurementValidator.validate(input))

    /** Єдина точка зміни введення: оновлює поле, позначає його як торкнуте та перераховує валідацію. */
    private fun edit(field: Field?, transform: (FormInput) -> FormInput) = _state.update { s ->
        val input = transform(s.input)
        s.copy(
            input = input,
            validation = MeasurementValidator.validate(input),
            touched = if (field != null) s.touched + field else s.touched,
            saveError = null
        )
    }

    fun onStation(id: String) = edit(null) { it.copy(stationId = id) }
    fun onVoltage(v: String) = edit(Field.VOLTAGE) { it.copy(voltage = v) }
    fun onCurrent(v: String) = edit(Field.CURRENT) { it.copy(current = v) }
    fun onTemperature(v: String) = edit(Field.TEMPERATURE) { it.copy(temperature = v) }
    fun onComment(v: String) = edit(Field.COMMENT) { it.copy(comment = v) }

    /** Очищення форми (кнопка «Скинути»). */
    fun reset() = _state.update { initialState(FormInput(stationId = it.input.stationId)) }

    /** UI підтвердив, що показав повідомлення про збереження. */
    fun consumeSaved() = _state.update { it.copy(savedMessage = null) }

    /** Натискання «Зберегти»: валідація → стан завантаження → запис у Room → результат. */
    fun submit() {
        val current = _state.value
        if (current.isSaving) return
        val draft = current.validation.draft
        if (!current.validation.isValid || draft == null) {
            _state.update { it.copy(submitted = true) }   // показати всі помилки
            return
        }
        _state.update { it.copy(submitted = true, isSaving = true, saveError = null) }
        viewModelScope.launch {
            try {
                delay(saveDelayMs)               // імітація обробки на сервері (стан завантаження)
                val id = repository.add(draft)
                _state.update {
                    initialState(FormInput(stationId = draft.station.id))
                        .copy(savedMessage = "Збережено вимірювання №$id (${draft.station.name})")
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(isSaving = false, saveError = "Не вдалося зберегти: ${e.message}") }
            }
        }
    }
}
