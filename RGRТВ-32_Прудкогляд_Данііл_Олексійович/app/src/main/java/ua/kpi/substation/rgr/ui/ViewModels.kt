package ua.kpi.substation.rgr.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ua.kpi.substation.rgr.data.local.EventEntity
import ua.kpi.substation.rgr.data.repo.ConnectionState
import ua.kpi.substation.rgr.data.repo.EventFilter
import ua.kpi.substation.rgr.data.repo.SubstationRepository
import ua.kpi.substation.rgr.domain.AutomationSettings
import ua.kpi.substation.rgr.domain.AutomationStatus
import ua.kpi.substation.rgr.domain.DeviceId
import ua.kpi.substation.rgr.domain.EventCategory
import ua.kpi.substation.rgr.domain.InterlockLogic
import ua.kpi.substation.rgr.domain.InterlockResult
import ua.kpi.substation.rgr.domain.LoadAnalytics
import ua.kpi.substation.rgr.domain.LoadReport
import ua.kpi.substation.rgr.domain.MeasurementPoint
import ua.kpi.substation.rgr.domain.Scenario
import ua.kpi.substation.rgr.domain.Severity
import ua.kpi.substation.rgr.domain.SwitchgearState
import ua.kpi.substation.rgr.domain.Telemetry

private val started = SharingStarted.WhileSubscribed(5_000)

/** Загальний стан для верхньої панелі: зв'язок і кількість неквитованих тривог. */
class AppViewModel(repo: SubstationRepository) : ViewModel() {
    val connection = repo.connection
    val unacked = repo.unackedCount.stateIn(viewModelScope, started, 0)
}

// ---------------- Завдання 1. Моніторинг ----------------
data class MonitoringUiState(
    val telemetry: Telemetry? = null,
    val history: List<Telemetry> = emptyList(),
    val settings: AutomationSettings = AutomationSettings(),
    val connection: ConnectionState = ConnectionState.Connecting
)

class MonitoringViewModel(repo: SubstationRepository) : ViewModel() {
    private val history = MutableStateFlow<List<Telemetry>>(emptyList())

    init {
        // Кільцевий буфер останніх 90 зрізів (≈3 хв) для «живого» графіка.
        viewModelScope.launch {
            repo.telemetry.filterNotNull().collect { t -> history.update { (it + t).takeLast(HISTORY_SIZE) } }
        }
    }

    val state: StateFlow<MonitoringUiState> = combine(repo.telemetry, history, repo.settings, repo.connection) { t, h, s, c ->
        MonitoringUiState(t, h, s, c)
    }.stateIn(viewModelScope, started, MonitoringUiState())

    companion object { const val HISTORY_SIZE = 90 }
}

// ---------------- Завдання 2. Керування комутаційними апаратами ----------------
data class PendingCommand(val device: DeviceId, val close: Boolean, val interlock: InterlockResult)

data class ControlUiState(
    val switchgear: SwitchgearState? = null,
    val telemetry: Telemetry? = null,
    val permissions: Map<DeviceId, InterlockResult> = emptyMap(),
    val pending: PendingCommand? = null,
    val busy: Boolean = false
)

class ControlViewModel(private val repo: SubstationRepository) : ViewModel() {
    private val pending = MutableStateFlow<PendingCommand?>(null)
    private val busy = MutableStateFlow(false)
    private val _messages = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _messages.asStateFlow()

    val state: StateFlow<ControlUiState> = combine(repo.switchgear, repo.telemetry, pending, busy) { sw, t, p, b ->
        ControlUiState(sw, t, sw?.let { InterlockLogic.allowedActions(it) } ?: emptyMap(), p, b)
    }.stateIn(viewModelScope, started, ControlUiState())

    /** Крок 1: оператор обирає апарат — показуємо діалог підтвердження з результатом перевірки блокувань. */
    fun request(device: DeviceId) {
        val sw = repo.switchgear.value ?: return
        val close = !sw.isClosed(device)
        pending.value = PendingCommand(device, close, InterlockLogic.check(sw, device, close))
    }

    fun dismiss() { pending.value = null }

    /** Крок 2: підтверджена команда відправляється на сервер. */
    fun confirm() {
        val p = pending.value ?: return
        pending.value = null
        viewModelScope.launch {
            busy.value = true
            val r = repo.switchDevice(p.device, p.close)
            _messages.value = if (r.ok) "Виконано: ${r.message}" else "Відмова: ${r.message}"
            busy.value = false
        }
    }

    fun messageShown() { _messages.value = null }
}

// ---------------- Завдання 3. Автоматика (АВР, АРН) та імітація ----------------
data class AutomationUiState(
    val saved: AutomationSettings = AutomationSettings(),
    val draft: AutomationSettings = AutomationSettings(),
    val status: AutomationStatus? = null,
    val scenario: Scenario = Scenario(),
    val taps: List<Int> = listOf(0, 0),
    val telemetry: Telemetry? = null
) {
    val dirty get() = draft != saved
}

