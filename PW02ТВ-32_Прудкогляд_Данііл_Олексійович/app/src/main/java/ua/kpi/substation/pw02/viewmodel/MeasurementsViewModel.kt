package ua.kpi.substation.pw02.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ua.kpi.substation.pw02.data.MeasurementRepository
import ua.kpi.substation.pw02.data.StationSummary
import ua.kpi.substation.pw02.logic.MeasurementRecord
import ua.kpi.substation.pw02.logic.RecordQuery
import ua.kpi.substation.pw02.logic.RecordQueryEngine
import ua.kpi.substation.pw02.logic.RecordSummary
import ua.kpi.substation.pw02.logic.SortOrder

/** Стан екрана сховища: усі записи, відфільтрований список, агрегати та поточні параметри фільтра. */
data class StorageUiState(
    val loading: Boolean = true,
    val all: List<MeasurementRecord> = emptyList(),
    val visible: List<MeasurementRecord> = emptyList(),
    val summary: RecordSummary = RecordSummary(0, 0.0, 0.0, 0.0),
    val perStation: List<StationSummary> = emptyList(),
    val query: RecordQuery = RecordQuery()
) {
    val totalCount: Int get() = all.size
    val lastRecord: MeasurementRecord? get() = all.maxByOrNull { it.createdAt }
}

/**
 * ViewModel сховища (ПЗ 8). Об'єднує (combine) три потоки: записи з Room, агрегати з SQL та параметри
 * фільтра — і перетворює їх на один StateFlow. Будь-яка зміна таблиці або фільтра автоматично
 * призводить до нового стану. Той самий екземпляр використовує головне меню (лічильник записів).
 */
class MeasurementsViewModel(private val repository: MeasurementRepository) : ViewModel() {

    private val query = MutableStateFlow(RecordQuery())

    val state: StateFlow<StorageUiState> =
        combine(repository.records, repository.summaries, query) { records, stats, q ->
            val visible = RecordQueryEngine.apply(records, q)
            StorageUiState(
                loading = false, all = records, visible = visible,
                summary = RecordQueryEngine.summarize(visible), perStation = stats, query = q
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StorageUiState())

    fun setStation(id: String?) = query.update { it.copy(stationId = id) }
    fun setSort(order: SortOrder) = query.update { it.copy(sort = order) }
    fun toggleProblems() = query.update { it.copy(onlyProblems = !it.onlyProblems) }

    fun delete(id: Long) { viewModelScope.launch { repository.delete(id) } }
    fun clear() { viewModelScope.launch { repository.clear() } }
    fun seedDemo() { viewModelScope.launch { repository.seedDemo() } }
}
