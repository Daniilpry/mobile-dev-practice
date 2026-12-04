package ua.kpi.substation.pw01

import org.junit.Assert.*
import org.junit.Test
import ua.kpi.substation.pw01.logic.*

/** Unit-тести бізнес-логіки підстанції. */
class SubstationCalculatorTest {
    @Test fun apparentPower_threePhase() {
        // S = √3 · 110 кВ · 100 А ≈ 19052.56 кВА
        assertEquals(19052.56, SubstationCalculator.apparentPowerKva(110.0, 100.0), 0.01)
    }
    @Test fun loadPercent_andStatus() {
        val r = SubstationCalculator.calculate(110.0, 120.0, 0.92, 25000.0)
        // S ≈ 22863 кВА → 91.5 % від 25000 кВА → підвищене навантаження
        assertEquals(91.45, r.loadPercent, 0.1)
        assertEquals(LoadStatus.WARNING, r.status)
        assertEquals(LoadStatus.OVERLOAD, SubstationCalculator.statusFor(120.0))
    }
    @Test fun parsePositive_acceptsComma() {
        assertEquals(0.92, SubstationCalculator.parsePositive("0,92")!!, 1e-9)
        assertNull(SubstationCalculator.parsePositive("-5"))
        assertNull(SubstationCalculator.parsePositive("abc"))
    }
    @Test fun validator_rules() {
        assertNotNull(AuthValidator.validatePassword("abc"))
        assertNull(AuthValidator.validatePassword("secret1"))
        assertNotNull(AuthValidator.validateEmail("not-an-email"))
        assertNotNull(AuthValidator.validateConfirm("a1b2c3", "a1b2c4"))
    }
}
