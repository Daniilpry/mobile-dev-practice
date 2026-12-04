package ua.kpi.substation.pw02.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import ua.kpi.substation.pw02.logic.GridStatus
import ua.kpi.substation.pw02.logic.Reading
import ua.kpi.substation.pw02.logic.Station
import ua.kpi.substation.pw02.logic.TelemetryAnalyzer
import ua.kpi.substation.pw02.logic.TelemetrySource

/** Три стани екрана моніторингу: завантаження, помилка, успіх (з даними). */
sealed interface MonitorUiState {
    data object Loading : MonitorUiState
    data class Error(val message: String) : MonitorUiState
    data class Success(
        val reading: Reading,
        val status: GridStatus,
        val loadPercent: Double,
        val history: List<Reading>,
        val running: Boolean,
        val stress: Boolean
    ) : MonitorUiState
}

/**
 * ViewModel «реактивного» екрана моніторингу (ПЗ 7).
 * Корутина в viewModelScope періодично читає [TelemetrySource] і публікує новий стан у [state] (StateFlow);
 * Compose-екран підписаний через collectAsStateWithLifecycle і перемальовується сам.
 * ViewModel переживає поворот екрана, а при виході з екрана корутина скасовується автоматично.
 */
class MonitoringViewModel(
    val station: Station,
    private val source: TelemetrySource,
    private val tickMs: Long = 1000L,
    private val connectDelayMs: Long = 800L
) : ViewModel() {

    private val _state = MutableStateFlow<MonitorUiState>(MonitorUiState.Loading)
    val state: StateFlow<MonitorUiState> = _state.asStateFlow()

    /** Журнал подій (зміни статусу) — другий потік стану, залежний від першого. */
    private val _events = MutableStateFlow<List<String>>(emptyList())
    val events: StateFlow<List<String>> = _events.asStateFlow()

    private val history = ArrayDeque<Reading>()
    private var job: Job? = null
    private var tick = 0
    private var stress = false
    private var lastStatus: GridStatus? = null

    init { start() }

    /** Запуск (або відновлення) опитування. Якщо даних ще немає — спочатку стан Loading. */
    fun start() {
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            if (history.isEmpty()) {
                _state.value = MonitorUiState.Loading
                delay(connectDelayMs)             // «підключення до RTU»
            }
            while (isActive) {
                try {
                    publish(source.next(station, stress))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _state.value = MonitorUiState.Error("Помилка читання телеметрії: ${e.message}")
                    return@launch
                }
                delay(tickMs)
            }
        }
    }

    /** Пауза опитування: дані залишаються на екрані, прапорець running = false. */
    fun pause() {
        job?.cancel(); job = null
        (_state.value as? MonitorUiState.Success)?.let { _state.value = it.copy(running = false) }
    }

    /** Імітація втрати зв'язку → стан Error; «Повторити» викликає [start]. */
    fun simulateLinkFailure() {
        job?.cancel(); job = null
        _state.value = MonitorUiState.Error("Втрачено зв'язок з RTU підстанції «${station.name}»")
        addEvent("Втрата зв'язку")
    }

    /** Перемикач сценарію «перевантаження + перегрів». */
    fun toggleStress() {
        stress = !stress
        addEvent(if (stress) "Увімкнено імітацію перевантаження" else "Імітацію перевантаження вимкнено")
        (_state.value as? MonitorUiState.Success)?.let { _state.value = it.copy(stress = stress) }
    }

    /** Обробка нового вимірювання: історія (останні 40 точок), статус, подія при зміні статусу. */
    private fun publish(r: Reading) {
        tick++
        history.addLast(r)
        if (history.size > MAX_HISTORY) history.removeFirst()
        val status = TelemetryAnalyzer.status(station, r)
        if (status != lastStatus) {
            addEvent("Статус: ${status.label}" + TelemetryAnalyzer.reasons(station, r).firstOrNull()?.let { " — $it" }.orEmpty())
            lastStatus = status
        }
        _state.value = MonitorUiState.Success(
            reading = r, status = status, loadPercent = TelemetryAnalyzer.loadPercent(station, r),
            history = history.toList(), running = true, stress = stress
        )
    }

    private fun addEvent(text: String) {
        _events.value = (listOf("t+${tick} c: $text") + _events.value).take(MAX_EVENTS)
    }

    companion object {
        const val MAX_HISTORY = 40
        const val MAX_EVENTS = 8
    }
}
