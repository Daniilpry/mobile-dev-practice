package ua.kpi.substation.pw06

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.kpi.substation.pw06.logic.ReportLogic

/** Форматування та підсумки PDF-звіту. */
class ReportLogicTest {
    @Test fun `fmt використовує крапку незалежно від локалі`() {
        assertEquals("12.3", ReportLogic.fmt(12.34)); assertEquals("12", ReportLogic.fmt(12.4, 0)); assertEquals("0.50", ReportLogic.fmt(0.5, 2))
    }

    @Test fun `summarize рахує підсумки`() {
        val s = ReportLogic.summarize(TestData.sample)
        assertEquals(4, s.count); assertEquals(3, s.stations)
        assertEquals(11.75, s.avgLoadMw, 1e-9)
        assertEquals(93.0, s.maxTempC, 1e-9); assertEquals("ПС «Північна»", s.maxTempStation)
        // аварії: id3 (93 °C) та id4 (напруга +9.5 %, але <10 %) → лише id3; попередження: id2 (80 °C), id4
        assertEquals(1, s.alarms); assertEquals(2, s.warnings)
    }

    @Test fun `summarize порожнього списку безпечний`() {
        val s = ReportLogic.summarize(emptyList())
        assertEquals(0, s.count); assertEquals("Даних для аналізу немає", ReportLogic.verdict(s))
    }

    @Test fun `verdict відображає рівень ризику`() {
        assertEquals("Мережа працює в нормі", ReportLogic.verdict(ReportLogic.summarize(listOf(TestData.m(1), TestData.m(2)))))
        assertTrue(ReportLogic.verdict(ReportLogic.summarize(TestData.sample)).startsWith("Критичний"))
    }

    @Test fun `рекомендації містять попередження про аварії`() {
        val r = ReportLogic.recommendations(ReportLogic.summarize(TestData.sample))
        assertTrue(r.any { it.contains("аварійними") }); assertTrue(r.any { it.contains("охолодження") })
        assertEquals(1, ReportLogic.recommendations(ReportLogic.summarize(listOf(TestData.m(1)))).size)
    }

    @Test fun `tableRows має заголовок і обмежує кількість рядків`() {
        val rows = ReportLogic.tableRows(TestData.sample, limit = 2)
        assertEquals(3, rows.size); assertEquals(7, rows[0].size); assertEquals("Дата", rows[0][0])
        assertEquals("Норма", rows[1].last())
    }

    @Test fun `wrap переносить слова без розриву`() {
        val lines = ReportLogic.wrap("один два три чотири п'ять шість", 10)
        assertTrue(lines.all { it.length <= 10 }); assertEquals("один два три чотири п'ять шість", lines.joinToString(" "))
    }

    @Test fun `wrap довгого слова та порожнього тексту`() {
        assertEquals(listOf("абвгдеєжзиклмн"), ReportLogic.wrap("абвгдеєжзиклмн", 5)); assertTrue(ReportLogic.wrap("   ", 10).isEmpty())
    }

    @Test fun `fileName очищає недозволені символи`() =
        assertEquals("report_202503101230.pdf", ReportLogic.fileName("2025-03-10 12:30"))
}
