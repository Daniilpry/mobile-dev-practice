package ua.kpi.substation.pw04.logic

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.shareIn
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Рівень небезпеки за показниками телеметрії. */
enum class AlarmLevel(val label: String) { NORMAL("Норма"), WARNING("Попередження"), ALARM("Аварія") }

/** Збій датчика (імітація обриву зв'язку з пристроєм телемеханіки). */
class SensorFailure(message: String) : Exception(message)

/** Знімок телеметрії: результат комбінування трьох потоків (напруга, струм, температура). */
data class Snapshot(val voltageKv: Double, val currentA: Double, val tempC: Double) {
    /** Повна потужність S = √3·U·I, МВА (U у кВ, I у А). */
    val apparentMva: Double get() = sqrt(3.0) * voltageKv * currentA / 1000.0
    val level: AlarmLevel get() = Telemetry.classify(voltageKv, tempC)
}

object Telemetry {
    /** Номінальна напруга, кВ. */
    const val NOMINAL_KV = 110.0
    const val TEMP_WARN = 75.0
    const val TEMP_ALARM = 90.0

    /** Класифікація: температура ≥75/90 °C або відхилення напруги понад ±5 %/±10 %. */
    fun classify(voltageKv: Double, tempC: Double): AlarmLevel {
        val dev = kotlin.math.abs(voltageKv - NOMINAL_KV) / NOMINAL_KV
        return when {
            tempC >= TEMP_ALARM || dev > 0.10 -> AlarmLevel.ALARM
            tempC >= TEMP_WARN || dev > 0.05 -> AlarmLevel.WARNING
            else -> AlarmLevel.NORMAL
        }
    }

    fun round1(v: Double): Double = round(v * 10) / 10

    /**
     * «Холодний» потік показів датчика: нічого не робить, доки його не збирає collect.
     * Кожні periodMs мс видає значення generate(tick); якщо shouldFail() — кидає SensorFailure.
     */
    fun sensorFlow(
        name: String,
        periodMs: Long,
        shouldFail: () -> Boolean = { false },
        generate: (tick: Int) -> Double
    ): Flow<Double> {
        var tick = 0 // лічильник живе поза flow, тому хвиля не «скидається» після перезапуску
        return flow {
            while (true) {
                delay(periodMs)
                if (shouldFail()) throw SensorFailure("Збій датчика «$name»")
                emit(generate(tick++))
            }
        }
    }

    /**
     * Автоматичний повторний збір після помилки: повідомляє про збій, чекає retryDelayMs і
     * перепідписується на вихідний потік (return true = повторити).
     */
    fun <T> Flow<T>.withRecovery(
        retryDelayMs: Long,
        onFailure: (cause: Throwable, attempt: Long) -> Unit
    ): Flow<T> = retryWhen { cause, attempt ->
        onFailure(cause, attempt + 1)
        delay(retryDelayMs)
        true
    }
}

/**
 * Конвеєр телеметрії підстанції. Напруга — «гарячий» SharedFlow (генерується постійно,
 * незалежно від підписників), струм і температура — «холодні» потоки; усе об'єднує combine.
 */
class TelemetryPipeline(
    private val periodMs: Long = 1000,
    seed: Int = 17,
    private val retryDelayMs: Long = 1500,
    private val onEvent: (String) -> Unit = {}
) {
    private val random = Random(seed)
    private val failTemperature = AtomicBoolean(false)
    private var hotVoltage: SharedFlow<Double>? = null

    /** Просить датчик температури «збійнути» на найближчому такті. */
    fun injectTemperatureFailure() = failTemperature.set(true)

    private fun noise(amp: Double) = (random.nextDouble() * 2 - 1) * amp

    /** Напруга: 110 кВ ± хвиля ± шум (map округлює до 0,1 кВ). */
    fun voltage(): Flow<Double> =
        Telemetry.sensorFlow("U", periodMs) { t -> 110.0 + 3.5 * sin(t / 7.0) + noise(0.8) }
            .map { Telemetry.round1(it) }

    /** Струм: 150 А ± 70 А. */
    fun current(): Flow<Double> =
        Telemetry.sensorFlow("I", periodMs) { t -> 150.0 + 70 * sin(t / 5.0) + noise(5.0) }
            .map { Telemetry.round1(it) }

    /** Температура масла трансформатора; filter відкидає фізично неможливі викиди. */
    fun temperature(): Flow<Double> =
        Telemetry.sensorFlow("T", periodMs, shouldFail = { failTemperature.getAndSet(false) }) { t ->
            68.0 + 22 * sin(t / 9.0) + noise(1.5)
        }.filter { it in -40.0..150.0 }.map { Telemetry.round1(it) }

    /** Повідомлення про збій для журналу подій. */
    private val report = { cause: Throwable, attempt: Long ->
        onEvent("${cause.message ?: "Помилка"} — повтор через ${retryDelayMs / 1000.0} с (спроба $attempt)")
    }

    /** Об'єднаний потік знімків; перший виклик запускає «гарячий» потік напруги в scope. */
    fun snapshots(scope: CoroutineScope): Flow<Snapshot> {
        val hot = hotVoltage ?: with(Telemetry) {
            voltage().withRecovery(retryDelayMs, report)
        }.shareIn(scope, SharingStarted.Eagerly, replay = 1).also { hotVoltage = it }
        return combine(
            hot,
            with(Telemetry) { current().withRecovery(retryDelayMs, report) },
            with(Telemetry) { temperature().withRecovery(retryDelayMs, report) }
        ) { u, i, t -> Snapshot(u, i, t) }
    }
}
