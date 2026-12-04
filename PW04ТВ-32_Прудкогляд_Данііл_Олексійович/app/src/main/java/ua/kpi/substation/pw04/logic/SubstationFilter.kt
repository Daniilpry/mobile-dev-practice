package ua.kpi.substation.pw04.logic

import ua.kpi.substation.pw04.data.SubState
import ua.kpi.substation.pw04.data.Substation

/** Поля, за якими можна сортувати список підстанцій. */
enum class SortField(val label: String) {
    NAME("Назва"),
    LOAD("Навантаження"),
    VOLTAGE("Напруга"),
    POWER("Потужність")
}

/**
 * Критерії фільтрації/сортування (ПЗ 15). Порожні множини означають «без обмеження».
 */
data class FilterCriteria(
    val query: String = "",
    val states: Set<SubState> = emptySet(),
    val voltages: Set<Int> = emptySet(),
    val minPowerMva: Int = 0,
    val sortField: SortField = SortField.NAME,
    val ascending: Boolean = true
) {
    /** true, якщо застосовано хоча б один фільтр (для кнопки «Скинути»). */
    val isActive: Boolean
        get() = query.isNotBlank() || states.isNotEmpty() || voltages.isNotEmpty() || minPowerMva > 0
}

/** Чиста логіка (без Android-залежностей) — легко тестується unit-тестами. */
object SubstationFilter {

    /** Пошук без урахування регістру за назвою, типом та описом об'єкта. */
    fun matchesQuery(s: Substation, query: String): Boolean {
        val q = query.trim()
        if (q.isEmpty()) return true
        return s.name.contains(q, ignoreCase = true) ||
            s.kind.contains(q, ignoreCase = true) ||
            s.description.contains(q, ignoreCase = true)
    }

    /** Багаторівнева фільтрація (пошук + стан + напруга + потужність), потім сортування. */
    fun apply(list: List<Substation>, c: FilterCriteria): List<Substation> {
        val filtered = list.filter { s ->
            matchesQuery(s, c.query) &&
                (c.states.isEmpty() || s.state in c.states) &&
                (c.voltages.isEmpty() || s.voltageKv in c.voltages) &&
                s.powerMva >= c.minPowerMva
        }
        // Друге правило (за назвою) робить порядок стабільним при рівних значеннях.
        val base = when (c.sortField) {
            SortField.NAME -> compareBy<Substation> { it.name }
            SortField.LOAD -> compareBy<Substation> { it.loadPercent }.thenBy { it.name }
            SortField.VOLTAGE -> compareBy<Substation> { it.voltageKv }.thenBy { it.name }
            SortField.POWER -> compareBy<Substation> { it.powerMva }.thenBy { it.name }
        }
        return filtered.sortedWith(if (c.ascending) base else base.reversed())
    }

    /** Групування у Map «напруга → підстанції» (ПЗ 14); ключі — від найвищої напруги. */
    fun groupByVoltage(list: List<Substation>): Map<Int, List<Substation>> =
        list.groupBy { it.voltageKv }.toSortedMap(compareByDescending { it })

    /** Індексація у Map за ідентифікатором для швидкого доступу з екрана деталей. */
    fun indexById(list: List<Substation>): Map<Int, Substation> = list.associateBy { it.id }
}
