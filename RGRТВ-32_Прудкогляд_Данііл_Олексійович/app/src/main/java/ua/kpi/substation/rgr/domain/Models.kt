package ua.kpi.substation.rgr.domain

/**
 * Доменна модель двотрансформаторної підстанції 110/10 кВ (варіант 17).
 *
 * Однолінійна схема: дві лінії 110 кВ (W1, W2) живлять трансформатори T1 і T2 через роз'єднувачі
 * QS1/QS2 та вимикачі Q1/Q2; з боку 10 кВ трансформатори підключені до секцій шин С1 і С2 вимикачами
 * вводів Q3/Q4; секції з'єднує секційний вимикач QB (у нормальному режимі вимкнений). Кола трансформаторів
 * мають заземлювачі QE1/QE2. До кожної секції під'єднано по два фідери (QF1–QF4).
 */
enum class DeviceType(val title: String) { BREAKER("Вимикач"), DISCONNECTOR("Роз'єднувач"), EARTHING("Заземлювач") }

enum class DeviceId(val label: String, val title: String, val type: DeviceType) {
    QS1("QS1", "Роз'єднувач QS1 (Т1, 110 кВ)", DeviceType.DISCONNECTOR),
    Q1("Q1", "Вимикач Q1 (Т1, 110 кВ)", DeviceType.BREAKER),
    QE1("QE1", "Заземлювач QE1 (коло Т1)", DeviceType.EARTHING),
    Q3("Q3", "Вимикач вводу Q3 (10 кВ, С1)", DeviceType.BREAKER),
    QS2("QS2", "Роз'єднувач QS2 (Т2, 110 кВ)", DeviceType.DISCONNECTOR),
    Q2("Q2", "Вимикач Q2 (Т2, 110 кВ)", DeviceType.BREAKER),
    QE2("QE2", "Заземлювач QE2 (коло Т2)", DeviceType.EARTHING),
    Q4("Q4", "Вимикач вводу Q4 (10 кВ, С2)", DeviceType.BREAKER),
    QB("QB", "Секційний вимикач QB (10 кВ)", DeviceType.BREAKER),
    QF1("QF1", "Фідер QF1 «Завод» (С1)", DeviceType.BREAKER),
    QF2("QF2", "Фідер QF2 «Мікрорайон» (С1)", DeviceType.BREAKER),
    QF3("QF3", "Фідер QF3 «Насосна» (С2)", DeviceType.BREAKER),
    QF4("QF4", "Фідер QF4 «ТП-12» (С2)", DeviceType.BREAKER);

    companion object {
        fun fromLabel(label: String): DeviceId? = entries.firstOrNull { it.label == label }
    }
}

/** Фідер 10 кВ: базове навантаження в години максимуму. */
data class Feeder(val device: DeviceId, val section: Int, val baseMw: Double, val cosPhi: Double)

object SubstationConfig {
    const val NOMINAL_HV_KV = 115.0          // номінальна напруга живильних ліній
    const val NOMINAL_LV_KV = 10.0           // номінальна напруга мережі 10 кВ
    const val NO_LOAD_LV_KV = 10.5           // напруга холостого ходу обмотки НН
    const val TRANSFORMER_RATED_MVA = 25.0   // ТРДН-25000/110
    const val TAP_STEP_PERCENT = 1.78        // крок РПН ±9×1,78 %
    const val TAP_MIN = -9
    const val TAP_MAX = 9
    const val NO_LOAD_LOSS_KW = 25.0         // P_хх
    const val SHORT_CIRCUIT_LOSS_KW = 120.0  // P_кз
    const val SHORT_CIRCUIT_VOLTAGE = 0.105  // u_к = 10,5 %
    const val NOMINAL_FREQUENCY = 50.0

    val feeders = listOf(
        Feeder(DeviceId.QF1, 1, 7.2, 0.90),
        Feeder(DeviceId.QF2, 1, 5.1, 0.93),
        Feeder(DeviceId.QF3, 2, 6.3, 0.88),
        Feeder(DeviceId.QF4, 2, 4.4, 0.92)
    )

    /** Нормальна схема: усі апарати кіл трансформаторів увімкнені, QB і заземлювачі вимкнені. */
    val normalPositions: Map<DeviceId, Boolean> = DeviceId.entries.associateWith {
        it != DeviceId.QB && it.type != DeviceType.EARTHING
    }
}

/** Стан комутаційних апаратів: true — увімкнено (замкнено). */
data class SwitchgearState(val positions: Map<DeviceId, Boolean>, val taps: List<Int> = listOf(0, 0)) {
    fun isClosed(id: DeviceId) = positions[id] == true
    fun with(id: DeviceId, closed: Boolean) = copy(positions = positions + (id to closed))
}

data class SectionTelemetry(
    val section: Int,
    val voltageKv: Double,
    val currentA: Double,
    val activeMw: Double,
    val reactiveMvar: Double,
    val powerFactor: Double,
    val energized: Boolean,
    val suppliedBy: Int?          // номер трансформатора, що живить секцію (null — знеструмлена)
)

data class TransformerTelemetry(
    val id: Int,
    val loadMva: Double,
    val loadPercent: Double,
    val oilTempC: Double,
    val tap: Int,
    val energized: Boolean
)

data class Telemetry(
    val timestamp: Long,
    val frequencyHz: Double,
    val line1Kv: Double,
    val line2Kv: Double,
    val sections: List<SectionTelemetry>,
    val transformers: List<TransformerTelemetry>
) {
    fun section(n: Int) = sections.first { it.section == n }
    fun transformer(n: Int) = transformers.first { it.id == n }
}

/** Сценарій імітації (для демонстрації автоматики): наявність напруги на лініях та коефіцієнт навантаження. */
data class Scenario(val line1Present: Boolean = true, val line2Present: Boolean = true, val loadMultiplier: Double = 1.0, val linkFailure: Boolean = false)

enum class Severity(val title: String) { INFO("Інформація"), WARNING("Попередження"), ALARM("Аварія") }
enum class EventCategory(val title: String) { ALARM("Сигналізація"), OPERATION("Оперативні дії"), AUTOMATION("Автоматика"), SYSTEM("Система") }

/** Уставки автоматики та сигналізації (зберігаються в Room). */
data class AutomationSettings(
    val abrEnabled: Boolean = true,
    val abrUndervoltageKv: Double = 7.0,     // пуск АВР: U секції < 0,7·Uном
    val abrDelaySec: Int = 3,                // витримка часу АВР
    val rpnEnabled: Boolean = true,
    val rpnSetpointKv: Double = 10.5,        // уставка АРН
    val rpnDeadbandKv: Double = 0.2,         // зона нечутливості
    val rpnDelaySec: Int = 5,                // витримка часу АРН
    val uMinKv: Double = 9.5,                // межі сигналізації напруги 10 кВ
    val uMaxKv: Double = 10.9,
    val overloadPercent: Double = 100.0,
    val oilTempMaxC: Double = 85.0,
    val frequencyDeviationHz: Double = 0.2
)

/** Команда керування, сформована оператором або автоматикою. */
sealed interface ControlCommand {
    data class Switch(val device: DeviceId, val close: Boolean) : ControlCommand
    data class Tap(val transformer: Int, val tap: Int) : ControlCommand
}