class AutomationViewModel(private val repo: SubstationRepository) : ViewModel() {
    private val draft = MutableStateFlow<AutomationSettings?>(null)
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    init {
        viewModelScope.launch { draft.value = repo.settings.first() }
    }

    val state: StateFlow<AutomationUiState> = combine(
        repo.settings, draft, repo.automationStatus, repo.scenario,
        combine(repo.switchgear, repo.telemetry) { sw, t -> sw to t }
    ) { saved, d, status, sc, (sw, t) ->
        AutomationUiState(saved, d ?: saved, status, sc, sw?.taps ?: listOf(0, 0), t)
    }.stateIn(viewModelScope, started, AutomationUiState())

    fun edit(transform: (AutomationSettings) -> AutomationSettings) {
        draft.update { transform(it ?: state.value.saved) }
    }

    /** Перевірка уставок перед збереженням (обробка некоректного введення). */
    fun validate(s: AutomationSettings): String? = when {
        s.abrUndervoltageKv !in 3.0..9.0 -> "Уставка пуску АВР має бути 3…9 кВ"
        s.abrDelaySec !in 1..30 -> "Витримка АВР має бути 1…30 с"
        s.rpnSetpointKv !in 9.5..11.0 -> "Уставка АРН має бути 9,5…11 кВ"
        s.rpnDeadbandKv !in 0.05..0.5 -> "Зона нечутливості АРН 0,05…0,5 кВ"
        s.rpnDelaySec !in 2..60 -> "Витримка АРН має бути 2…60 с"
        s.uMinKv >= s.uMaxKv -> "Нижня межа напруги має бути меншою за верхню"
        else -> null
    }

    fun save() {
        val d = state.value.draft
        validate(d)?.let { _message.value = it; return }
        viewModelScope.launch { repo.saveSettings(d); _message.value = "Уставки збережено" }
    }

    fun reset() { draft.value = state.value.saved }

    fun setScenario(transform: (Scenario) -> Scenario) {
        viewModelScope.launch {
            val r = repo.setScenario(transform(repo.scenario.value))
            if (!r.ok) _message.value = r.message
        }
    }

    fun stepTap(transformer: Int, delta: Int) {
        val current = state.value.taps[transformer - 1]
        viewModelScope.launch {
            val r = repo.setTap(transformer, current + delta)
            _message.value = if (r.ok) r.message else "Відмова: ${r.message}"
        }
    }

    fun messageShown() { _message.value = null }
}

// ---------------- Завдання 4. Журнал подій ----------------
@OptIn(ExperimentalCoroutinesApi::class)
class EventsViewModel(private val repo: SubstationRepository) : ViewModel() {
    private val _filter = MutableStateFlow(EventFilter())
    val filter: StateFlow<EventFilter> = _filter.asStateFlow()

    val events: StateFlow<List<EventEntity>> = _filter.flatMapLatest { repo.events(it) }
        .stateIn(viewModelScope, started, emptyList())

    fun setQuery(q: String) = _filter.update { it.copy(query = q) }
    fun setSeverity(s: Severity?) = _filter.update { it.copy(severity = s) }
    fun setCategory(c: EventCategory?) = _filter.update { it.copy(category = c) }
    fun toggleUnacked() = _filter.update { it.copy(onlyUnacked = !it.onlyUnacked) }
    fun toggleSort() = _filter.update { it.copy(newestFirst = !it.newestFirst) }
    fun acknowledge(id: Long) { viewModelScope.launch { repo.acknowledge(id) } }
    fun acknowledgeAll() { viewModelScope.launch { repo.acknowledgeAll() } }
}

// ---------------- Завдання 5. Аналітика ----------------
data class AnalyticsUiState(val hours: Int = 24, val points: List<MeasurementPoint> = emptyList(), val report: LoadReport? = null)

@OptIn(ExperimentalCoroutinesApi::class)
class AnalyticsViewModel(private val repo: SubstationRepository, private val clock: () -> Long = System::currentTimeMillis) : ViewModel() {
    private val hours = MutableStateFlow(24)

    val state: StateFlow<AnalyticsUiState> = combine(hours, hours.flatMapLatest { h -> repo.measurements(clock() - h * 3_600_000L) }, repo.settings) { h, pts, s ->
        AnalyticsUiState(h, pts, LoadAnalytics.analyze(pts, s))
    }.stateIn(viewModelScope, started, AnalyticsUiState())

    fun setHours(h: Int) { hours.value = h }

    fun csv(): String = LoadAnalytics.toCsv(state.value.points)
}

/** Перетворення стану з'єднання на короткий текст. */
fun ConnectionState.label(): String = when (this) {
    ConnectionState.Connecting -> "Підключення…"
    is ConnectionState.Online -> "На зв'язку · ${latencyMs} мс"
    is ConnectionState.Offline -> "Немає зв'язку · повтор ${retryInSec} с"
}
