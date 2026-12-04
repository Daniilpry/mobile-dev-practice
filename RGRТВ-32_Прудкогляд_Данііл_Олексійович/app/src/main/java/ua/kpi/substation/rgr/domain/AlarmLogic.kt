package ua.kpi.substation.rgr.domain

import kotlin.math.abs

/** Активна умова сигналізації (ключ [code] унікальний для умови). */
data class ActiveAlarm(val code: String, val severity: Severity, val message: String)

data class AlarmDiff(val raised: List<ActiveAlarm>, val cleared: List<ActiveAlarm>)

/**
 * Попереджувальна та аварійна сигналізація. На кожному циклі опитування формується множина
 * активних умов; порівняння з попередньою множиною дає нові (виникли) та зниклі (усунуті) події,
 * які записуються до журналу. Так одна тривала подія не дублюється в журналі на кожному циклі.
 */
object AlarmLogic {

    fun evaluate(tel: Telemetry, s: AutomationSettings): Map<String, ActiveAlarm> {
        val list = mutableListOf<ActiveAlarm>()
        if (tel.line1Kv < 1) list += ActiveAlarm("W1_LOST", Severity.ALARM, "Зникнення напруги на лінії W1 110 кВ")
        if (tel.line2Kv < 1) list += ActiveAlarm("W2_LOST", Severity.ALARM, "Зникнення напруги на лінії W2 110 кВ")

        for (sec in tel.sections) {
            val n = sec.section
            when {
                !sec.energized -> list += ActiveAlarm("SEC${n}_DEAD", Severity.ALARM, "Секція С$n 10 кВ знеструмлена")
                sec.voltageKv < s.uMinKv -> list += ActiveAlarm("SEC${n}_ULOW", Severity.WARNING,
                    "С$n: знижена напруга ${fmt(sec.voltageKv)} кВ (уставка ${fmt(s.uMinKv)} кВ)")
                sec.voltageKv > s.uMaxKv -> list += ActiveAlarm("SEC${n}_UHIGH", Severity.WARNING,
                    "С$n: підвищена напруга ${fmt(sec.voltageKv)} кВ (уставка ${fmt(s.uMaxKv)} кВ)")
            }
        }
        for (t in tel.transformers) {
            val n = t.id
            when {
                t.loadPercent > s.overloadPercent -> list += ActiveAlarm("T${n}_OVL", Severity.ALARM,
                    "Т$n: перевантаження ${fmt(t.loadPercent, 1)} % (уставка ${fmt(s.overloadPercent, 0)} %)")
                t.loadPercent > 0.9 * s.overloadPercent -> list += ActiveAlarm("T${n}_LOADHIGH", Severity.WARNING,
                    "Т$n: завантаження ${fmt(t.loadPercent, 1)} % наближається до допустимого")
            }
            if (t.oilTempC > s.oilTempMaxC) list += ActiveAlarm("T${n}_OIL", Severity.ALARM,
                "Т$n: температура масла ${fmt(t.oilTempC, 1)} °C (уставка ${fmt(s.oilTempMaxC, 0)} °C)")
        }
        if (abs(tel.frequencyHz - SubstationConfig.NOMINAL_FREQUENCY) > s.frequencyDeviationHz)
            list += ActiveAlarm("FREQ", Severity.WARNING, "Відхилення частоти: ${fmt(tel.frequencyHz, 3)} Гц")
        return list.associateBy { it.code }
    }

    fun diff(previous: Map<String, ActiveAlarm>, current: Map<String, ActiveAlarm>) = AlarmDiff(
        raised = current.values.filter { it.code !in previous },
        cleared = previous.values.filter { it.code !in current }
    )

    /**
     * Стан параметра для кольорової індикації в інтерфейсі (норма / попередження / аварія).
     * Межі ±10 % від Uном — допустимі відхилення напруги за ДСТУ EN 50160.
     */
    fun voltageSeverity(u: Double, s: AutomationSettings): Severity = when {
        u < SubstationConfig.NOMINAL_LV_KV * 0.9 || u > SubstationConfig.NOMINAL_LV_KV * 1.1 -> Severity.ALARM
        u < s.uMinKv || u > s.uMaxKv -> Severity.WARNING
        else -> Severity.INFO
    }

    fun loadSeverity(percent: Double, s: AutomationSettings): Severity = when {
        percent > s.overloadPercent -> Severity.ALARM
        percent > 0.9 * s.overloadPercent -> Severity.WARNING
        else -> Severity.INFO
    }

    private fun fmt(v: Double, digits: Int = 2) = String.format(java.util.Locale.US, "%.${digits}f", v)
}
