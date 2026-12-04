package ua.kpi.substation.pw03

import org.junit.Assert.*
import org.junit.Test
import ua.kpi.substation.pw03.data.mock.JwtCodec
import ua.kpi.substation.pw03.data.remote.SubstationDto
import ua.kpi.substation.pw03.domain.*

class JwtAndDtoTest {
    @Test fun jwt_roundTrip_containsRoleAndExpiry() {
        val t = JwtCodec.issue("operator", Role.OPERATOR, 1_000_000, 60)
        assertEquals(3, t.split(".").size)
        val s = JwtCodec.decode(t)!!
        assertEquals("operator", s.username); assertEquals(Role.OPERATOR, s.role)
        assertEquals(1_000L + 60, s.expiresAtMs / 1000)
    }

    @Test fun jwt_verify_detectsExpiredTamperedAndGarbage() {
        val t = JwtCodec.issue("viewer", Role.VIEWER, 0, 10)
        assertTrue(JwtCodec.verify(t, 5_000) is JwtCodec.Verdict.Ok)
        assertEquals(JwtCodec.Verdict.Expired, JwtCodec.verify(t, 11_000))
        assertEquals(JwtCodec.Verdict.Invalid, JwtCodec.verify(t.dropLast(3) + "AAA", 5_000))
        assertNull(JwtCodec.decode("не-токен"))
    }

    @Test fun dto_validData_mapsToDomain() {
        val s = SubstationDto(7, "ПС", 110, 80.0, 100.0, 70.0, false).toDomain()
        assertEquals(80.0, s.loadPercent, 0.001); assertEquals(LoadStatus.HIGH, s.status)
        assertEquals(Origin.REMOTE, s.origin); assertFalse(s.breakerClosed)
    }

    @Test fun dto_invalidData_throwsParseError() {
        val bad = listOf(
            SubstationDto(null, "x", 110, 1.0, 1.0, 1.0, true),
            SubstationDto(1, " ", 110, 1.0, 1.0, 1.0, true),
            SubstationDto(1, "x", 110, 1.0, 0.0, 1.0, true),
            SubstationDto(1, "x", 110, -5.0, 10.0, 1.0, true)
        )
        bad.forEach { dto ->
            val e = runCatching { dto.toDomain() }.exceptionOrNull() as AppException
            assertTrue(e.error is AppError.Parse)
        }
    }

    @Test fun substation_status_and_overheat() {
        fun s(load: Double, t: Double) = Substation(1, "x", 110, load, 100.0, t, true, Origin.LOCAL)
        assertEquals(LoadStatus.NORMAL, s(79.9, 20.0).status)
        assertEquals(LoadStatus.OVERLOAD, s(100.1, 20.0).status)
        assertTrue(s(10.0, 86.0).overheated)
    }
}
