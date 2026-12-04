package ua.kpi.substation.pw01.logic

import kotlin.math.sqrt

/** Рівень завантаження силового трансформатора підстанції. */
enum class LoadStatus(val label: String) {
    NORMAL("Норма"),
    WARNING("Підвищене навантаження"),
    OVERLOAD("Перевантаження")
}

/** Результат розрахунку електричних параметрів підстанції. */
data class SubstationResult(
    val apparentKva: Double,   // повна потужність S, кВА
    val activeKw: Double,      // активна потужність P, кВт
    val reactiveKvar: Double,  // реактивна потужність Q, квар
    val loadPercent: Double,   // завантаження трансформатора, %
    val status: LoadStatus
)

/**
 * Бізнес-логіка підстанції (варіант 17: «Підстанція з автоматизованим управлінням»).
 * Усі функції — чисті (без залежності від UI), тому їх легко тестувати та повторно використовувати.
 */
object SubstationCalculator {
    /** √3 — коефіцієнт для трифазної системи. */
    private val SQRT3 = sqrt(3.0)

    /** Повна потужність трифазної лінії: S = √3 · U · I (U — кВ, I — А, результат — кВА). */
    fun apparentPowerKva(voltageKv: Double, currentA: Double): Double = SQRT3 * voltageKv * currentA

    /** Активна потужність: P = S · cosφ. */
    fun activePowerKw(apparentKva: Double, cosPhi: Double): Double = apparentKva * cosPhi

    /** Реактивна потужність: Q = S · sinφ, де sinφ = √(1 − cos²φ). */
    fun reactivePowerKvar(apparentKva: Double, cosPhi: Double): Double =
        apparentKva * sqrt((1 - cosPhi * cosPhi).coerceAtLeast(0.0))

    /** Завантаження трансформатора у відсотках від номінальної потужності. */
    fun loadPercent(apparentKva: Double, ratedKva: Double): Double =
        if (ratedKva <= 0) 0.0 else apparentKva / ratedKva * 100.0

    /** Класифікація стану за відсотком завантаження. */
    fun statusFor(loadPercent: Double): LoadStatus = when {
        loadPercent < 80.0 -> LoadStatus.NORMAL
        loadPercent <= 100.0 -> LoadStatus.WARNING
        else -> LoadStatus.OVERLOAD
    }

    /** Повний розрахунок за вхідними параметрами. */
    fun calculate(voltageKv: Double, currentA: Double, cosPhi: Double, ratedKva: Double): SubstationResult {
        val s = apparentPowerKva(voltageKv, currentA)
        val load = loadPercent(s, ratedKva)
        return SubstationResult(s, activePowerKw(s, cosPhi), reactivePowerKvar(s, cosPhi), load, statusFor(load))
    }

    /** Перетворює введений текст (допускається кома) на додатне число або null. */
    fun parsePositive(text: String): Double? =
        text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }
}
