package ua.kpi.substation.rgr.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Завдання 1, 4, 5: сигналізація, модель підстанції та аналітика режимів. */
class AlarmAndAnalyticsTest {
    private val s = AutomationSettings()

    // ---------------- Сигналізація ----------------
    private fun sim(hour: Double = 12.0) = SubstationSimulator(hourOf = { hour }, noise = false)

    @Test
    fun `normal mode produces no alarms`() {
        val tel = sim().step(0)
        assertTrue(AlarmLogic.evaluate(tel, s).isEmpty())
    }

    @Test
    fun `line loss raises alarm and dead section`() {
        val m = sim().apply { setScenario(Scenario(line1Present = false)) }
        val alarms = AlarmLogic.evaluate(m.step(0), s)
        assertTrue("W1_LOST" in alarms)
        assertTrue("SEC1_DEAD" in alarms)
        assertEquals(Severity.ALARM, alarms.getValue("SEC1_DEAD").severity)
    }

    @Test
    fun `overload is detected`() {
        // Вечірній максимум, обидві секції після АВР живляться від Т2.
        val m = sim(19.5).apply {
            setScenario(Scenario(line1Present = false, loadMultiplier = 1.2)); applySwitch(DeviceId.Q3, false); applySwitch(DeviceId.QB, true)
        }
        val alarms = AlarmLogic.evaluate(m.step(0), s)
        assertTrue("T2_OVL" in alarms)
    }

    @Test
    fun `diff reports only changes`() {
        val a = ActiveAlarm("A", Severity.ALARM, "a")
        val b = ActiveAlarm("B", Severity.WARNING, "b")
        val c = ActiveAlarm("C", Severity.WARNING, "c")
        val d = AlarmLogic.diff(mapOf("A" to a, "B" to b), mapOf("B" to b, "C" to c))
        assertEquals(listOf(c), d.raised)
        assertEquals(listOf(a), d.cleared)
    }

    @Test
    fun `voltage severity follows settings and standard`() {
        assertEquals(Severity.INFO, AlarmLogic.voltageSeverity(10.5, s))
        assertEquals(Severity.WARNING, AlarmLogic.voltageSeverity(9.3, s))
        assertEquals(Severity.ALARM, AlarmLogic.voltageSeverity(8.8, s))
    }

    // ---------------- Модель ----------------
    @Test
    fun `bus coupler transfers section to other transformer`() {
        val m = sim()
        m.setScenario(Scenario(line1Present = false))
        m.applySwitch(DeviceId.Q3, false)
        m.applySwitch(DeviceId.QB, true)
        val tel = m.step(0)
        assertEquals(2, tel.section(1).suppliedBy)
        assertTrue(tel.section(1).energized)
        assertEquals(0.0, tel.transformer(1).loadMva, 1e-9)
        assertTrue(tel.transformer(2).loadMva > 10)
    }

    @Test
    fun `higher tap raises low side voltage`() {
        val u0 = SubstationSimulator.lowVoltage(0, 115.0, 10.0)
        val u3 = SubstationSimulator.lowVoltage(3, 115.0, 10.0)
        assertEquals(10.5 * 0.0534, u3 - u0, 1e-6)
    }

    @Test
    fun `load profile has evening peak`() {
        assertTrue(SubstationSimulator.loadProfile(19.5) > SubstationSimulator.loadProfile(9.0))
        assertTrue(SubstationSimulator.loadProfile(3.0) < 0.6)
    }

    // ---------------- Аналітика ----------------
    @Test
    fun `economic threshold matches formula`() {
        assertEquals(16.14, LoadAnalytics.economicThresholdMva(), 0.01)
        assertEquals(145.0, LoadAnalytics.transformerLossKw(1.0), 1e-9)
    }

    private fun point(h: Int, load: Double, p: Double, u: Double = 10.4) = MeasurementPoint(
        timestamp = h * 3_600_000L, u1 = u, u2 = u, p1 = p, p2 = p, q1 = 0.0, q2 = 0.0,
        t1LoadPct = load, t2LoadPct = load, t1Oil = 50.0, t2Oil = 50.0, tap1 = 0, tap2 = 0,
        t1On = true, t2On = true, frequency = 50.0
    )

    @Test
    fun `analyze computes energy losses and indicators`() {
        val pts = (0..4).map { point(it, 20.0, 5.0) }
        val r = LoadAnalytics.analyze(pts, s)!!
        assertEquals(4.0, r.periodHours, 1e-9)
        assertEquals(40.0, r.energyMwh, 1e-9)                 // (5+5) МВт × 4 год
        assertEquals(1.0, r.avgPowerFactor, 1e-9)
        assertEquals(1.0, r.voltageWithin10Pct, 1e-9)
        val t1 = r.transformers.first()
        assertEquals(20.0, t1.avgLoadPct, 1e-9)
        assertEquals(1.0, t1.fillFactor, 1e-9)
        assertEquals(0.1192, t1.lossesMwh, 1e-3)              // (25 + 120·0,04) кВт × 4 год
        assertEquals(1.0, r.lowLoadShare, 1e-9)               // 10 МВА < 16,14 МВА
        assertTrue(r.recommendations.any { it.contains("одним трансформатором") })
    }

    @Test
    fun `analyze detects overload hours`() {
        val pts = listOf(point(0, 50.0, 5.0), point(1, 120.0, 5.0), point(2, 120.0, 5.0))
        val r = LoadAnalytics.analyze(pts, s)!!
        assertEquals(1.0, r.transformers[0].overloadHours, 1e-9)
        assertTrue(r.recommendations.any { it.contains("перевищує") })
    }

    @Test
    fun `analyze needs at least two points`() {
        assertNull(LoadAnalytics.analyze(listOf(point(0, 10.0, 1.0)), s))
    }

    @Test
    fun `csv has header and one line per point`() {
        val csv = LoadAnalytics.toCsv(listOf(point(1, 10.0, 1.0), point(0, 10.0, 1.0))).trim().lines()
        assertEquals(3, csv.size)
        assertTrue(csv[0].startsWith("time;U1_kV"))
        assertEquals(14, csv[1].split(';').size)
    }
}
