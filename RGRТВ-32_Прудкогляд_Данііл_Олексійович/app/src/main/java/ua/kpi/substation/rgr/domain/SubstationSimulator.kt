package ua.kpi.substation.rgr.domain

import java.util.Calendar
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.random.Random

/**
 * Імітаційна модель підстанції (джерело даних «SCADA-сервера»). Дані ВИГАДАНІ й генеруються
 * детерміновано (зерно Random), реальної телеметрії немає.
 *
 * Модель розраховує: потокорозподіл за станом комутаційних апаратів, навантаження секцій за добовим
 * графіком, напругу 10 кВ з урахуванням положення РПН і втрати напруги в трансформаторі,
 * струми, коефіцієнт потужності та температуру масла (тепловий процес першого порядку).
 */
class SubstationSimulator(
    initial: SwitchgearState = SwitchgearState(SubstationConfig.normalPositions),
    private val random: Random = Random(17),
    private val hourOf: (Long) -> Double = ::localHour,
    private val noise: Boolean = true
) {
    var switchgear: SwitchgearState = initial
        private set
    var scenario: Scenario = Scenario()
        private set

    private val oilTemp = doubleArrayOf(48.0, 46.0)
    private var lastTimestamp: Long? = null

    fun applySwitch(id: DeviceId, close: Boolean) { switchgear = switchgear.with(id, close) }

    fun setTap(transformer: Int, tap: Int) {
        val taps = switchgear.taps.toMutableList()
        taps[transformer - 1] = tap.coerceIn(SubstationConfig.TAP_MIN, SubstationConfig.TAP_MAX)
        switchgear = switchgear.copy(taps = taps)
    }

    fun setScenario(s: Scenario) { scenario = s }

    /** Перевірка, чи подано напругу 110 кВ на трансформатор (лінія, QS, Q увімкнені, QE вимкнений). */
    fun transformerEnergized(t: Int, line1Kv: Double, line2Kv: Double): Boolean {
        val sw = switchgear
        return if (t == 1) line1Kv > 1 && sw.isClosed(DeviceId.QS1) && sw.isClosed(DeviceId.Q1) && !sw.isClosed(DeviceId.QE1)
        else line2Kv > 1 && sw.isClosed(DeviceId.QS2) && sw.isClosed(DeviceId.Q2) && !sw.isClosed(DeviceId.QE2)
    }

    /** Розрахунок одного кроку моделі на момент [now]. */
    fun step(now: Long): Telemetry {
        val dtSec = lastTimestamp?.let { ((now - it) / 1000.0).coerceIn(0.0, 600.0) } ?: 0.0
        lastTimestamp = now
        val sw = switchgear
        val hourAngle = 2 * PI * (now % 3_600_000L) / 3_600_000.0

        val line1 = if (scenario.line1Present) SubstationConfig.NOMINAL_HV_KV + 1.2 * sin(hourAngle) + jitter(0.3) else 0.0
        val line2 = if (scenario.line2Present) SubstationConfig.NOMINAL_HV_KV - 0.8 * sin(hourAngle) + jitter(0.3) else 0.0

        val tEnergized = listOf(transformerEnergized(1, line1, line2), transformerEnergized(2, line1, line2))
        val ownSupply = listOf(tEnergized[0] && sw.isClosed(DeviceId.Q3), tEnergized[1] && sw.isClosed(DeviceId.Q4))
        // Хто живить секцію: власний трансформатор або сусідній через секційний вимикач QB.
        val supplier = (1..2).map { s ->
            val other = 3 - s
            when {
                ownSupply[s - 1] -> s
                sw.isClosed(DeviceId.QB) && ownSupply[other - 1] -> other
                else -> null
            }
        }

        val profile = loadProfile(hourOf(now)) * scenario.loadMultiplier
        // Навантаження секцій (P, Q) від увімкнених фідерів; знеструмлена секція навантаження не має.
        val sectionPq = (1..2).map { s ->
            if (supplier[s - 1] == null) 0.0 to 0.0
            else SubstationConfig.feeders.filter { it.section == s && sw.isClosed(it.device) }
                .map { f ->
                    val p = f.baseMw * profile * (1 + jitter(0.02))
                    p to p * tan(acos(f.cosPhi))
                }
                .fold(0.0 to 0.0) { acc, pq -> (acc.first + pq.first) to (acc.second + pq.second) }
        }
        val transformerMva = (1..2).map { t ->
            (1..2).filter { supplier[it - 1] == t }.sumOf { s -> sqrt(sectionPq[s - 1].first.pow(2) + sectionPq[s - 1].second.pow(2)) }
        }

        val transformers = (1..2).map { t ->
            val k = transformerMva[t - 1] / SubstationConfig.TRANSFORMER_RATED_MVA
            val steady = if (tEnergized[t - 1]) 20.0 + 55.0 * k.pow(1.6) + 6.0 else 20.0
            oilTemp[t - 1] += (steady - oilTemp[t - 1]) * (1 - exp(-dtSec / OIL_TIME_CONSTANT_SEC))
            TransformerTelemetry(
                id = t,
                loadMva = transformerMva[t - 1].round(2),
                loadPercent = (k * 100).round(1),
                oilTempC = oilTemp[t - 1].round(1),
                tap = sw.taps[t - 1],
                energized = tEnergized[t - 1]
            )
        }

        val sections = (1..2).map { s ->
            val t = supplier[s - 1]
            val (p, q) = sectionPq[s - 1]
            if (t == null) SectionTelemetry(s, 0.0, 0.0, 0.0, 0.0, 0.0, false, null)
            else {
                val lineKv = if (t == 1) line1 else line2
                val u = lowVoltage(sw.taps[t - 1], lineKv, transformerMva[t - 1]) + jitter(0.01)
                val sMva = sqrt(p * p + q * q)
                SectionTelemetry(
                    section = s,
                    voltageKv = u.round(3),
                    currentA = (sMva * 1000 / (sqrt(3.0) * u)).round(1),
                    activeMw = p.round(3),
                    reactiveMvar = q.round(3),
                    powerFactor = if (sMva > 0) (p / sMva).round(3) else 0.0,
                    energized = true,
                    suppliedBy = t
                )
            }
        }
        val freq = SubstationConfig.NOMINAL_FREQUENCY + 0.02 * sin(hourAngle * 6) + jitter(0.008)
        return Telemetry(now, freq.round(3), line1.round(2), line2.round(2), sections, transformers)
    }

    private fun jitter(amplitude: Double) = if (noise) (random.nextDouble() * 2 - 1) * amplitude else 0.0

    companion object {
        /** Стала часу нагріву масла, прискорена для демонстрації (реальна — 2–3 год). */
        const val OIL_TIME_CONSTANT_SEC = 90.0

        /**
         * Добовий графік навантаження у відносних одиницях (ранковий і вечірній максимуми).
         * [hour] — година доби 0..24.
         */
        fun loadProfile(hour: Double): Double =
            0.52 + 0.28 * exp(-(hour - 9.0).pow(2) / 8.0) + 0.40 * exp(-(hour - 19.5).pow(2) / 6.0)

        /**
         * Напруга на шинах 10 кВ: напруга холостого ходу з урахуванням відпайки РПН і напруги лінії
         * мінус втрата напруги в трансформаторі, пропорційна його завантаженню.
         */
        fun lowVoltage(tap: Int, lineKv: Double, loadMva: Double): Double {
            val ratio = 1 + tap * SubstationConfig.TAP_STEP_PERCENT / 100
            val noLoad = SubstationConfig.NO_LOAD_LV_KV * ratio * (lineKv / SubstationConfig.NOMINAL_HV_KV)
            val drop = SubstationConfig.NO_LOAD_LV_KV * SubstationConfig.SHORT_CIRCUIT_VOLTAGE * 0.6 *
                (loadMva / SubstationConfig.TRANSFORMER_RATED_MVA)
            return noLoad - drop
        }

        fun localHour(ts: Long): Double {
            val c = Calendar.getInstance().apply { timeInMillis = ts }
            return c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60.0
        }
    }
}

internal fun Double.round(digits: Int): Double {
    val f = 10.0.pow(digits)
    return kotlin.math.round(this * f) / f
}
