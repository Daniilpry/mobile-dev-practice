package ua.kpi.substation.rgr.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import ua.kpi.substation.rgr.data.local.EventEntity
import ua.kpi.substation.rgr.data.repo.CommandOutcome
import ua.kpi.substation.rgr.data.repo.ConnectionState
import ua.kpi.substation.rgr.data.repo.EventFilter
import ua.kpi.substation.rgr.data.repo.SubstationRepository
import ua.kpi.substation.rgr.domain.AutomationSettings
import ua.kpi.substation.rgr.domain.AutomationStatus
import ua.kpi.substation.rgr.domain.DeviceId
import ua.kpi.substation.rgr.domain.EventCategory
import ua.kpi.substation.rgr.domain.MeasurementPoint
import ua.kpi.substation.rgr.domain.Scenario
import ua.kpi.substation.rgr.domain.Severity
import ua.kpi.substation.rgr.domain.SubstationConfig
import ua.kpi.substation.rgr.domain.SubstationSimulator
import ua.kpi.substation.rgr.domain.SwitchgearState
import ua.kpi.substation.rgr.domain.Telemetry

/** Фейковий репозиторій для тестів ViewModel: фіксує виклики та віддає керовані потоки. */
class FakeRepository : SubstationRepository {
    override val telemetry = MutableStateFlow<Telemetry?>(SubstationSimulator(hourOf = { 12.0 }, noise = false).step(0))
    override val switchgear = MutableStateFlow<SwitchgearState?>(SwitchgearState(SubstationConfig.normalPositions))
    override val connection = MutableStateFlow<ConnectionState>(ConnectionState.Online(0, 10))
    override val automationStatus = MutableStateFlow<AutomationStatus?>(null)
    override val scenario = MutableStateFlow(Scenario())
    val savedSettings = MutableStateFlow(AutomationSettings())
    override val settings: Flow<AutomationSettings> = savedSettings
    val eventList = MutableStateFlow(listOf(
        EventEntity(1, 1_000, Severity.ALARM, EventCategory.ALARM, "W1_LOST", "Зникнення напруги на лінії W1"),
        EventEntity(2, 2_000, Severity.INFO, EventCategory.OPERATION, "QF1", "Оператор: фідер QF1 — вимкнути", acknowledged = true),
        EventEntity(3, 3_000, Severity.WARNING, EventCategory.ALARM, "SEC2_ULOW", "С2: знижена напруга")
    ))
    override val unackedCount: Flow<Int> = eventList.map { l -> l.count { !it.acknowledged } }
    val commands = mutableListOf<Pair<DeviceId, Boolean>>()
    var points: List<MeasurementPoint> = emptyList()

    override fun events(filter: EventFilter): Flow<List<EventEntity>> = eventList.map { l ->
        l.filter { (filter.severity == null || it.severity == filter.severity) &&
            (filter.category == null || it.category == filter.category) &&
            (!filter.onlyUnacked || !it.acknowledged) &&
            (filter.query.isBlank() || it.message.contains(filter.query, true)) }
            .let { if (filter.newestFirst) it.sortedByDescending { e -> e.timestamp } else it.sortedBy { e -> e.timestamp } }
    }
    override fun measurements(sinceMillis: Long): Flow<List<MeasurementPoint>> = MutableStateFlow(points.filter { it.timestamp >= sinceMillis })
    override suspend fun switchDevice(device: DeviceId, close: Boolean, initiator: String): CommandOutcome {
        commands += device to close
        switchgear.value = switchgear.value!!.with(device, close)
        return CommandOutcome(true, "${device.label} ${if (close) "увімкнено" else "вимкнено"}")
    }
    override suspend fun setTap(transformer: Int, tap: Int, initiator: String) = CommandOutcome(true, "РПН Т$transformer: відпайка $tap")
    override suspend fun acknowledge(id: Long) { eventList.value = eventList.value.map { if (it.id == id) it.copy(acknowledged = true) else it } }
    override suspend fun acknowledgeAll() { eventList.value = eventList.value.map { it.copy(acknowledged = true) } }
    override suspend fun saveSettings(settings: AutomationSettings) { savedSettings.value = settings }
    override suspend fun setScenario(scenario: Scenario): CommandOutcome { this.scenario.value = scenario; return CommandOutcome(true, "ok") }
    override suspend fun pollOnce() {}
    override fun start(scope: CoroutineScope): Job = Job()
}

