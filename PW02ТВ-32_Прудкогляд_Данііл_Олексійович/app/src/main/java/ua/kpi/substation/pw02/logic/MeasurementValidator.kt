package ua.kpi.substation.pw02.logic

/** Поля форми (потрібні, щоб показувати помилку лише для «торкнутих» полів). */
enum class Field { VOLTAGE, CURRENT, TEMPERATURE, COMMENT }

/** Сирі рядки, введені користувачем у формі. */
data class FormInput(
    val stationId: String = Stations.all.first().id,
    val voltage: String = "",
    val current: String = "",
    val temperature: String = "",
    val comment: String = ""
)

/** Чернетка вимірювання після успішної валідації (вже з числами). */
data class MeasurementDraft(val station: Station, val reading: Reading, val comment: String)

/** Результат валідації: помилки по полях, попередження (не блокують збереження) і чернетка, якщо все гаразд. */
data class ValidationResult(
    val errors: Map<Field, String>,
    val warnings: List<String>,
    val draft: MeasurementDraft?
) {
    val isValid: Boolean get() = errors.isEmpty() && draft != null
}

/**
 * Валідація форми реєстрації вимірювання (ПЗ 6). Усі правила — тут, а не в UI,
 * тому їх покривають unit-тести без запуску емулятора.
 */
object MeasurementValidator {
    const val MAX_VOLTAGE_KV = 800.0
    const val MAX_CURRENT_A = 3000.0
    const val MIN_TEMP_C = -50.0
    const val MAX_TEMP_C = 150.0
    const val MAX_COMMENT = 80

    /** Підказки (helper text) під полями — показуються, поки немає помилки. */
    fun hint(field: Field, station: Station): String = when (field) {
        Field.VOLTAGE -> "Номінал ${station.nominalKv.toInt()} кВ, допустимо 0,1…${MAX_VOLTAGE_KV.toInt()} кВ"
        Field.CURRENT -> "Номінальний ${station.nominalCurrentA.toInt()} А, допустимо 0…${MAX_CURRENT_A.toInt()} А"
        Field.TEMPERATURE -> "Допустимо ${MIN_TEMP_C.toInt()}…${MAX_TEMP_C.toInt()} °C, норма до 80 °C"
        Field.COMMENT -> "Необов'язково, до $MAX_COMMENT символів"
    }

    /** Розбір числа: допускає кому як десятковий роздільник і пробіли по краях; NaN/∞ відкидаються. */
    fun parseNumber(text: String): Double? =
        text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

    private fun checkRange(text: String, min: Double, max: Double, unit: String, minInclusive: Boolean = true): String? {
        if (text.isBlank()) return "Поле обов'язкове"
        val v = parseNumber(text) ?: return "Введіть число (наприклад, 110,5)"
        val tooLow = if (minInclusive) v < min else v <= min
        if (tooLow || v > max) return "Значення поза діапазоном $min…$max $unit"
        return null
    }

    fun validateVoltage(text: String): String? = checkRange(text, 0.1, MAX_VOLTAGE_KV, "кВ")
    fun validateCurrent(text: String): String? = checkRange(text, 0.0, MAX_CURRENT_A, "А")
    fun validateTemperature(text: String): String? = checkRange(text, MIN_TEMP_C, MAX_TEMP_C, "°C")
    fun validateComment(text: String): String? =
        if (text.length > MAX_COMMENT) "Занадто довгий коментар (${text.length}/$MAX_COMMENT)" else null

    /** Повна перевірка форми. Попередження формуються за тими самими порогами, що й моніторинг. */
    fun validate(input: FormInput): ValidationResult {
        val errors = buildMap {
            validateVoltage(input.voltage)?.let { put(Field.VOLTAGE, it) }
            validateCurrent(input.current)?.let { put(Field.CURRENT, it) }
            validateTemperature(input.temperature)?.let { put(Field.TEMPERATURE, it) }
            validateComment(input.comment)?.let { put(Field.COMMENT, it) }
        }
        if (errors.isNotEmpty()) return ValidationResult(errors, emptyList(), null)
        val station = Stations.byId(input.stationId)
        val reading = Reading(
            parseNumber(input.voltage)!!, parseNumber(input.current)!!, parseNumber(input.temperature)!!
        )
        return ValidationResult(emptyMap(), TelemetryAnalyzer.reasons(station, reading),
            MeasurementDraft(station, reading, input.comment.trim()))
    }

    /** Помилки, що мають бути видимі зараз: після спроби відправлення — усі, до того — лише для торкнутих полів. */
    fun visibleErrors(result: ValidationResult, touched: Set<Field>, submitted: Boolean): Map<Field, String> =
        if (submitted) result.errors else result.errors.filterKeys { it in touched }
}
