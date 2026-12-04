package ua.kpi.substation.rgr.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Завдання 3: АВР секцій 10 кВ та АРН трансформаторів. */
class AutomationLogicTest {
    private val settings = AutomationSettings()
    private val normal = SwitchgearState(SubstationConfig.normalPositions)

    private fun telemetry(u1: Double, u2: Double, tap1: Int = 0, tap2: Int = 0, t1On: Boolean = true) = Telemetry(
        timestamp = 0, frequencyHz = 50.0, line1Kv = if (t1On) 115.0 else 0.0, line2Kv = 115.0,
        sections = listOf(
            SectionTelemetry(1, u1, 300.0, 5.0, 2.0, 0.92, u1 > 0, if (u1 > 0) 1 else null),
            SectionTelemetry(2, u2, 300.0, 5.0, 2.0, 0.92, u2 > 0, if (u2 > 0) 2 else null)
        ),
        transformers = listOf(
            TransformerTelemetry(1, 5.0, 20.0, 50.0, tap1, t1On),
            TransformerTelemetry(2, 5.0, 20.0, 50.0, tap2, true)
        )
    )

    @Test
    fun `abr waits for time delay before acting`() {
        val tel = telemetry(0.0, 10.4)
        val d1 = AutomationLogic.evaluate(tel, normal, settings, AutomationState(), now = 1_000)
        assertTrue(d1.actions.isEmpty())
        assertEquals(1_000L, d1.state.abrSince[1])
        val d2 = AutomationLogic.evaluate(tel, normal, settings, d1.state, now = 3_500)
        assertTrue(d2.actions.isEmpty())
        assertTrue(d2.status.abr.first().contains("пуск АВР"))
    }

    @Test
    fun `abr opens input breaker and closes bus coupler`() {
        val tel = telemetry(0.0, 10.4)
        val start = AutomationLogic.evaluate(tel, normal, settings, AutomationState(), now = 0).state
        val d = AutomationLogic.evaluate(tel, normal, settings, start, now = 3_000)
        val commands = d.actions.map { it.command }
        assertEquals(listOf(ControlCommand.Switch(DeviceId.Q3, false), ControlCommand.Switch(DeviceId.QB, true)), commands)
        assertTrue(d.state.abrSince.isEmpty())
    }

    @Test
    fun `abr is blocked without reserve voltage`() {
        val tel = telemetry(0.0, 0.0)
        val start = AutomationLogic.evaluate(tel, normal, settings, AutomationState(), now = 0).state
        val d = AutomationLogic.evaluate(tel, normal, settings, start, now = 10_000)
        assertTrue(d.actions.none { it.command is ControlCommand.Switch })
        assertTrue(d.status.abr.first().contains("резерв відсутній"))
    }

    @Test
    fun `abr does nothing when disabled`() {
        val tel = telemetry(0.0, 10.4)
        val off = settings.copy(abrEnabled = false)
        val start = AutomationLogic.evaluate(tel, normal, off, AutomationState(), now = 0).state
        val d = AutomationLogic.evaluate(tel, normal, off, start, now = 60_000)
        assertTrue(d.actions.isEmpty())
    }

    @Test
    fun `rpn raises tap when voltage is low`() {
        val tel = telemetry(10.1, 10.5, tap1 = 2)
        val start = AutomationLogic.evaluate(tel, normal, settings, AutomationState(), now = 0).state
        val d = AutomationLogic.evaluate(tel, normal, settings, start, now = 5_000)
        assertEquals(listOf<ControlCommand>(ControlCommand.Tap(1, 3)), d.actions.map { it.command })
    }

    @Test
    fun `rpn lowers tap when voltage is high`() {
        val tel = telemetry(10.5, 10.9)
        val start = AutomationLogic.evaluate(tel, normal, settings, AutomationState(), now = 0).state
        val d = AutomationLogic.evaluate(tel, normal, settings, start, now = 5_000)
        assertEquals(listOf<ControlCommand>(ControlCommand.Tap(2, -1)), d.actions.map { it.command })
    }

    @Test
    fun `rpn keeps tap inside deadband`() {
        val tel = telemetry(10.35, 10.65)
        val d = AutomationLogic.evaluate(tel, normal, settings, AutomationState(), now = 100_000)
        assertTrue(d.actions.isEmpty())
        assertTrue(d.state.rpnSince.isEmpty())
    }

    @Test
    fun `rpn stops at extreme tap`() {
        val tel = telemetry(9.6, 10.5, tap1 = 9)
        val start = AutomationLogic.evaluate(tel, normal, settings, AutomationState(), now = 0).state
        val d = AutomationLogic.evaluate(tel, normal, settings, start, now = 60_000)
        assertTrue(d.actions.isEmpty())
        assertTrue(d.status.rpn.first().contains("крайньому"))
    }
}
