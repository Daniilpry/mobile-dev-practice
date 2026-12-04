package ua.kpi.substation.rgr.data.repo

import com.google.gson.Gson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.HttpException
import ua.kpi.substation.rgr.data.local.EventDao
import ua.kpi.substation.rgr.data.local.EventEntity
import ua.kpi.substation.rgr.data.local.MeasurementDao
import ua.kpi.substation.rgr.data.local.MeasurementEntity
import ua.kpi.substation.rgr.data.local.SettingsDao
import ua.kpi.substation.rgr.data.local.SettingsEntity
import ua.kpi.substation.rgr.data.remote.CommandRequest
import ua.kpi.substation.rgr.data.remote.CommandResponse
import ua.kpi.substation.rgr.data.remote.ScadaApi
import ua.kpi.substation.rgr.data.remote.TapRequest
import ua.kpi.substation.rgr.domain.ActiveAlarm
import ua.kpi.substation.rgr.domain.AlarmLogic
import ua.kpi.substation.rgr.domain.AutomationLogic
import ua.kpi.substation.rgr.domain.AutomationSettings
import ua.kpi.substation.rgr.domain.AutomationState
import ua.kpi.substation.rgr.domain.AutomationStatus
import ua.kpi.substation.rgr.domain.ControlCommand
import ua.kpi.substation.rgr.domain.DeviceId
import ua.kpi.substation.rgr.domain.EventCategory
import ua.kpi.substation.rgr.domain.InterlockLogic
import ua.kpi.substation.rgr.domain.LoadAnalytics
import ua.kpi.substation.rgr.domain.MeasurementPoint
import ua.kpi.substation.rgr.domain.Scenario
import ua.kpi.substation.rgr.domain.Severity
import ua.kpi.substation.rgr.domain.SubstationSimulator
import ua.kpi.substation.rgr.domain.SwitchgearState
import ua.kpi.substation.rgr.domain.Telemetry
import java.io.IOException
import kotlin.random.Random

sealed interface ConnectionState {
    data object Connecting : ConnectionState
    data class Online(val lastUpdate: Long, val latencyMs: Long) : ConnectionState
    data class Offline(val message: String, val since: Long, val retryInSec: Int) : ConnectionState
}

data class CommandOutcome(val ok: Boolean, val message: String)

data class EventFilter(
    val query: String = "",
    val severity: Severity? = null,
    val category: EventCategory? = null,
    val onlyUnacked: Boolean = false,
    val newestFirst: Boolean = true
)

/** Єдина точка доступу до даних для ViewModel (патерн Repository). */
interface SubstationRepository {
    val telemetry: StateFlow<Telemetry?>
    val switchgear: StateFlow<SwitchgearState?>
    val connection: StateFlow<ConnectionState>
    val automationStatus: StateFlow<AutomationStatus?>
    val scenario: StateFlow<Scenario>
    val settings: Flow<AutomationSettings>
    val unackedCount: Flow<Int>

    fun events(filter: EventFilter): Flow<List<EventEntity>>
    fun measurements(sinceMillis: Long): Flow<List<MeasurementPoint>>

    suspend fun switchDevice(device: DeviceId, close: Boolean, initiator: String = "Оператор"): CommandOutcome
    suspend fun setTap(transformer: Int, tap: Int, initiator: String = "Оператор"): CommandOutcome
    suspend fun acknowledge(id: Long)
    suspend fun acknowledgeAll()
    suspend fun saveSettings(settings: AutomationSettings)
    suspend fun setScenario(scenario: Scenario): CommandOutcome
    suspend fun pollOnce()
    fun start(scope: CoroutineScope): Job
}

/**
 * Реалізація репозиторію: віддалене джерело — [ScadaApi] (Retrofit), локальне — Room (DAO).
 * Цикл опитування (Flow/StateFlow) кожні [pollIntervalMs]: телеметрія → сигналізація → автоматика →
 * архів. При втраті зв'язку — експоненційна затримка повторних спроб (2, 4, 8, 16 с).
 */