@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelsTest {
    private val repo = FakeRepository()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    /** Підписка на StateFlow, щоб спрацював SharingStarted.WhileSubscribed. */
    private fun <T> kotlinx.coroutines.test.TestScope.observe(flow: StateFlow<T>) =
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { flow.collect {} }

    @Test
    fun `monitoring state exposes telemetry and history`() = runTest {
        val vm = MonitoringViewModel(repo)
        observe(vm.state)
        assertNotNull(vm.state.value.telemetry)
        repo.telemetry.value = repo.telemetry.value!!.copy(timestamp = 2_000)
        assertEquals(2, vm.state.value.history.size)
    }

    @Test
    fun `control asks for confirmation and sends command`() = runTest {
        val vm = ControlViewModel(repo)
        observe(vm.state)
        vm.request(DeviceId.QF2)
        val pending = vm.state.value.pending!!
        assertFalse(pending.close)
        assertTrue(pending.interlock.allowed)
        vm.confirm()
        assertEquals(listOf(DeviceId.QF2 to false), repo.commands)
        assertNull(vm.state.value.pending)
        assertTrue(vm.message.value!!.startsWith("Виконано"))
    }

    @Test
    fun `control shows interlock reason for forbidden action`() = runTest {
        val vm = ControlViewModel(repo)
        observe(vm.state)
        vm.request(DeviceId.QS1)
        assertFalse(vm.state.value.pending!!.interlock.allowed)
        assertFalse(vm.state.value.permissions.getValue(DeviceId.QS1).allowed)
        vm.dismiss()
        assertNull(vm.state.value.pending)
        assertTrue(repo.commands.isEmpty())
    }

    @Test
    fun `automation validates settings before saving`() = runTest {
        val vm = AutomationViewModel(repo)
        observe(vm.state)
        vm.edit { it.copy(uMinKv = 11.0, uMaxKv = 10.5) }
        assertTrue(vm.state.value.dirty)
        vm.save()
        assertEquals(AutomationSettings(), repo.savedSettings.value)
        assertTrue(vm.message.value!!.contains("Нижня межа"))
        vm.edit { it.copy(uMinKv = 9.6, uMaxKv = 10.8, rpnSetpointKv = 10.3) }
        vm.save()
        assertEquals(10.3, repo.savedSettings.value.rpnSetpointKv, 1e-9)
        assertFalse(vm.state.value.dirty)
    }

    @Test
    fun `automation reset discards draft`() = runTest {
        val vm = AutomationViewModel(repo)
        observe(vm.state)
        vm.edit { it.copy(abrEnabled = false) }
        vm.reset()
        assertTrue(vm.state.value.draft.abrEnabled)
        vm.setScenario { it.copy(line2Present = false) }
        assertFalse(vm.state.value.scenario.line2Present)
    }

    @Test
    fun `events are filtered sorted and acknowledged`() = runTest {
        val vm = EventsViewModel(repo)
        observe(vm.events)
        assertEquals(listOf(3L, 2L, 1L), vm.events.value.map { it.id })
        vm.toggleSort()
        assertEquals(listOf(1L, 2L, 3L), vm.events.value.map { it.id })
        vm.setSeverity(Severity.ALARM)
        assertEquals(listOf(1L), vm.events.value.map { it.id })
        vm.setSeverity(null); vm.toggleUnacked()
        assertEquals(listOf(1L, 3L), vm.events.value.map { it.id })
        vm.acknowledge(1)
        assertEquals(listOf(3L), vm.events.value.map { it.id })
        vm.setQuery("напруга")
        vm.acknowledgeAll()
        assertTrue(vm.events.value.isEmpty())
    }

    @Test
    fun `analytics builds report for selected period`() = runTest {
        val now = 100 * 3_600_000L
        repo.points = (0..48).map { i ->
            val t = now - (48 - i) * 1_800_000L
            MeasurementPoint(t, 10.4, 10.4, 5.0, 4.0, 2.0, 1.5, 30.0, 25.0, 50.0, 48.0, 0, 0, true, true, 50.0)
        }
        val vm = AnalyticsViewModel(repo, clock = { now })
        observe(vm.state)
        assertEquals(24.0, vm.state.value.report!!.periodHours, 1e-9)
        vm.setHours(6)
        assertEquals(6.0, vm.state.value.report!!.periodHours, 1e-9)
        assertEquals(14, vm.csv().trim().lines().size)
    }
}
