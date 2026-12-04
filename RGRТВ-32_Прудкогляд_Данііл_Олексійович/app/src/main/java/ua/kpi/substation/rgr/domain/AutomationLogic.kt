package ua.kpi.substation.rgr.domain

import kotlin.math.abs

/** Пам'ять автоматики між циклами опитування: моменти початку відліку витримок часу. */
data class AutomationState(
    val abrSince: Map<Int, Long> = emptyMap(),   // секція → коли зникла напруга
    val rpnSince: Map<Int, Long> = emptyMap()    // трансформатор → коли напруга вийшла із зони
)

data class AutomationAction(val command: ControlCommand, val reason: String)

/** Стан автоматики для відображення: що відбувається з кожним пристроєм зараз. */
data class AutomationStatus(val abr: List<String>, val rpn: List<String>)

data class AutomationDecision(val state: AutomationState, val actions: List<AutomationAction>, val status: AutomationStatus)

/**
 * Автоматичне керування підстанцією:
 *  • АВР (автоматичне введення резерву) секцій 10 кВ — при зникненні напруги на секції
 *    (U < уставки) та наявності напруги на сусідній секції після витримки часу вимикається ввід
 *    знеструмленої секції і вмикається секційний вимикач QB;
 *  • АРН (автоматичне регулювання напруги) пристроєм РПН — якщо напруга на шинах 10 кВ виходить
 *    за зону нечутливості навколо уставки довше витримки часу, відпайка змінюється на один крок.
 */
object AutomationLogic {

    fun evaluate(
        tel: Telemetry,
        sw: SwitchgearState,
        settings: AutomationSettings,
        state: AutomationState,
        now: Long
    ): AutomationDecision {
        val actions = mutableListOf<AutomationAction>()
        val abrSince = state.abrSince.toMutableMap()
        val rpnSince = state.rpnSince.toMutableMap()
        val abrStatus = mutableListOf<String>()
        val rpnStatus = mutableListOf<String>()

        // ---------- АВР ----------
        for (s in 1..2) {
            val other = 3 - s
            val input = if (s == 1) DeviceId.Q3 else DeviceId.Q4
            val sec = tel.section(s)
            val lost = sec.voltageKv < settings.abrUndervoltageKv
            val reserveOk = tel.section(other).voltageKv >= settings.uMinKv
            val ready = settings.abrEnabled && lost && sw.isClosed(input) && !sw.isClosed(DeviceId.QB) && reserveOk
            if (!ready) {
                abrSince.remove(s)
                abrStatus += when {
                    !settings.abrEnabled -> "С$s: АВР виведено"
                    lost && !reserveOk -> "С$s: немає напруги, резерв відсутній"
                    lost -> "С$s: знеструмлена, умови АВР не виконані"
                    else -> "С$s: норма, АВР у готовності"
                }
                continue
            }
            val since = abrSince.getOrPut(s) { now }
            val elapsed = (now - since) / 1000.0
            if (elapsed >= settings.abrDelaySec) {
                actions += AutomationAction(ControlCommand.Switch(input, false), "АВР С$s: вимкнення вводу ${input.label} (U=${"%.2f".format(sec.voltageKv)} кВ)")
                actions += AutomationAction(ControlCommand.Switch(DeviceId.QB, true), "АВР С$s: вмикання секційного вимикача QB, живлення від Т$other")
                abrSince.remove(s)
                abrStatus += "С$s: АВР спрацював"
            } else {
                abrStatus += "С$s: пуск АВР, витримка ${"%.1f".format(elapsed)} з ${settings.abrDelaySec} с"
            }
        }

        // ---------- АРН (РПН) ----------
        for (t in 1..2) {
            val tr = tel.transformer(t)
            val fed = tel.sections.filter { it.suppliedBy == t }
            if (!settings.rpnEnabled || !tr.energized || fed.isEmpty()) {
                rpnSince.remove(t)
                rpnStatus += if (!settings.rpnEnabled) "Т$t: АРН виведено" else "Т$t: не в роботі"
                continue
            }
            val u = fed.minOf { it.voltageKv }
            val deviation = u - settings.rpnSetpointKv
            if (abs(deviation) <= settings.rpnDeadbandKv) {
                rpnSince.remove(t)
                rpnStatus += "Т$t: U=${"%.2f".format(u)} кВ у зоні, відпайка ${tr.tap}"
                continue
            }
            val target = tr.tap + if (deviation < 0) 1 else -1
            if (target !in SubstationConfig.TAP_MIN..SubstationConfig.TAP_MAX) {
                rpnSince.remove(t)
                rpnStatus += "Т$t: РПН у крайньому положенні (${tr.tap}), регулювання неможливе"
                continue
            }
            val since = rpnSince.getOrPut(t) { now }
            val elapsed = (now - since) / 1000.0
            if (elapsed >= settings.rpnDelaySec) {
                val dir = if (deviation < 0) "підвищення" else "зниження"
                actions += AutomationAction(ControlCommand.Tap(t, target), "АРН Т$t: $dir напруги, відпайка ${tr.tap} → $target (U=${"%.2f".format(u)} кВ)")
                rpnSince.remove(t)
                rpnStatus += "Т$t: перемикання на відпайку $target"
            } else {
                rpnStatus += "Т$t: U=${"%.2f".format(u)} кВ поза зоною, витримка ${"%.1f".format(elapsed)} з ${settings.rpnDelaySec} с"
            }
        }

        return AutomationDecision(AutomationState(abrSince, rpnSince), actions, AutomationStatus(abrStatus, rpnStatus))
    }
}
