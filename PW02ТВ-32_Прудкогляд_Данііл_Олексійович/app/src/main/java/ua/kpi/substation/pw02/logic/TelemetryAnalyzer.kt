package ua.kpi.substation.pw02.logic

import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random

/** Стан підстанції за результатами аналізу вимірювання. */
enum class GridStatus(val label: String) {
    NORMAL("Норма"), WARNING("Увага"), ALARM("Аварія")
}

/** Одне вимірювання телеметрії: напруга (кВ), струм (А), температура трансформатора (°C). */
data class Reading(val voltageKv: Double, val currentA: Double, val temperatureC: Double)

/**
 * Бізнес-логіка аналізу телеметрії. Використовується одразу трьома розділами:
 * формою (попередження при введенні), моніторингом (статус у реальному часі) та сховищем (фільтр «аварійні»).
 */
object TelemetryAnalyzer {
    const val TEMP_WARNING = 80.0      // °C — попередження про нагрів
    const val TEMP_ALARM = 95.0        // °C — аварійний перегрів
    const val VOLT_WARNING_PCT = 7.0   // % відхилення від номіналу — попередження
    const val VOLT_ALARM_PCT = 12.0    // % відхилення від номіналу — аварія
    const val LOAD_WARNING = 90.0      // % завантаження — попередження
    const val LOAD_ALARM = 110.0       // % завантаження — перевантаження

    /** Повна потужність S = √3·U·I, МВА (U в кВ, I в А). */
    fun apparentPowerMva(voltageKv: Double, currentA: Double): Double = sqrt(3.0) * voltageKv * currentA / 1000.0

    /** Завантаження трансформатора відносно номінальної потужності, %. */
    fun loadPercent(station: Station, r: Reading): Double =
        apparentPowerMva(r.voltageKv, r.currentA) / station.ratedMva * 100.0

    /** Відхилення напруги від номінальної зі знаком, %. */
    fun voltageDeviationPercent(station: Station, voltageKv: Double): Double =
        (voltageKv - station.nominalKv) / station.nominalKv * 100.0

    /** Загальний статус: найгірший з трьох критеріїв (температура, напруга, завантаження). */
    fun status(station: Station, r: Reading): GridStatus {
        val dev = abs(voltageDeviationPercent(station, r.voltageKv))
        val load = loadPercent(station, r)
        return when {
            r.temperatureC > TEMP_ALARM || dev > VOLT_ALARM_PCT || load > LOAD_ALARM -> GridStatus.ALARM
            r.temperatureC > TEMP_WARNING || dev > VOLT_WARNING_PCT || load > LOAD_WARNING -> GridStatus.WARNING
            else -> GridStatus.NORMAL
        }
    }

    /** Текстові пояснення, чому статус не «Норма» (порожній список — все гаразд). */
    fun reasons(station: Station, r: Reading): List<String> {
        val result = mutableListOf<String>()
        if (r.temperatureC > TEMP_ALARM) result += "Аварійний перегрів: ${fmt(r.temperatureC)} °C"
        else if (r.temperatureC > TEMP_WARNING) result += "Підвищена температура: ${fmt(r.temperatureC)} °C"
        val dev = voltageDeviationPercent(station, r.voltageKv)
        if (abs(dev) > VOLT_ALARM_PCT) result += "Критичне відхилення напруги: ${fmt(dev)} %"
        else if (abs(dev) > VOLT_WARNING_PCT) result += "Відхилення напруги: ${fmt(dev)} %"
        val load = loadPercent(station, r)
        if (load > LOAD_ALARM) result += "Перевантаження трансформатора: ${fmt(load)} %"
        else if (load > LOAD_WARNING) result += "Високе завантаження: ${fmt(load)} %"
        return result
    }

    private fun fmt(v: Double) = "%.1f".format(java.util.Locale.US, v)
}

/** Джерело телеметрії (у реальному застосунку — RTU/SCADA; тут — імітація). */
interface TelemetrySource {
    /** Наступне вимірювання; [stress] = true імітує перевантаження та перегрів. */
    fun next(station: Station, stress: Boolean): Reading
}

/** Імітатор: випадкове блукання навантаження, температура інерційно прямує до цільової. */
class SimulatedTelemetrySource(private val random: Random = Random.Default) : TelemetrySource {
    private var loadFactor = 0.7      // частка від номінального струму
    private var temperature = 55.0

    override fun next(station: Station, stress: Boolean): Reading {
        val maxLoad = if (stress) 1.35 else 0.95
        loadFactor = (loadFactor + random.nextDouble(-0.05, 0.05) + if (stress) 0.06 else 0.0).coerceIn(0.4, maxLoad)
        val target = 45.0 + 40.0 * loadFactor + if (stress) 20.0 else 0.0
        temperature += (target - temperature) * 0.25 + random.nextDouble(-0.6, 0.6)
        val sag = if (stress) -0.04 else 0.0
        val voltage = station.nominalKv * (1.0 + sag + random.nextDouble(-0.02, 0.02))
        return Reading(round1(voltage), round1(station.nominalCurrentA * loadFactor), round1(temperature))
    }

    private fun round1(v: Double) = Math.round(v * 10.0) / 10.0
}
