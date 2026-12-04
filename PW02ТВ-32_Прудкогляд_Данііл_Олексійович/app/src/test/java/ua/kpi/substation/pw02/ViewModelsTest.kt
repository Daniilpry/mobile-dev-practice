package ua.kpi.substation.pw02

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import ua.kpi.substation.pw02.data.MeasurementRepository
import ua.kpi.substation.pw02.data.StationSummary
import ua.kpi.substation.pw02.logic.*
import ua.kpi.substation.pw02.viewmodel.*

/** Фейковий репозиторій у пам'яті: дає змогу тестувати ViewModel без Room та Android. */
class FakeRepository : MeasurementRepository {
    private val list = MutableStateFlow<List<MeasurementRecord>>(emptyList())
    private var nextId = 1L
    var failOnAdd = false
    override val records: Flow<List<MeasurementRecord>> = list
    override val summaries: Flow<List<StationSummary>> = list.map { emptyList() }
    override suspend fun add(draft: MeasurementDraft): Long {
        if (failOnAdd) throw IllegalStateException("диск заповнений")
        val id = nextId++
        list.value = list.value + MeasurementRecord(id, draft.station, draft.reading, draft.comment, id)
        return id
    }
    override suspend fun delete(id: Long) { list.value = list.value.filterNot { it.id == id } }
    override suspend fun clear() { list.value = emptyList() }
    override suspend fun seedDemo() {
        list.value = DemoData.generate(1000L).mapIndexed { i, d ->
            MeasurementRecord(i + 1L, d.draft.station, d.draft.reading, d.draft.comment, d.createdAt)
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelsTest {
    @Before fun setUp() = Dispatchers.setMain(StandardTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun form_invalidSubmit_showsErrors_andDoesNotSave() = runTest {
        val repo = FakeRepository()
        val vm = FormViewModel(repo, "north", saveDelayMs = 0)
        assertTrue(vm.state.value.visibleErrors.isEmpty())      // до взаємодії помилок не видно
        vm.submit()
        advanceUntilIdle()
        assertEquals(3, vm.state.value.visibleErrors.size)
        assertTrue(repo.records.first().isEmpty())
    }

    @Test fun form_validSubmit_savesAndResets() = runTest {
        val repo = FakeRepository()
        val vm = FormViewModel(repo, "east", saveDelayMs = 100)
        vm.onVoltage("35"); vm.onCurrent("100"); vm.onTemperature("55")
        vm.submit()
        assertTrue(vm.state.value.isSaving)
        advanceUntilIdle()
        assertFalse(vm.state.value.isSaving)
        assertNotNull(vm.state.value.savedMessage)
        assertEquals("", vm.state.value.input.voltage)
        assertEquals(1, repo.records.first().size)
        vm.consumeSaved()
        assertNull(vm.state.value.savedMessage)
    }

    @Test fun form_saveFailure_reportsError() = runTest {
        val repo = FakeRepository().apply { failOnAdd = true }
        val vm = FormViewModel(repo, "north", saveDelayMs = 0)
        vm.onVoltage("110"); vm.onCurrent("100"); vm.onTemperature("55")
        vm.submit(); advanceUntilIdle()
        assertTrue(vm.state.value.saveError!!.contains("диск заповнений"))
        assertFalse(vm.state.value.isSaving)
    }

    @Test fun monitoring_loadingThenSuccess_thenPause() = runTest {
        val vm = MonitoringViewModel(Stations.byId("north"), SimulatedTelemetrySource(kotlin.random.Random(3)), 1000, 800)
        runCurrent()
        assertTrue(vm.state.value is MonitorUiState.Loading)
        advanceTimeBy(900); runCurrent()
        val s1 = vm.state.value as MonitorUiState.Success
        assertTrue(s1.running)
        advanceTimeBy(3000); runCurrent()
        assertTrue((vm.state.value as MonitorUiState.Success).history.size > s1.history.size)
        vm.pause()
        assertFalse((vm.state.value as MonitorUiState.Success).running)
        vm.pause()
    }

    @Test fun monitoring_linkFailure_thenRetry() = runTest {
        val vm = MonitoringViewModel(Stations.byId("north"), SimulatedTelemetrySource(kotlin.random.Random(3)), 1000, 0)
        advanceTimeBy(100); runCurrent()
        vm.simulateLinkFailure()
        assertTrue(vm.state.value is MonitorUiState.Error)
        vm.start(); advanceTimeBy(100); runCurrent()
        assertTrue(vm.state.value is MonitorUiState.Success)
        vm.pause()
    }

    @Test fun monitoring_sourceException_givesError() = runTest {
        val bad = object : TelemetrySource { override fun next(station: Station, stress: Boolean): Reading = error("збій датчика") }
        val vm = MonitoringViewModel(Stations.byId("north"), bad, 1000, 0)
        advanceTimeBy(100); runCurrent()
        assertTrue((vm.state.value as MonitorUiState.Error).message.contains("збій датчика"))
    }

    @Test fun monitoring_stressRaisesStatus_andLogsEvents() = runTest {
        val vm = MonitoringViewModel(Stations.byId("north"), SimulatedTelemetrySource(kotlin.random.Random(5)), 1000, 0)
        advanceTimeBy(100); runCurrent()
        vm.toggleStress()
        advanceTimeBy(40_000); runCurrent()
        val s = vm.state.value as MonitorUiState.Success
        assertTrue(s.stress)
        assertTrue(s.status != GridStatus.NORMAL)
        assertTrue(vm.events.value.isNotEmpty())
        assertTrue(s.history.size <= MonitoringViewModel.MAX_HISTORY)
        vm.pause()
    }

    @Test fun storage_stateReactsToRepositoryAndFilter() = runTest {
        val repo = FakeRepository()
        val vm = MeasurementsViewModel(repo)
        val job = launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        repo.seedDemo(); advanceUntilIdle()
        assertEquals(7, vm.state.value.totalCount)
        vm.setStation("east"); advanceUntilIdle()
        assertEquals(2, vm.state.value.visible.size)
        vm.toggleProblems(); advanceUntilIdle()
        assertTrue(vm.state.value.visible.all { it.status != GridStatus.NORMAL })
        vm.delete(vm.state.value.all.first().id); advanceUntilIdle()
        assertEquals(6, vm.state.value.totalCount)
        vm.clear(); advanceUntilIdle()
        assertEquals(0, vm.state.value.totalCount)
        job.cancel()
    }
}
