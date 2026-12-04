package ua.kpi.substation.pw04.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ua.kpi.substation.pw04.logic.AlarmLevel
import ua.kpi.substation.pw04.logic.Snapshot
import ua.kpi.substation.pw04.logic.TelemetryPipeline

/** Стан екрана телеметрії (ПЗ 13) — єдине джерело істини для UI. */
data class TelemetryUiState(
    val current: Snapshot? = null,
    val history: List<Snapshot> = emptyList(),
    val running: Boolean = false,
    val failures: Int = 0,
    val log: List<String> = emptyList(),
    val fatalError: String? = null
)

/**
 * ViewModel телеметрії: збирає потік знімків у viewModelScope, оновлює StateFlow для UI.
 * Збір можна зупинити (скасування корутини) та відновити.
 */
class TelemetryViewModel : ViewModel() {
    private val pipeline = TelemetryPipeline(onEvent = ::onPipelineEvent)
    private val _ui = MutableStateFlow(TelemetryUiState())
    val ui: StateFlow<TelemetryUiState> = _ui.asStateFlow()
    private var collectJob: Job? = null

    init { start() }

    private fun onPipelineEvent(msg: String) = _ui.update {
        it.copy(failures = it.failures + 1, log = (listOf(msg) + it.log).take(6))
    }

    /** Запускає збір (якщо ще не запущено). */
    fun start() {
        if (collectJob?.isActive == true) return
        _ui.update { it.copy(running = true, fatalError = null, log = (listOf("Збір телеметрії запущено") + it.log).take(6)) }
        collectJob = viewModelScope.launch {
            pipeline.snapshots(viewModelScope)
                .catch { e -> _ui.update { s -> s.copy(fatalError = e.message ?: "Невідома помилка") } } // оператор catch
                .collect { snap ->
                    _ui.update { s ->
                        val log = if (snap.level != AlarmLevel.NORMAL && s.current?.level != snap.level)
                            (listOf("${snap.level.label}: U=${snap.voltageKv} кВ, T=${snap.tempC} °C") + s.log).take(6)
                        else s.log
                        s.copy(current = snap, history = (s.history + snap).takeLast(30), log = log)
                    }
                }
        }
    }

    /** Скасовує корутину збору (cancel) — потік перестає працювати. */
    fun stop() {
        collectJob?.cancel()
        collectJob = null
        _ui.update { it.copy(running = false, log = (listOf("Збір зупинено користувачем") + it.log).take(6)) }
    }

    /** Імітація обриву датчика температури — перевірка автоповтору. */
    fun injectFailure() = pipeline.injectTemperatureFailure()
}
