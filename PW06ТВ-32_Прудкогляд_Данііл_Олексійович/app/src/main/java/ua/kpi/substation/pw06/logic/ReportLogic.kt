package ua.kpi.substation.pw06.logic

import java.util.Locale

/** Підсумки для PDF-звіту про стан мережі. */
data class ReportSummary(
    val count: Int,
    val stations: Int,
    val avgLoadMw: Double,
    val maxTempC: Double,
    val maxTempStation: String,
    val alarms: Int,
    val warnings: Int,
    val avgApparentMva: Double,
)

/** Чиста логіка формування змісту звіту (форматування чисел, таблиця, рекомендації, перенесення рядків). */
object ReportLogic {
    fun fmt(v: Double, digits: Int = 1): String = String.format(Locale.ROOT, "%.${digits}f", v)

    fun summarize(items: List<Measurement>): ReportSummary {
        if (items.isEmpty()) return ReportSummary(0, 0, 0.0, 0.0, "—", 0, 0, 0.0)
        val hottest = items.maxBy { it.tempC }
        return ReportSummary(
            count = items.size,
            stations = items.map { it.station }.distinct().size,
            avgLoadMw = items.map { it.loadMw }.average(),
            maxTempC = hottest.tempC,
            maxTempStation = hottest.station,
            alarms = items.count { it.status == Status.ALARM },
            warnings = items.count { it.status == Status.WARNING },
            avgApparentMva = items.map { it.apparentMva }.average(),
        )
    }

    /** Загальна оцінка стану мережі за часткою аварійних/попереджувальних вимірювань. */
    fun verdict(s: ReportSummary): String = when {
        s.count == 0 -> "Даних для аналізу немає"
        s.alarms * 10 >= s.count -> "Критичний стан: понад 10 % аварійних вимірювань"
        s.alarms > 0 || s.warnings * 4 >= s.count -> "Підвищена увага: наявні аварійні або численні попередження"
        else -> "Мережа працює в нормі"
    }

    fun recommendations(s: ReportSummary): List<String> = buildList {
        if (s.alarms > 0) add("Негайно перевірити обладнання з аварійними показниками (випадків: ${s.alarms}).")
        if (s.maxTempC >= Status.TEMP_WARNING) add("Перевірити охолодження трансформатора на ${s.maxTempStation} (макс. ${fmt(s.maxTempC)} °C).")
        if (s.warnings > 0) add("Скоригувати РПН/компенсацію для вимірювань із відхиленням напруги (попереджень: ${s.warnings}).")
        if (isEmpty()) add("Планові огляди проводити за графіком; відхилень не виявлено.")
    }

    /** Рядки таблиці звіту (заголовок + максимум [limit] записів). */
    fun tableRows(items: List<Measurement>, limit: Int = 40): List<List<String>> {
        val header = listOf("Дата", "Підстанція", "U, кВ", "I, А", "T, °C", "P, МВт", "Стан")
        val body = items.take(limit).map {
            listOf(it.time.toLocalDate().toString(), it.station, fmt(it.voltageKv), fmt(it.currentA, 0),
                fmt(it.tempC), fmt(it.loadMw), it.status.title)
        }
        return listOf(header) + body
    }

    /** Простий перенос слів: кожен рядок не довший за [maxChars] символів. */
    fun wrap(text: String, maxChars: Int): List<String> {
        val lines = ArrayList<String>()
        var cur = StringBuilder()
        for (w in text.split(Regex("\\s+")).filter { it.isNotEmpty() }) {
            if (cur.isNotEmpty() && cur.length + 1 + w.length > maxChars) { lines.add(cur.toString()); cur = StringBuilder() }
            if (cur.isNotEmpty()) cur.append(' ')
            cur.append(w)
        }
        if (cur.isNotEmpty()) lines.add(cur.toString())
        return lines
    }

    /** Ім'я файлу звіту за міткою часу (без недозволених символів). */
    fun fileName(stamp: String) = "report_${stamp.replace(Regex("[^0-9A-Za-z]"), "")}.pdf"
}
