package ua.kpi.substation.rgr.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.kpi.substation.rgr.data.remote.MockScadaInterceptor
import ua.kpi.substation.rgr.data.remote.ScadaApi
import ua.kpi.substation.rgr.data.repo.ConnectionState
import ua.kpi.substation.rgr.data.repo.DefaultSubstationRepository
import ua.kpi.substation.rgr.data.repo.EventFilter
import ua.kpi.substation.rgr.domain.DeviceId
import ua.kpi.substation.rgr.domain.EventCategory
import ua.kpi.substation.rgr.domain.Scenario
import ua.kpi.substation.rgr.domain.Severity
import ua.kpi.substation.rgr.domain.SubstationSimulator

/**
 * Інтеграційні тести репозиторію: справжній Retrofit + OkHttp із мок-сервером SCADA (без мережі)
 * та фейкові DAO. Час задається вручну, тому витримки автоматики перевіряються детерміновано.
 */
class SubstationRepositoryTest {
    private var now = 1_700_000_000_000L
    private val measurements = FakeMeasurementDao()
    private val events = FakeEventDao()
    private val settings = FakeSettingsDao()
    private val simulator = SubstationSimulator(hourOf = { 12.0 }, noise = false)
    private val repo = DefaultSubstationRepository(
        api = ScadaApi.create(MockScadaInterceptor(simulator, clock = { now }, latencyMs = 0)),
        measurementDao = measurements, eventDao = events, settingsDao = settings,
        clock = { now }, storeEveryMs = 10_000
    )

    private suspend fun poll(times: Int = 1) = repeat(times) { repo.pollOnce(); now += 2_000 }

    @Test
    fun `poll updates telemetry connection and archive`() = runTest {
        poll()
        assertTrue(repo.connection.value is ConnectionState.Online)
        assertEquals(2, repo.telemetry.value!!.sections.size)
        assertTrue(repo.switchgear.value!!.isClosed(DeviceId.Q1))
        assertEquals(1, measurements.count())
        poll(3)                                   // +6 с < 10 с — новий зріз ще не пишеться
        assertEquals(1, measurements.count())
        poll(2)
        assertEquals(2, measurements.count())
    }

    @Test
    fun `switch command is executed and logged`() = runTest {
        poll()
        val r = repo.switchDevice(DeviceId.QF1, close = false)
        assertTrue(r.ok)
        assertFalse(repo.switchgear.value!!.isClosed(DeviceId.QF1))
        assertFalse(simulator.switchgear.isClosed(DeviceId.QF1))
        assertTrue(events.rows.value.any { it.category == EventCategory.OPERATION && it.code == "QF1" })
    }

    @Test
    fun `interlock violation is blocked before request`() = runTest {
        poll()
        val r = repo.switchDevice(DeviceId.QS1, close = false)
        assertFalse(r.ok)
        assertTrue(simulator.switchgear.isClosed(DeviceId.QS1))
        assertTrue(events.rows.value.any { it.code == "BLOCKED" })
    }

    @Test
    fun `server validation error is parsed from http body`() = runTest {
        poll()
        val r = repo.setTap(1, 12)
        assertFalse(r.ok)
        assertTrue(r.message, r.message.contains("поза діапазоном"))
    }

    @Test
    fun `link failure switches to offline with backoff and recovers`() = runTest {
        poll()
        repo.setScenario(Scenario(linkFailure = true))
        poll()
        val offline = repo.connection.value as ConnectionState.Offline
        assertEquals(2, offline.retryInSec)
        poll()
        assertEquals(4, (repo.connection.value as ConnectionState.Offline).retryInSec)
        assertEquals(1, events.rows.value.count { it.code == "LINK_LOST" })   // без дублювання
        repo.setScenario(Scenario())
        poll()
        assertTrue(repo.connection.value is ConnectionState.Online)
        assertTrue(events.rows.value.any { it.code == "LINK_OK" })
    }

    @Test
    fun `abr restores supply of section after line loss`() = runTest {
        poll()
        repo.setScenario(Scenario(line1Present = false))
        poll()                                     // пуск АВР
        assertFalse(repo.telemetry.value!!.section(1).energized)
        assertTrue(events.rows.value.any { it.code == "SEC1_DEAD" && it.severity == Severity.ALARM })
        poll(2)                                    // витримка 3 с минула — АВР спрацював
        val sw = repo.switchgear.value!!
        assertFalse(sw.isClosed(DeviceId.Q3))
        assertTrue(sw.isClosed(DeviceId.QB))
        poll()
        val tel = repo.telemetry.value!!
        assertTrue(tel.section(1).energized)
        assertEquals(2, tel.section(1).suppliedBy)
        assertEquals(2, events.rows.value.count { it.category == EventCategory.AUTOMATION && it.message.startsWith("АВР") })
        assertTrue(events.rows.value.any { it.code == "SEC1_DEAD_OK" })
    }

    @Test
    fun `events are filtered and acknowledged`() = runTest {
        poll()
        repo.setScenario(Scenario(line1Present = false))
        poll()
        val alarms = repo.events(EventFilter(severity = Severity.ALARM)).first()
        assertTrue(alarms.isNotEmpty() && alarms.all { it.severity == Severity.ALARM })
        assertTrue(repo.unackedCount.first() > 0)
        repo.acknowledgeAll()
        assertEquals(0, repo.unackedCount.first())
        assertTrue(repo.events(EventFilter(onlyUnacked = true)).first().isEmpty())
    }

    @Test
    fun `settings are persisted`() = runTest {
        val s = repo.settings.first().copy(rpnSetpointKv = 10.4)
        repo.saveSettings(s)
        assertEquals(10.4, repo.settings.first().rpnSetpointKv, 1e-9)
    }

    @Test
    fun `storage preparation seeds 24h history once`() = runTest {
        repo.prepareStorage()
        val first = measurements.count()
        assertEquals(24 * 12, first)
        repo.prepareStorage()
        assertEquals(first, measurements.count())
    }
}
