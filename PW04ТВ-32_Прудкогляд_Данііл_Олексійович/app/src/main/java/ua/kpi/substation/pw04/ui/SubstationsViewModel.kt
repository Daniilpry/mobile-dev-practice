package ua.kpi.substation.pw04.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import ua.kpi.substation.pw04.data.SampleData
import ua.kpi.substation.pw04.data.SubState
import ua.kpi.substation.pw04.data.Substation
import ua.kpi.substation.pw04.logic.FilterCriteria
import ua.kpi.substation.pw04.logic.SortField
import ua.kpi.substation.pw04.logic.SubstationFilter
import kotlin.random.Random

/**
 * Спільна ViewModel для ПЗ 14–16: повний список, обрана підстанція, критерії фільтрації.
 * `visible` — реактивний результат combine(список, критерії).
 */
class SubstationsViewModel : ViewModel() {
    private val _all = MutableStateFlow(SampleData.substations)
    val all: StateFlow<List<Substation>> = _all.asStateFlow()

    private val _criteria = MutableStateFlow(FilterCriteria())
    val criteria: StateFlow<FilterCriteria> = _criteria.asStateFlow()

    /** Ідентифікатор обраної підстанції — спільний для списку та мапи (двостороння синхронізація). */
    private val _selectedId = MutableStateFlow<Int?>(null)
    val selectedId: StateFlow<Int?> = _selectedId.asStateFlow()

    val visible: StateFlow<List<Substation>> = combine(_all, _criteria) { list, c ->
        SubstationFilter.apply(list, c)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SampleData.substations)

    private val random = Random(7)

    fun select(id: Int?) { _selectedId.value = id }

    fun setQuery(q: String) = _criteria.update { it.copy(query = q) }
    fun toggleState(s: SubState) = _criteria.update { it.copy(states = it.states.toggle(s)) }
    fun toggleVoltage(v: Int) = _criteria.update { it.copy(voltages = it.voltages.toggle(v)) }
    fun setMinPower(p: Int) = _criteria.update { it.copy(minPowerMva = p) }
    fun setSort(f: SortField) = _criteria.update { it.copy(sortField = f) }
    fun toggleDirection() = _criteria.update { it.copy(ascending = !it.ascending) }
    fun resetFilters() = _criteria.update { FilterCriteria(sortField = it.sortField, ascending = it.ascending) }

    /** Імітація оновлення даних: навантаження змінюється, елементи списку оновлюються за key. */
    fun refresh() = _all.update { list ->
        list.map { s ->
            if (s.state == SubState.OFFLINE) s
            else s.copy(loadPercent = (s.loadPercent + random.nextInt(-8, 9)).coerceIn(10, 99))
        }
    }

    private fun <T> Set<T>.toggle(v: T): Set<T> = if (v in this) this - v else this + v
}
