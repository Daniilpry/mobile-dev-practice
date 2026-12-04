package ua.kpi.substation.pw06.logic

import java.time.LocalDateTime

/** Результат однієї перевірки. */
data class CheckResult(val name: String, val passed: Boolean, val detail: String)

/**
 * Вбудована самоперевірка (ПЗ 25): на пристрої запускає ті самі сценарії, що й unit-тести —
 * кругова перевірка CSV/JSON, граничні та некоректні дані, розрахунки. Дозволяє показати
 * результат прямо в застосунку (а також перевірити R8-збірку: логіка не зламана мінімізацією).
 */
object SelfCheck {
    private val t = LocalDateTime.of(2025, 3, 1, 12, 0)

    private fun check(name: String, block: () -> String): CheckResult =
        try { CheckResult(name, true, block()) } catch (e: Throwable) { CheckResult(name, false, e.message ?: e.javaClass.simpleName) }

    private fun ensure(cond: Boolean, msg: String) { if (!cond) throw AssertionError(msg) }

    fun run(): List<CheckResult> {
        val sample = listOf(
            Measurement(1, t, "ПС «Дарниця»", 110, 109.5, 240.0, 61.2, 11.5),
            Measurement(2, t.plusHours(1), "ПС, \"Тест\"", 35, 36.0, 120.0, 92.0, 5.0),   // кома й лапки у назві
        )
        return listOf(
            check("CSV: кругова перевірка") {
                val r = CsvCodec.decode(CsvCodec.encode(sample)); ensure(r.ok && r.items == sample, "записи не збіглись"); "2 записи, лапки й коми збережено"
            },
            check("JSON: кругова перевірка") {
                val r = JsonCodec.decode(JsonCodec.encode(sample)); ensure(r.ok && r.items == sample, "записи не збіглись"); "2 записи"
            },
            check("CSV: некоректний рядок пропускається") {
                val text = CsvCodec.encode(sample) + "3,2025-03-01T10:00,ПС,110,abc,1,1,1\n"
                val r = CsvCodec.decode(text); ensure(r.items.size == 2 && r.errors.size == 1, "очікувався 1 помилковий рядок"); r.errors.first()
            },
            check("JSON: чужий формат відхиляється") {
                val r = JsonCodec.decode("{\"a\":1}"); ensure(r.items.isEmpty() && !r.ok, "формат мав бути відхилений"); r.errors.first()
            },
            check("JSON: обірваний файл") {
                val r = JsonCodec.decode("{\"format\":"); ensure(r.items.isEmpty() && !r.ok, "помилка мала бути повернута"); "помилка повернута без винятку"
            },
            check("Стан: пороги температури") {
                ensure(Status.of(60.0, 110.0, 110) == Status.NORMAL, "норма")
                ensure(Status.of(80.0, 110.0, 110) == Status.WARNING, "попередження")
                ensure(Status.of(95.0, 110.0, 110) == Status.ALARM, "аварія"); "75 / 90 °C"
            },
            check("Розрахунок S = √3·U·I") {
                val s = sample[0].apparentMva; ensure(kotlin.math.abs(s - 45.6) < 0.1, "S=$s"); "S ≈ ${ReportLogic.fmt(s)} МВ·А"
            },
            check("Відбір за періодом") {
                val q = MeasurementQuery(from = t.toLocalDate().plusDays(1)); ensure(MeasurementLogic.apply(sample, q).isEmpty(), "очікувався порожній результат"); "порожньо за майбутній період"
            },
        )
    }
}
