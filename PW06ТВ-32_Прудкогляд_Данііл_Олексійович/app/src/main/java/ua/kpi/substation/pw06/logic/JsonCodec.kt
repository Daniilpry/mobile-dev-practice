package ua.kpi.substation.pw06.logic

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.time.LocalDateTime

/**
 * Кодек JSON на основі org.json (входить до Android SDK). Структура документа:
 * { "format": "substation-measurements", "version": 1, "count": N, "measurements": [ {...}, ... ] }
 * Вкладена структура (на відміну від плоского CSV) містить метадані файлу.
 */
object JsonCodec {
    const val FORMAT = "substation-measurements"

    fun encode(items: List<Measurement>): String {
        val arr = JSONArray()
        for (m in items) {
            arr.put(JSONObject().apply {
                put("id", m.id); put("time", m.time.toString())
                put("station", m.station); put("voltageClass", m.voltageClass)
                put("voltageKv", m.voltageKv); put("currentA", m.currentA)
                put("tempC", m.tempC); put("loadMw", m.loadMw)
                put("status", m.status.name)   // довідкове поле для людини, при читанні ігнорується
            })
        }
        return JSONObject().apply {
            put("format", FORMAT); put("version", 1); put("count", items.size); put("measurements", arr)
        }.toString(2)
    }

    /** Розбирає JSON; синтаксична помилка або чужий формат повертаються як опис помилки, а не виняток. */
    fun decode(text: String): ParseResult {
        val root = try { JSONObject(text) } catch (e: JSONException) {
            return ParseResult(emptyList(), listOf("некоректний JSON: ${e.message?.take(80)}"))
        }
        if (root.optString("format") != FORMAT) return ParseResult(emptyList(), listOf("невідомий формат файлу"))
        val arr = root.optJSONArray("measurements") ?: return ParseResult(emptyList(), listOf("відсутній масив measurements"))
        val items = ArrayList<Measurement>()
        val errors = ArrayList<String>()
        for (i in 0 until arr.length()) {
            try {
                val o = arr.getJSONObject(i)
                items.add(Measurement(
                    id = o.getLong("id"), time = LocalDateTime.parse(o.getString("time")),
                    station = o.getString("station").also { require(it.isNotBlank()) { "порожня назва" } },
                    voltageClass = o.getInt("voltageClass"), voltageKv = o.getDouble("voltageKv"),
                    currentA = o.getDouble("currentA"), tempC = o.getDouble("tempC"), loadMw = o.getDouble("loadMw"),
                ).also { Validation.check(it) })
            } catch (e: Exception) {
                errors.add("елемент ${i + 1}: ${e.message?.take(80)}")
            }
        }
        return ParseResult(items, errors)
    }
}
