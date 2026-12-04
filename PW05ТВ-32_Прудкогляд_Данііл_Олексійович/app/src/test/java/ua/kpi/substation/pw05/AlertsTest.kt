package ua.kpi.substation.pw05

import org.junit.Assert.*
import org.junit.Test
import ua.kpi.substation.pw05.logic.*

/** Тести логіки сповіщень (ПЗ 18): антидублювання, ескалація, snooze, категорії, push-JSON. */
class AlertsTest {
    private val k = SensorKind.OIL_TEMP

    @Test fun firstWarningNotifiesThenCooldown() {
        val d = AlertDecider(60_000)
        assertTrue(d.shouldNotify(k, Level.WARNING, 0))
        assertFalse(d.shouldNotify(k, Level.WARNING, 10_000))
        assertTrue(d.shouldNotify(k, Level.WARNING, 61_000))
    }

    @Test fun escalationNotifiesImmediately() {
        val d = AlertDecider(60_000)
        d.shouldNotify(k, Level.WARNING, 0)
        assertTrue(d.shouldNotify(k, Level.ALARM, 1_000))
        assertFalse(d.shouldNotify(k, Level.ALARM, 2_000))
    }

    @Test fun normalResetsState() {
        val d = AlertDecider(60_000)
        d.shouldNotify(k, Level.ALARM, 0)
        assertFalse(d.shouldNotify(k, Level.NORMAL, 1_000))
        assertTrue(d.shouldNotify(k, Level.WARNING, 2_000))
    }

    @Test fun deescalationIsSilentButReescalationNotifies() {
        val d = AlertDecider(60_000)
        d.shouldNotify(k, Level.ALARM, 0)
        assertFalse(d.shouldNotify(k, Level.WARNING, 1_000))
        assertTrue(d.shouldNotify(k, Level.ALARM, 2_000))
    }

    @Test fun snoozeSuppresses() {
        val d = AlertDecider(1_000)
        d.snooze(k, 100_000)
        assertFalse(d.shouldNotify(k, Level.ALARM, 50_000))
        assertTrue(d.shouldNotify(k, Level.ALARM, 100_001))
    }

    @Test fun kindsAreIndependent() {
        val d = AlertDecider(60_000)
        assertTrue(d.shouldNotify(SensorKind.OIL_TEMP, Level.WARNING, 0))
        assertTrue(d.shouldNotify(SensorKind.CURRENT, Level.WARNING, 0))
    }

    @Test fun categories() {
        val on = setOf(AlertCategory.TEMPERATURE)
        assertTrue(isCategoryEnabled(SensorKind.OIL_TEMP, on))
        assertFalse(isCategoryEnabled(SensorKind.CURRENT, on))
        assertFalse(isCategoryEnabled(SensorKind.LIGHT, AlertCategory.values().toSet())) // для освітленості сповіщень немає
    }

    @Test fun pushRoundTrip() {
        val p = PushPayload("transformer_alert", "Перегрів Т-1", "Масло 92 °C", "high")
        val parsed = PushPayload.parse(p.toJson())
        assertEquals(p, parsed)
        assertEquals(Level.ALARM, parsed!!.level())
    }

    @Test fun pushMissingFieldsRejected() {
        assertNull(PushPayload.parse("""{"type":"x","title":"тільки заголовок"}"""))
        assertNull(PushPayload.parse("не json"))
    }

    @Test fun pushDefaults() {
        val p = PushPayload.parse("""{"title":"a","body":"b"}""")!!
        assertEquals("generic", p.type)
        assertEquals(Level.NORMAL, p.level())
        assertEquals(Level.WARNING, PushPayload("t", "a", "b", "MEDIUM").level())
    }
}
