package ua.kpi.substation.pw02

import org.junit.Assert.*
import org.junit.Test
import ua.kpi.substation.pw02.logic.*

/** Unit-тести валідації форми (ПЗ 6): виконуються на JVM, без емулятора. */
class MeasurementValidatorTest {

    private fun input(u: String = "110", i: String = "100", t: String = "60", c: String = "") =
        FormInput(stationId = "north", voltage = u, current = i, temperature = t, comment = c)

    @Test fun parseNumber_acceptsCommaAndSpaces() {
        assertEquals(110.5, MeasurementValidator.parseNumber(" 110,5 ")!!, 1e-9)
        assertNull(MeasurementValidator.parseNumber("abc"))
        assertNull(MeasurementValidator.parseNumber("NaN"))
        assertNull(MeasurementValidator.parseNumber("Infinity"))
    }

    @Test fun emptyFields_areRequired() {
        assertEquals("Поле обов'язкове", MeasurementValidator.validateVoltage(""))
        assertEquals("Поле обов'язкове", MeasurementValidator.validateCurrent("  "))
    }

    @Test fun nonNumeric_isRejected() {
        assertNotNull(MeasurementValidator.validateTemperature("гаряче"))
    }

    @Test fun voltageRange_boundaries() {
        assertNull(MeasurementValidator.validateVoltage("0,1"))
        assertNull(MeasurementValidator.validateVoltage("800"))
        assertNotNull(MeasurementValidator.validateVoltage("0"))
        assertNotNull(MeasurementValidator.validateVoltage("800,1"))
    }

    @Test fun currentRange_boundaries() {
        assertNull(MeasurementValidator.validateCurrent("0"))
        assertNull(MeasurementValidator.validateCurrent("3000"))
        assertNotNull(MeasurementValidator.validateCurrent("-1"))
        assertNotNull(MeasurementValidator.validateCurrent("3001"))
    }

    @Test fun temperatureRange_boundaries() {
        assertNull(MeasurementValidator.validateTemperature("-50"))
        assertNull(MeasurementValidator.validateTemperature("150"))
        assertNotNull(MeasurementValidator.validateTemperature("-50,1"))
        assertNotNull(MeasurementValidator.validateTemperature("151"))
    }

    @Test fun comment_lengthLimit() {
        assertNull(MeasurementValidator.validateComment("a".repeat(80)))
        assertNotNull(MeasurementValidator.validateComment("a".repeat(81)))
    }

    @Test fun validForm_producesDraft_withoutWarnings() {
        val r = MeasurementValidator.validate(input(c = "  обхід  "))
        assertTrue(r.isValid)
        assertEquals("обхід", r.draft!!.comment)
        assertEquals(110.0, r.draft!!.reading.voltageKv, 1e-9)
        assertTrue(r.warnings.isEmpty())
    }

    @Test fun invalidForm_collectsAllErrors_noDraft() {
        val r = MeasurementValidator.validate(input(u = "", i = "x", t = "999"))
        assertFalse(r.isValid)
        assertNull(r.draft)
        assertEquals(setOf(Field.VOLTAGE, Field.CURRENT, Field.TEMPERATURE), r.errors.keys)
    }

    @Test fun dangerousValues_giveWarnings_butStayValid() {
        val r = MeasurementValidator.validate(input(t = "97"))
        assertTrue(r.isValid)
        assertTrue(r.warnings.isNotEmpty())
    }

    @Test fun visibleErrors_onlyTouchedUntilSubmitted() {
        val r = MeasurementValidator.validate(input(u = "", i = ""))
        val touched = MeasurementValidator.visibleErrors(r, setOf(Field.VOLTAGE), submitted = false)
        assertEquals(setOf(Field.VOLTAGE), touched.keys)
        val all = MeasurementValidator.visibleErrors(r, emptySet(), submitted = true)
        assertEquals(setOf(Field.VOLTAGE, Field.CURRENT), all.keys)
    }
}
