package ua.kpi.substation.pw06.logic

import java.time.LocalDateTime
import java.time.format.DateTimeParseException
import java.util.Locale

/** Результат розбору файлу: коректні записи й опис помилкових рядків (ім'я рядка → причина). */
data class ParseResult(val items: List<Measurement>, val errors: List<String>) {
    val ok: Boolean get() = errors.isEmpty()
}

/**
 * Власний (без бібліотек) кодек CSV для вимірювань.
 * Формат: роздільник «,», десяткова крапка, поля з комами/лапками беруться в лапки, лапка екранується подвоєнням.
 */
object CsvCodec {
    val HEADER = listOf("id", "time", "station", "voltageClass", "voltageKv", "currentA", "tempC", "loadMw")

    /** Екранує одне поле: якщо є кома, лапка чи перенос рядка — обгортає в лапки. */
    fun escape(field: String): String =
        if (field.any { it == ',' || it == '"' || it == '\n' || it == '\r' })
            "\"" + field.replace("\"", "\"\"") + "\"" else field

    /** Розбиває один рядок CSV на поля з урахуванням лапок (скінченний автомат із двох станів). */
    fun parseLine(line: String): List<String> {
        val fields = ArrayList<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < line.length && line[i + 1] == '"') { cur.append('"'); i++ }  // «""» → «"»
                    else inQuotes = false
                } else cur.append(c)
            } else when (c) {
                '"' -> inQuotes = true
                ',' -> { fields.add(cur.toString()); cur.setLength(0) }
                else -> cur.append(c)
            }
            i++
        }
        require(!inQuotes) { "не закрито лапки" }
        fields.add(cur.toString())
        return fields
    }

    private fun num(v: Double) = String.format(Locale.ROOT, "%.2f", v)

    /** Серіалізує список у текст CSV із заголовком. */
    fun encode(items: List<Measurement>): String {
        val sb = StringBuilder(HEADER.joinToString(",")).append('\n')
        for (m in items) {
            sb.append(listOf(
                m.id.toString(), m.time.toString(), escape(m.station), m.voltageClass.toString(),
                num(m.voltageKv), num(m.currentA), num(m.tempC), num(m.loadMw),
            ).joinToString(",")).append('\n')
        }
        return sb.toString()
    }

    /** Розбирає текст CSV. Некоректні рядки не валять розбір — потрапляють у [ParseResult.errors]. */
    fun decode(text: String): ParseResult {
        val lines = text.lines().filter { it.isNotBlank() }
        if (lines.isEmpty()) return ParseResult(emptyList(), listOf("файл порожній"))
        val items = ArrayList<Measurement>()
        val errors = ArrayList<String>()
        val header = try { parseLine(lines[0]) } catch (e: IllegalArgumentException) { emptyList() }
        if (header != HEADER) return ParseResult(emptyList(), listOf("рядок 1: невірний заголовок (очікується ${HEADER.joinToString(",")})"))
        for ((idx, line) in lines.withIndex().drop(1)) {
            try {
                items.add(parseRow(parseLine(line)))
            } catch (e: Exception) {
                errors.add("рядок ${idx + 1}: ${e.message}")
            }
        }
        return ParseResult(items, errors)
    }

    private fun parseRow(f: List<String>): Measurement {
        require(f.size == HEADER.size) { "очікувалось ${HEADER.size} полів, знайдено ${f.size}" }
        val time = try { LocalDateTime.parse(f[1]) } catch (e: DateTimeParseException) { throw IllegalArgumentException("некоректна дата «${f[1]}»") }
        fun d(i: Int) = f[i].trim().toDoubleOrNull() ?: throw IllegalArgumentException("«${f[i]}» не є числом (поле ${HEADER[i]})")
        return Measurement(
            id = f[0].trim().toLongOrNull() ?: throw IllegalArgumentException("некоректний id «${f[0]}»"),
            time = time, station = f[2].also { require(it.isNotBlank()) { "порожня назва підстанції" } },
            voltageClass = f[3].trim().toIntOrNull() ?: throw IllegalArgumentException("некоректний клас напруги «${f[3]}»"),
            voltageKv = d(4), currentA = d(5), tempC = d(6), loadMw = d(7),
        ).also { Validation.check(it) }
    }
}

/** Перевірка фізичної правдоподібності вимірювання (спільна для форми, CSV та JSON). */
object Validation {
    fun check(m: Measurement) {
        require(m.voltageKv > 0 && m.voltageKv < 800) { "напруга поза діапазоном 0–800 кВ" }
        require(m.currentA >= 0 && m.currentA < 5000) { "струм поза діапазоном 0–5000 А" }
        require(m.tempC > -60 && m.tempC < 200) { "температура поза діапазоном -60…200 °C" }
        require(m.loadMw >= 0 && m.loadMw < 2000) { "навантаження поза діапазоном 0–2000 МВт" }
    }
}
