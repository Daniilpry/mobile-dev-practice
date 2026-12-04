package ua.kpi.substation.pw05

import org.junit.Assert.*
import org.junit.Test
import ua.kpi.substation.pw05.logic.*

/** Тести порогів, перевірки коректності, симулятора та таблиці датчиків (ПЗ 17). */
class TelemetryTest {
    private val th = Thresholds()

    @Test fun gradeBoundaries() {
        assertEquals(Level.NORMAL, grade(74.9f, 75f, 90f))
        assertEquals(Level.WARNING, grade(75f, 75f, 90f))
        assertEquals(Level.ALARM, grade(90f, 75f, 90f))
    }

    @Test fun thresholdsPerKind() {
        assertEquals(Level.WARNING, th.levelOf(SensorKind.OIL_TEMP, 80f))
        assertEquals(Level.ALARM, th.levelOf(SensorKind.CURRENT, RATED_CURRENT_A * 0.97f))
        assertEquals(Level.NORMAL, th.levelOf(SensorKind.CURRENT, RATED_CURRENT_A * 0.5f))
        assertEquals(Level.WARNING, th.levelOf(SensorKind.VOLTAGE, 116f)) // +5,5 %
        assertEquals(Level.ALARM, th.levelOf(SensorKind.VOLTAGE, 98f))     // -10,9 %
        assertEquals(Level.NORMAL, th.levelOf(SensorKind.LIGHT, 99999f))
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidThresholdsRejected() { Thresholds(tempWarn = 95f, tempAlarm = 90f) }

    @Test fun plausibility() {
        assertTrue(isPlausible(SensorKind.OIL_TEMP, 60f))
        assertFalse(isPlausible(SensorKind.OIL_TEMP, 500f))
        assertFalse(isPlausible(SensorKind.VOLTAGE, Float.NaN))
        assertFalse(isPlausible(SensorKind.CURRENT, -1f))
    }

    @Test fun smootherConvergesAndDampsSpike() {
        val s = Smoother(0.5f)
        assertEquals(10f, s.next(10f), 1e-6f)
        assertEquals(15f, s.next(20f), 1e-6f)
        assertEquals(17.5f, s.next(20f), 1e-6f)
    }

    @Test fun simulatorNormalStaysBelowWarning() {
        val sim = Simulator(1)
        repeat(300) {
            val v = sim.step(false, 20f)
            assertTrue(v.getValue(SensorKind.OIL_TEMP) < 75f) // нижче порога попередження
            assertTrue(isPlausible(SensorKind.CURRENT, v.getValue(SensorKind.CURRENT)))
        }
    }

    @Test fun simulatorOverloadReachesAlarm() {
        val sim = Simulator(2)
        var last = emptyMap<SensorKind, Float>()
        repeat(40) { last = sim.step(true, 20f) }
        assertEquals(Level.ALARM, th.levelOf(SensorKind.OIL_TEMP, last.getValue(SensorKind.OIL_TEMP)))
        assertEquals(Level.ALARM, th.levelOf(SensorKind.CURRENT, last.getValue(SensorKind.CURRENT)))
    }

    private fun snap() = Snapshot(
        0, mapOf(SensorKind.OIL_TEMP to 80f, SensorKind.CURRENT to 300f, SensorKind.VOLTAGE to 110f,
            SensorKind.AMBIENT_TEMP to 22f, SensorKind.LIGHT to 100f, SensorKind.VIBRATION to 0.1f),
        mapOf(SensorKind.AMBIENT_TEMP to Source.HARDWARE, SensorKind.LIGHT to Source.HARDWARE)
    )

    @Test fun rowsFilterBySourceAndLevel() {
        val rows = buildRows(snap(), th)
        assertEquals(6, rows.size)
        val all = SensorKind.values().toSet()
        val hw = filterSortRows(rows, all, SourceFilter.HARDWARE, Level.values().toSet(), SortKey.NAME, true)
        assertEquals(setOf(SensorKind.AMBIENT_TEMP, SensorKind.LIGHT), hw.map { it.kind }.toSet())
        val warn = filterSortRows(rows, all, SourceFilter.ALL, setOf(Level.WARNING), SortKey.NAME, true)
        assertEquals(listOf(SensorKind.OIL_TEMP), warn.map { it.kind })
        val selected = filterSortRows(rows, setOf(SensorKind.LIGHT), SourceFilter.ALL, Level.values().toSet(), SortKey.NAME, true)
        assertEquals(1, selected.size)
    }

    @Test fun rowsSort() {
        val rows = buildRows(snap(), th)
        val all = SensorKind.values().toSet(); val lv = Level.values().toSet()
        val asc = filterSortRows(rows, all, SourceFilter.ALL, lv, SortKey.VALUE, true).map { it.value }
        assertEquals(asc.sorted(), asc)
        val desc = filterSortRows(rows, all, SourceFilter.ALL, lv, SortKey.VALUE, false).map { it.value }
        assertEquals(asc.reversed(), desc)
        val byLevel = filterSortRows(rows, all, SourceFilter.ALL, lv, SortKey.LEVEL, false)
        assertEquals(Level.WARNING, byLevel.first().level)
    }

    @Test fun powerFormula() {
        // 630 А · 110 кВ · √3 · 0,95 ≈ 114 МВт
        assertEquals(114f, powerMw(630f, 110f), 0.5f)
    }
}
