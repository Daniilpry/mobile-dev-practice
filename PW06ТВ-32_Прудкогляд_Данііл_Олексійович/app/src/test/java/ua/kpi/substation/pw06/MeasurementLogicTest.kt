package ua.kpi.substation.pw06

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import ua.kpi.substation.pw06.logic.Measurement
import ua.kpi.substation.pw06.logic.MeasurementLogic
import ua.kpi.substation.pw06.logic.MeasurementQuery
import ua.kpi.substation.pw06.logic.MeasurementStore
import ua.kpi.substation.pw06.logic.SortField
import ua.kpi.substation.pw06.logic.Status
import ua.kpi.substation.pw06.logic.Validation
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.sqrt

/** Відбір, сортування, агрегація, стани та файлове сховище. */
class MeasurementLogicTest {
    @get:Rule val tmp = TemporaryFolder()
    private val s = TestData.sample

    @Test fun `без критеріїв повертає все, нові першими`() {
        val r = MeasurementLogic.apply(s, MeasurementQuery())
        assertEquals(listOf(4L, 3L, 2L, 1L), r.map { it.id })
    }

    @Test fun `фільтр за періодом включає межі`() {
        val from = TestData.t0.toLocalDate().minusDays(2)
        val to = TestData.t0.toLocalDate().minusDays(1)
        val r = MeasurementLogic.apply(s, MeasurementQuery(from = from, to = to))
        assertEquals(setOf(2L, 3L), r.map { it.id }.toSet())
    }

    @Test fun `фільтр за класом напруги`() {
        val r = MeasurementLogic.apply(s, MeasurementQuery(classes = setOf(110)))
        assertEquals(setOf(1L, 4L), r.map { it.id }.toSet())
    }

    @Test fun `комбінація періоду та класу`() {
        val r = MeasurementLogic.apply(s, MeasurementQuery(from = TestData.t0.toLocalDate(), classes = setOf(110)))
        assertEquals(listOf(4L), r.map { it.id })
    }

    @Test fun `порожній результат для майбутнього періоду`() =
        assertTrue(MeasurementLogic.apply(s, MeasurementQuery(from = LocalDate.of(2030, 1, 1))).isEmpty())

    @Test fun `сортування за навантаженням у обох напрямках`() {
        val asc = MeasurementLogic.apply(s, MeasurementQuery(sort = SortField.LOAD, descending = false)).map { it.id }
        assertEquals(listOf(2L, 1L, 4L, 3L), asc)
        assertEquals(asc.reversed(), MeasurementLogic.apply(s, MeasurementQuery(sort = SortField.LOAD, descending = true)).map { it.id })
    }

    @Test fun `сортування за температурою та назвою`() {
        assertEquals(3L, MeasurementLogic.apply(s, MeasurementQuery(sort = SortField.TEMP)).first().id)
        val byName = MeasurementLogic.apply(s, MeasurementQuery(sort = SortField.STATION, descending = false)).map { it.station }
        assertEquals(byName.sorted(), byName)
    }

    @Test fun `середнє добове навантаження групується за датою`() {
        val items = listOf(TestData.m(1, 1, load = 10.0), TestData.m(2, 1, load = 20.0), TestData.m(3, 0, load = 4.0))
        val d = MeasurementLogic.dailyAverageLoad(items)
        assertEquals(2, d.size)
        assertEquals(15.0, d[0].second, 1e-9); assertEquals(4.0, d[1].second, 1e-9)
        assertTrue(d[0].first.isBefore(d[1].first))
    }

    @Test fun `nextId для порожнього й непорожнього списку`() {
        assertEquals(1L, MeasurementLogic.nextId(emptyList()))
        assertEquals(5L, MeasurementLogic.nextId(s))
    }

    @Test fun `демонстраційні дані детерміновані та коректні`() {
        val a = MeasurementLogic.sampleData(TestData.t0); val b = MeasurementLogic.sampleData(TestData.t0)
        assertEquals(a, b); assertTrue(a.size > 20)
        a.forEach { Validation.check(it) }
        assertEquals(a.size, a.map { it.id }.toSet().size)
    }

    @Test fun `стан за температурою та відхиленням напруги`() {
        assertEquals(Status.NORMAL, Status.of(60.0, 110.0, 110))
        assertEquals(Status.WARNING, Status.of(75.0, 110.0, 110))     // межа включена
        assertEquals(Status.ALARM, Status.of(90.0, 110.0, 110))
        assertEquals(Status.WARNING, Status.of(50.0, 116.0, 110))     // +5.45 %
        assertEquals(Status.ALARM, Status.of(50.0, 99.0, 110))        // -10 %
        assertEquals(Status.NORMAL, Status.of(50.0, 100.0, 0))        // невідомий номінал
    }

    @Test fun `повна потужність S = sqrt3 U I`() {
        val m = TestData.m(1, u = 110.0, i = 250.0)
        assertTrue(abs(m.apparentMva - sqrt(3.0) * 110 * 250 / 1000) < 1e-9)
    }

    @Test fun `валідація відхиляє неможливі значення`() {
        listOf(TestData.m(1, u = 0.0), TestData.m(1, i = -1.0), TestData.m(1, temp = 500.0), TestData.m(1, load = -3.0)).forEach {
            var failed = false
            try { Validation.check(it) } catch (e: IllegalArgumentException) { failed = true }
            assertTrue("мало бути відхилено: $it", failed)
        }
    }

    @Test fun `сховище записує й читає CSV та JSON`() {
        val store = MeasurementStore(tmp.newFolder("data"))
        store.saveCsv(s); store.saveJson(s)
        assertEquals(s, store.loadCsv().items); assertEquals(s, store.loadJson().items)
    }

    @Test fun `читання відсутнього файлу повертає помилку без винятку`() {
        val r = MeasurementStore(tmp.newFolder("empty")).loadCsv()
        assertFalse(r.ok); assertTrue(r.items.isEmpty())
    }

    @Test fun `пошкоджений файл не руйнує читання`() {
        val dir = tmp.newFolder("bad"); val store = MeasurementStore(dir)
        store.csvFile.writeText("це не CSV\nсовсем")
        val r = store.loadCsv()
        assertFalse(r.ok); assertTrue(r.items.isEmpty())
    }

    @Test fun `Measurement порівнюється за значенням`() =
        assertEquals(TestData.m(1), Measurement(1, TestData.t0, "ПС «Дарниця»", 110, 110.0, 200.0, 60.0, 10.0))
}
