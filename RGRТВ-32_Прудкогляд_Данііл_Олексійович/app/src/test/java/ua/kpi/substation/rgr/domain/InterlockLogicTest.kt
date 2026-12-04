package ua.kpi.substation.rgr.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Завдання 2: оперативні блокування комутаційних апаратів. */
class InterlockLogicTest {
    private val normal = SwitchgearState(SubstationConfig.normalPositions)

    @Test
    fun `breaker can be opened in normal scheme`() {
        assertTrue(InterlockLogic.check(normal, DeviceId.Q1, close = false).allowed)
    }

    @Test
    fun `disconnector cannot be operated under load`() {
        val r = InterlockLogic.check(normal, DeviceId.QS1, close = false)
        assertFalse(r.allowed)
        assertTrue(r.reason.contains("Q1"))
    }

    @Test
    fun `disconnector can be opened after its breaker`() {
        val s = normal.with(DeviceId.Q1, false)
        assertTrue(InterlockLogic.check(s, DeviceId.QS1, close = false).allowed)
    }

    @Test
    fun `earthing switch requires whole circuit to be open`() {
        val partly = normal.with(DeviceId.Q1, false).with(DeviceId.QS1, false)
        val r = InterlockLogic.check(partly, DeviceId.QE1, close = true)
        assertFalse(r.allowed)
        assertTrue(r.reason.contains("Q3"))
        val open = partly.with(DeviceId.Q3, false)
        assertTrue(InterlockLogic.check(open, DeviceId.QE1, close = true).allowed)
    }

    @Test
    fun `breaker of earthed circuit cannot be closed`() {
        val earthed = normal.with(DeviceId.Q1, false).with(DeviceId.QS1, false).with(DeviceId.Q3, false).with(DeviceId.QE1, true)
        assertFalse(InterlockLogic.check(earthed, DeviceId.Q1, close = true).allowed)
        assertFalse(InterlockLogic.check(earthed, DeviceId.QS1, close = true).allowed)
        assertFalse(InterlockLogic.check(earthed, DeviceId.Q3, close = true).allowed)
    }

    @Test
    fun `parallel operation of transformers is forbidden`() {
        val r = InterlockLogic.check(normal, DeviceId.QB, close = true)
        assertFalse(r.allowed)
        assertTrue(r.reason.contains("Паралельна"))
        val afterAbr = normal.with(DeviceId.Q3, false)
        assertTrue(InterlockLogic.check(afterAbr, DeviceId.QB, close = true).allowed)
        assertFalse(InterlockLogic.check(afterAbr.with(DeviceId.QB, true), DeviceId.Q3, close = true).allowed)
    }

    @Test
    fun `command to current position is rejected`() {
        assertFalse(InterlockLogic.check(normal, DeviceId.Q1, close = true).allowed)
    }

    @Test
    fun `allowed actions covers every device`() {
        val map = InterlockLogic.allowedActions(normal)
        assertEquals(DeviceId.entries.size, map.size)
        assertTrue(map.getValue(DeviceId.QF1).allowed)
        assertFalse(map.getValue(DeviceId.QE2).allowed)
    }
}
