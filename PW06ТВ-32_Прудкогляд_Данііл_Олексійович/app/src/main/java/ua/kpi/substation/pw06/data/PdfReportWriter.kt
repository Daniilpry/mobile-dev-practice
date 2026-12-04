package ua.kpi.substation.pw06.data

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import ua.kpi.substation.pw06.logic.Measurement
import ua.kpi.substation.pw06.logic.MeasurementLogic
import ua.kpi.substation.pw06.logic.ReportLogic
import ua.kpi.substation.pw06.logic.Status
import java.io.File

/** Вхідні дані звіту: введені користувачем поля та відібрані вимірювання. */
data class ReportInput(
    val title: String,
    val author: String,
    val comment: String,
    val generated: String,
    val items: List<Measurement>,
    val includeChart: Boolean = true,
    val includeTable: Boolean = true,
)

/**
 * Генерація багатосторінкового PDF-звіту через android.graphics.pdf.PdfDocument (ПЗ 24).
 * Формат A4 у пунктах (595×842). Кожна сторінка — Canvas; для нової сторінки викликається startPage().
 */
object PdfReportWriter {
    private const val W = 595
    private const val H = 842
    private const val M = 40f   // поле

    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 22f; typeface = Typeface.DEFAULT_BOLD; color = Color.rgb(13, 71, 161) }
    private val h2Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 14f; typeface = Typeface.DEFAULT_BOLD; color = Color.rgb(33, 33, 33) }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10.5f; color = Color.rgb(50, 50, 50) }
    private val smallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 8.5f; color = Color.GRAY }
    private val linePaint = Paint().apply { color = Color.rgb(200, 200, 200); strokeWidth = 0.6f }

    /** Допоміжний «писар»: стежить за поточною сторінкою й вертикальною позицією. */
    private class Writer(val doc: PdfDocument) {
        var pageNo = 0
        lateinit var page: PdfDocument.Page
        lateinit var canvas: Canvas
        var y = M

        fun newPage() {
            if (pageNo > 0) finish()
            pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
            canvas = page.canvas
            y = M
        }

        private fun finish() {
            canvas.drawLine(M, H - 30f, W - M, H - 30f, linePaint)
            canvas.drawText("Звіт про стан мережі · Сторінка $pageNo", M, H - 18f, smallPaint)
            doc.finishPage(page)
        }

        fun close() = finish()
        fun ensure(height: Float) { if (y + height > H - 45f) newPage() }
    }

    /** Створює PDF у [file]; повертає кількість сторінок. */
    fun write(file: File, input: ReportInput): Int {
        val doc = PdfDocument()
        val w = Writer(doc)
        w.newPage()
        try {
            drawHeader(w, input)
            drawSummary(w, input)
            if (input.includeChart) drawChart(w, input.items)
            if (input.includeTable) drawTable(w, input.items)
            drawConclusions(w, input)
            w.close()
            file.parentFile?.mkdirs()
            file.outputStream().use { doc.writeTo(it) }
            return w.pageNo
        } finally {
            doc.close()
        }
    }

    private fun drawHeader(w: Writer, input: ReportInput) {
        w.canvas.drawText(input.title, M, w.y + 22f, titlePaint); w.y += 36f
        w.canvas.drawText("Автор: ${input.author.ifBlank { "—" }}   ·   Сформовано: ${input.generated}", M, w.y, textPaint); w.y += 14f
        w.canvas.drawText("Варіант 17 · Підстанція з автоматизованим управлінням", M, w.y, textPaint); w.y += 10f
        w.canvas.drawLine(M, w.y, W - M, w.y, linePaint); w.y += 22f
    }

    private fun section(w: Writer, text: String) { w.ensure(40f); w.canvas.drawText(text, M, w.y, h2Paint); w.y += 20f }

    private fun drawSummary(w: Writer, input: ReportInput) {
        val s = ReportLogic.summarize(input.items)
        section(w, "1. Загальні показники")
        listOf(
            "Кількість вимірювань" to "${s.count} (підстанцій: ${s.stations})",
            "Середнє навантаження" to "${ReportLogic.fmt(s.avgLoadMw)} МВт",
            "Середня повна потужність" to "${ReportLogic.fmt(s.avgApparentMva)} МВ·А",
            "Максимальна температура" to "${ReportLogic.fmt(s.maxTempC)} °C (${s.maxTempStation})",
            "Аварійних / попереджень" to "${s.alarms} / ${s.warnings}",
            "Оцінка" to ReportLogic.verdict(s),
        ).forEach { (k, v) ->
            w.ensure(16f)
            w.canvas.drawText(k, M + 6, w.y, textPaint)
            w.canvas.drawText(v, M + 190, w.y, textPaint)
            w.y += 15f
        }
        w.y += 12f
    }

    /** Стовпчастий графік середнього добового навантаження (малюється безпосередньо на Canvas сторінки). */
    private fun drawChart(w: Writer, items: List<Measurement>) {
        section(w, "2. Динаміка середнього навантаження, МВт")
        val data = MeasurementLogic.dailyAverageLoad(items).takeLast(14)
        val chartH = 130f
        w.ensure(chartH + 30f)
        if (data.isEmpty()) { w.canvas.drawText("Немає даних для графіка.", M + 6, w.y, textPaint); w.y += 24f; return }
        val max = data.maxOf { it.second }.coerceAtLeast(1.0)
        val left = M + 28f
        val areaW = W - M - left
        val barW = areaW / data.size
        val base = w.y + chartH
        w.canvas.drawLine(left, base, W - M, base, linePaint)
        w.canvas.drawLine(left, w.y, left, base, linePaint)
        w.canvas.drawText(ReportLogic.fmt(max, 0), M, w.y + 8f, smallPaint)
        w.canvas.drawText("0", M + 14f, base, smallPaint)
        val bar = Paint().apply { color = Color.rgb(25, 118, 210) }
        data.forEachIndexed { i, (date, v) ->
            val h = (v / max * (chartH - 14f)).toFloat()
            val x = left + i * barW
            w.canvas.drawRect(x + 3f, base - h, x + barW - 3f, base, bar)
            w.canvas.drawText(date.dayOfMonth.toString(), x + barW / 2 - 4f, base + 11f, smallPaint)
        }
        w.y = base + 28f
    }

    private fun drawTable(w: Writer, items: List<Measurement>) {
        section(w, "3. Таблиця вимірювань")
        val rows = ReportLogic.tableRows(items, limit = 60)
        val cols = floatArrayOf(M + 4, M + 66, M + 190, M + 245, M + 295, M + 345, M + 405)
        fun drawRow(row: List<String>, header: Boolean) {
            val p = if (header) h2Paint.let { Paint(it).apply { textSize = 9.5f } } else Paint(textPaint).apply { textSize = 9f }
            if (header) w.canvas.drawRect(M, w.y - 11f, W - M, w.y + 4f, Paint().apply { color = Color.rgb(227, 236, 250) })
            else if (row.last() == Status.ALARM.title) p.color = Color.rgb(198, 40, 40)
            row.forEachIndexed { i, c -> w.canvas.drawText(c.take(if (i == 1) 24 else 12), cols[i], w.y, p) }
            w.y += 15f
        }
        w.ensure(30f); drawRow(rows[0], true)
        for (r in rows.drop(1)) {
            if (w.y + 16f > H - 45f) { w.newPage(); drawRow(rows[0], true) }   // заголовок таблиці повторюється
            drawRow(r, false)
        }
        if (items.size > 60) { w.canvas.drawText("… показано 60 з ${items.size} записів", M + 4, w.y, smallPaint); w.y += 14f }
        w.y += 14f
    }

    private fun drawConclusions(w: Writer, input: ReportInput) {
        val s = ReportLogic.summarize(input.items)
        section(w, "4. Висновки та рекомендації")
        for (rec in ReportLogic.recommendations(s)) {
            for ((i, line) in ReportLogic.wrap(rec, 92).withIndex()) {
                w.ensure(15f); w.canvas.drawText((if (i == 0) "• " else "  ") + line, M + 6, w.y, textPaint); w.y += 14f
            }
        }
        if (input.comment.isNotBlank()) {
            w.y += 8f; section(w, "Коментар оператора")
            for (line in ReportLogic.wrap(input.comment, 95)) { w.ensure(15f); w.canvas.drawText(line, M + 6, w.y, textPaint); w.y += 14f }
        }
    }
}