class DefaultSubstationRepository(
    private val api: ScadaApi,
    private val measurementDao: MeasurementDao,
    private val eventDao: EventDao,
    private val settingsDao: SettingsDao,
    private val clock: () -> Long = System::currentTimeMillis,
    private val pollIntervalMs: Long = 2_000,
    private val storeEveryMs: Long = 10_000
) : SubstationRepository {

    private val _telemetry = MutableStateFlow<Telemetry?>(null)
    private val _switchgear = MutableStateFlow<SwitchgearState?>(null)
    private val _connection = MutableStateFlow<ConnectionState>(ConnectionState.Connecting)
    private val _automation = MutableStateFlow<AutomationStatus?>(null)
    private val _scenario = MutableStateFlow(Scenario())
    override val telemetry = _telemetry.asStateFlow()
    override val switchgear = _switchgear.asStateFlow()
    override val connection = _connection.asStateFlow()
    override val automationStatus = _automation.asStateFlow()
    override val scenario = _scenario.asStateFlow()

    override val settings: Flow<AutomationSettings> = settingsDao.observe().map { it?.toDomain() ?: AutomationSettings() }
    override val unackedCount: Flow<Int> = eventDao.observeUnackedCount()

    private val gson = Gson()
    private val commandMutex = Mutex()
    private var activeAlarms: Map<String, ActiveAlarm> = emptyMap()
    private var automationState = AutomationState()
    private var lastStored = 0L
    private var failures = 0

    override fun events(filter: EventFilter) =
        eventDao.observe(filter.query.trim(), filter.severity, filter.category, filter.onlyUnacked, filter.newestFirst)

    override fun measurements(sinceMillis: Long) = measurementDao.observeSince(sinceMillis).map { list -> list.map { it.toPoint() } }

    override fun start(scope: CoroutineScope): Job = scope.launch {
        prepareStorage()
        while (isActive) {
            pollOnce()
            val wait = if (_connection.value is ConnectionState.Offline) backoffMs() else pollIntervalMs
            delay(wait)
        }
    }

    private fun backoffMs() = (2_000L shl (failures - 1).coerceIn(0, 3))

    /** Очищення старого архіву та генерація архіву за попередню добу при першому запуску. */
    suspend fun prepareStorage() {
        val now = clock()
        measurementDao.deleteOlderThan(now - 48 * 3_600_000L)
        eventDao.deleteOlderThan(now - 7 * 24 * 3_600_000L)
        if (measurementDao.count() == 0) {
            val history = generateHistory(now - 24 * 3_600_000L, now - 60_000L, 5 * 60_000L)
            measurementDao.insertAll(history.map { MeasurementEntity.from(it) })
            log(Severity.INFO, EventCategory.SYSTEM, "HISTORY", "Сформовано архів режимів за 24 год (${history.size} зрізів, дані імітаційні)")
        }
        log(Severity.INFO, EventCategory.SYSTEM, "START", "Запуск АРМ оператора підстанції, підключення до SCADA-сервера")
    }

    override suspend fun pollOnce() {
        val s = settings.first()
        val started = clock()
        try {
            val tel = api.telemetry()
            val sw = api.switchgear().toDomain()
            val now = clock()
            _telemetry.value = tel
            _switchgear.value = sw
            if (_connection.value is ConnectionState.Offline)
                log(Severity.INFO, EventCategory.SYSTEM, "LINK_OK", "Зв'язок із SCADA-сервером відновлено")
            failures = 0
            _connection.value = ConnectionState.Online(now, now - started)

            // Сигналізація: фіксуються лише зміни множини активних умов.
            val current = AlarmLogic.evaluate(tel, s)
            val diff = AlarmLogic.diff(activeAlarms, current)
            diff.raised.forEach { log(it.severity, EventCategory.ALARM, it.code, it.message) }
            diff.cleared.forEach { log(Severity.INFO, EventCategory.ALARM, it.code + "_OK", "Усунено: ${it.message}") }
            activeAlarms = current

            // Автоматика (АВР, АРН).
            val decision = AutomationLogic.evaluate(tel, sw, s, automationState, now)
            automationState = decision.state
            _automation.value = decision.status
            for (action in decision.actions) {
                val result = when (val c = action.command) {
                    is ControlCommand.Switch -> switchDevice(c.device, c.close, "Автоматика")
                    is ControlCommand.Tap -> setTap(c.transformer, c.tap, "Автоматика")
                }
                log(if (result.ok) Severity.WARNING else Severity.ALARM, EventCategory.AUTOMATION, "AUTO",
                    action.reason + if (result.ok) "" else " — НЕ ВИКОНАНО: ${result.message}")
                if (!result.ok) break
            }

            if (now - lastStored >= storeEveryMs) {
                measurementDao.insert(MeasurementEntity.from(LoadAnalytics.fromTelemetry(tel)))
                lastStored = now
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failures++
            val message = describe(e)
            if (_connection.value !is ConnectionState.Offline)
                log(Severity.ALARM, EventCategory.SYSTEM, "LINK_LOST", "Втрата зв'язку із SCADA-сервером: $message")
            val since = (_connection.value as? ConnectionState.Offline)?.since ?: clock()
            _connection.value = ConnectionState.Offline(message, since, (backoffMs() / 1000).toInt())
        }
    }

    override suspend fun switchDevice(device: DeviceId, close: Boolean, initiator: String): CommandOutcome = commandMutex.withLock {
        val state = _switchgear.value ?: return CommandOutcome(false, "Стан апаратів невідомий: немає зв'язку")
        val check = InterlockLogic.check(state, device, close)
        if (!check.allowed) {
            log(Severity.WARNING, EventCategory.OPERATION, "BLOCKED", "$initiator: команду «${device.label} ${verb(close)}» заблоковано — ${check.reason}")
            return CommandOutcome(false, check.reason)
        }
        val outcome = call { api.switchDevice(device.label, CommandRequest(close)) }
        if (outcome.ok) {
            _switchgear.value = state.with(device, close)
            runCatching { _switchgear.value = api.switchgear().toDomain() }
            if (initiator != "Автоматика")
                log(Severity.INFO, EventCategory.OPERATION, device.label, "$initiator: ${device.title} — ${verb(close)}")
        } else {
            log(Severity.WARNING, EventCategory.OPERATION, "REJECTED", "$initiator: команду «${device.label} ${verb(close)}» відхилено сервером — ${outcome.message}")
        }
        outcome
    }

    override suspend fun setTap(transformer: Int, tap: Int, initiator: String): CommandOutcome {
        val outcome = call { api.setTap(transformer, TapRequest(tap)) }
        if (outcome.ok) {
            _switchgear.value = _switchgear.value?.let { sw -> sw.copy(taps = sw.taps.toMutableList().also { it[transformer - 1] = tap }) }
            if (initiator != "Автоматика")
                log(Severity.INFO, EventCategory.OPERATION, "TAP$transformer", "$initiator: РПН Т$transformer переведено на відпайку $tap")
        }
        return outcome
    }

    override suspend fun acknowledge(id: Long) = eventDao.acknowledge(id, clock())
    override suspend fun acknowledgeAll() = eventDao.acknowledgeAll(clock())

    override suspend fun saveSettings(settings: AutomationSettings) {
        settingsDao.save(SettingsEntity.from(settings))
        log(Severity.INFO, EventCategory.SYSTEM, "SETTINGS", "Змінено уставки автоматики: АВР ${onOff(settings.abrEnabled)} " +
            "(${settings.abrUndervoltageKv} кВ, ${settings.abrDelaySec} с), АРН ${onOff(settings.rpnEnabled)} " +
            "(${settings.rpnSetpointKv}±${settings.rpnDeadbandKv} кВ, ${settings.rpnDelaySec} с)")
    }

    override suspend fun setScenario(scenario: Scenario): CommandOutcome {
        val outcome = call { api.setScenario(scenario) }
        if (outcome.ok) {
            _scenario.value = scenario
            log(Severity.INFO, EventCategory.SYSTEM, "SIM", "Імітація: W1 ${if (scenario.line1Present) "під напругою" else "без напруги"}, " +
                "W2 ${if (scenario.line2Present) "під напругою" else "без напруги"}, навантаження ×${scenario.loadMultiplier}" +
                if (scenario.linkFailure) ", втрата зв'язку" else "")
        }
        return outcome
    }

    private suspend fun call(block: suspend () -> CommandResponse): CommandOutcome = try {
        val r = block()
        CommandOutcome(r.ok, r.message)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        CommandOutcome(false, describe(e))
    }

    /** Перетворення винятків мережі на зрозумілі повідомлення. */
    private fun describe(e: Exception): String = when (e) {
        is HttpException -> {
            val body = runCatching { e.response()?.errorBody()?.string() }.getOrNull()
            runCatching { gson.fromJson(body, CommandResponse::class.java)?.message }.getOrNull() ?: "HTTP ${e.code()}"
        }
        is IOException -> e.message ?: "помилка мережі"
        else -> e.message ?: e.javaClass.simpleName
    }

    private suspend fun log(severity: Severity, category: EventCategory, code: String, message: String) {
        eventDao.insert(EventEntity(timestamp = clock(), severity = severity, category = category, code = code, message = message,
            acknowledged = severity == Severity.INFO))
    }

    private fun verb(close: Boolean) = if (close) "увімкнути" else "вимкнути"
    private fun onOff(b: Boolean) = if (b) "введено" else "виведено"

    companion object {
        /** Імітаційний архів режимів: окрема модель «прокручується» з кроком [stepMs]. */
        fun generateHistory(from: Long, to: Long, stepMs: Long): List<MeasurementPoint> {
            val sim = SubstationSimulator(random = Random(from / 1000))
            val list = mutableListOf<MeasurementPoint>()
            var t = from
            while (t <= to) {
                list += LoadAnalytics.fromTelemetry(sim.step(t))
                t += stepMs
            }
            return list
        }
    }
}
