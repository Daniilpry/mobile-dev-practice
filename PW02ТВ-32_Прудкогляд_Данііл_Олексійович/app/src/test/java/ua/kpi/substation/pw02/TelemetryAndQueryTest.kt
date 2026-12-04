package ua.kpi.substation.pw02

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random
import ua.kpi.substation.pw02.logic.*

/** Unit-тести аналізу телеметрії, станцій, фільтрації/сортування записів і імітатора. */
class TelemetryAndQueryTest {
    private val north = Stations.byId("north")

    @Test fun nominalCurrent_matchesFormula() {
        // I = 25 МВА / (√3 · 110 кВ) ≈ 131,2 А
        assertEquals(131.2, north.nominalCurrentA, 0.1)
    }

    @Test fun unknownStation_fallsBackToFirst() {
        assertEquals(Stations.all.first(), Stations.byId("???"))
        assertEquals(Stations.all.first(), Stations.byId(null))
    }

    @Test fun status_normal() =
        assertEquals(GridStatus.NORMAL, TelemetryAnalyzer.status(north, Reading(110.0, 100.0, 60.0)))

    @Test fun status_warning_byTemperature() =
        assertEquals(GridStatus.WARNING, TelemetryAnalyzer.status(north, Reading(110.0, 120.0, 85.0)))

    @Test fun status_alarm_byTemperature() =
        assertEquals(GridStatus.ALARM, TelemetryAnalyzer.status(north, Reading(110.0, 120.0, 96.0)))

    @Test fun status_alarm_byVoltageSag() =
        assertEquals(GridStatus.ALARM, TelemetryAnalyzer.status(north, Reading(95.0, 120.0, 60.0)))

    @Test fun status_alarm_byOverload() =
        assertEquals(GridStatus.ALARM, TelemetryAnalyzer.status(north, Reading(110.0, 160.0, 60.0)))

    @Test fun loadPercent_atNominalCurrentIs100() =
        assertEquals(100.0, TelemetryAnalyzer.loadPercent(north, Reading(110.0, north.nominalCurrentA, 50.0)), 1e-6)

    @Test fun reasons_emptyForNormal_nonEmptyForAlarm() {
        assertTrue(TelemetryAnalyzer.reasons(north, Reading(110.0, 100.0, 50.0)).isEmpty())
        assertTrue(TelemetryAnalyzer.reasons(north, Reading(110.0, 100.0, 99.0)).isNotEmpty())
    }

    private fun rec(id: Long, st: String, t: Double, u: Double, time: Long) =
        MeasurementRecord(id, Stations.byId(st), Reading(u, 100.0, t), "", time)

    private val data = listOf(
        rec(1, "north", 50.0, 110.0, 100), rec(2, "east", 97.0, 35.0, 300), rec(3, "north", 70.0, 108.0, 200)
    )

    @Test fun query_filterByStation() {
        val r = RecordQueryEngine.apply(data, RecordQuery(stationId = "north"))
        assertEquals(listOf(3L, 1L), r.map { it.id })   // нові першими
    }

    @Test fun query_onlyProblems() {
        val r = RecordQueryEngine.apply(data, RecordQuery(onlyProblems = true))
        assertEquals(listOf(2L), r.map { it.id })
    }

    @Test fun query_sorts() {
        assertEquals(listOf(1L, 3L, 2L), RecordQueryEngine.apply(data, RecordQuery(sort = SortOrder.OLDEST)).map { it.id })
        assertEquals(listOf(2L, 3L, 1L), RecordQueryEngine.apply(data, RecordQuery(sort = SortOrder.TEMP_DESC)).map { it.id })
        assertEquals(listOf(1L, 3L, 2L), RecordQueryEngine.apply(data, RecordQuery(sort = SortOrder.VOLTAGE_DESC)).map { it.id })
    }

    @Test fun summarize_emptyAndNonEmpty() {
        assertEquals(0, RecordQueryEngine.summarize(emptyList()).count)
        val s = RecordQueryEngine.summarize(data)
        assertEquals(3, s.count)
        assertEquals(72.333, s.avgTemperature, 0.01)
        assertEquals(97.0, s.maxTemperature, 1e-9)
    }

    @Test fun demoData_containsProblemRecords() {
        val demo = DemoData.generate(1_000_000L)
        assertTrue(demo.size >= 5)
        assertTrue(demo.any { TelemetryAnalyzer.status(it.draft.station, it.draft.reading) == GridStatus.ALARM })
        assertTrue(demo.all { it.createdAt <= 1_000_000L })
    }

    @Test fun simulator_isDeterministicWithSeed_andStressHeatsUp() {
        val a = SimulatedTelemetrySource(Random(1)); val b = SimulatedTelemetrySource(Random(1))
        repeat(5) { assertEquals(a.next(north, false), b.next(north, false)) }
        val s = SimulatedTelemetrySource(Random(2))
        var last = s.next(north, true)
        repeat(30) { last = s.next(north, true) }
        assertTrue("температура під навантаженням має зрости", last.temperatureC > 75.0)
    }
}
