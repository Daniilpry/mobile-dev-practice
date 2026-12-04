package ua.kpi.substation.pw02.logic

/** Збережений запис вимірювання в доменному вигляді (без залежності від Room). */
data class MeasurementRecord(
    val id: Long,
    val station: Station,
    val reading: Reading,
    val comment: String,
    val createdAt: Long
) {
    val status: GridStatus get() = TelemetryAnalyzer.status(station, reading)
    val loadPercent: Double get() = TelemetryAnalyzer.loadPercent(station, reading)
}

/** Варіанти сортування списку. */
enum class SortOrder(val label: String) {
    NEWEST("Нові"), OLDEST("Старі"), TEMP_DESC("T ↓"), VOLTAGE_DESC("U ↓")
}

/** Параметри фільтрації/сортування: підстанція (null = усі), порядок, лише «не норма». */
data class RecordQuery(
    val stationId: String? = null,
    val sort: SortOrder = SortOrder.NEWEST,
    val onlyProblems: Boolean = false
)

/** Підсумкова статистика по списку записів. */
data class RecordSummary(val count: Int, val avgTemperature: Double, val maxTemperature: Double, val maxCurrent: Double)

/** Чисті функції фільтрації, сортування та агрегації (ПЗ 8, просунутий рівень). */
object RecordQueryEngine {
    fun apply(records: List<MeasurementRecord>, q: RecordQuery): List<MeasurementRecord> {
        val filtered = records
            .filter { q.stationId == null || it.station.id == q.stationId }
            .filter { !q.onlyProblems || it.status != GridStatus.NORMAL }
        return when (q.sort) {
            SortOrder.NEWEST -> filtered.sortedByDescending { it.createdAt }
            SortOrder.OLDEST -> filtered.sortedBy { it.createdAt }
            SortOrder.TEMP_DESC -> filtered.sortedByDescending { it.reading.temperatureC }
            SortOrder.VOLTAGE_DESC -> filtered.sortedByDescending { it.reading.voltageKv }
        }
    }

    fun summarize(records: List<MeasurementRecord>): RecordSummary =
        if (records.isEmpty()) RecordSummary(0, 0.0, 0.0, 0.0)
        else RecordSummary(
            records.size,
            records.map { it.reading.temperatureC }.average(),
            records.maxOf { it.reading.temperatureC },
            records.maxOf { it.reading.currentA }
        )
}

/** Демонстраційні вимірювання (кнопка «Додати тестові дані»): різні підстанції та стани, у тому числі аварійні. */
object DemoData {
    fun generate(now: Long): List<MeasurementDraftWithTime> {
        val n = Stations.byId("north"); val e = Stations.byId("east"); val c = Stations.byId("center")
        fun d(s: Station, u: Double, i: Double, t: Double, comment: String, minutesAgo: Int) =
            MeasurementDraftWithTime(MeasurementDraft(s, Reading(u, i, t), comment), now - minutesAgo * 60_000L)
        return listOf(
            d(n, 110.4, 118.0, 58.2, "Плановий обхід", 120),
            d(n, 109.1, 122.5, 66.0, "", 90),
            d(n, 101.0, 140.0, 83.5, "Просадка напруги", 60),
            d(e, 35.2, 140.0, 61.4, "Ранковий максимум", 45),
            d(e, 34.8, 190.0, 97.3, "Перегрів, виклик бригади", 30),
            d(c, 331.5, 360.0, 72.1, "", 20),
            d(c, 329.0, 470.0, 88.0, "Високе навантаження", 10)
        )
    }
}

/** Чернетка з відомим часом створення. */
data class MeasurementDraftWithTime(val draft: MeasurementDraft, val createdAt: Long)
