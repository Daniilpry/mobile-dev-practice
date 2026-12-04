package ua.kpi.substation.pw06.logic

import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale
import kotlin.random.Random

/** Поле сортування таблиці вимірювань. */
enum class SortField(val title: String) { TIME("Час"), STATION("Підстанція"), LOAD("Навантаження"), TEMP("Температура") }

/** Критерії відбору: період, множина класів напруги (порожня = усі), пошук, сортування. */
data class MeasurementQuery(
    val from: LocalDate? = null,
    val to: LocalDate? = null,
    val classes: Set<Int> = emptySet(),
    val sort: SortField = SortField.TIME,
    val descending: Boolean = true,
)

/** Чиста логіка відбору, сортування та агрегації — без Android, тому легко тестується. */
object MeasurementLogic {
    fun apply(all: List<Measurement>, q: MeasurementQuery): List<Measurement> {
        val filtered = all.filter { m ->
            (q.from == null || !m.time.toLocalDate().isBefore(q.from)) &&
                (q.to == null || !m.time.toLocalDate().isAfter(q.to)) &&
                (q.classes.isEmpty() || m.voltageClass in q.classes)
        }
        val cmp: Comparator<Measurement> = when (q.sort) {
            SortField.TIME -> compareBy { it.time }
            SortField.STATION -> compareBy<Measurement> { it.station }.thenBy { it.time }
            SortField.LOAD -> compareBy<Measurement> { it.loadMw }.thenBy { it.time }
            SortField.TEMP -> compareBy<Measurement> { it.tempC }.thenBy { it.time }
        }
        return filtered.sortedWith(if (q.descending) cmp.reversed() else cmp)
    }

    /** Середнє навантаження за кожну добу (для графіка просунутого рівня), упорядковано за датою. */
    fun dailyAverageLoad(items: List<Measurement>): List<Pair<LocalDate, Double>> =
        items.groupBy { it.time.toLocalDate() }
            .map { (d, list) -> d to list.map { it.loadMw }.average() }
            .sortedBy { it.first }

    fun nextId(items: List<Measurement>): Long = (items.maxOfOrNull { it.id } ?: 0L) + 1

    /** Детерміновані демонстраційні дані: [days] діб, по кілька вимірювань на добу. */
    fun sampleData(now: LocalDateTime, days: Int = 14, seed: Int = 17): List<Measurement> {
        val rnd = Random(seed)
        val out = ArrayList<Measurement>()
        var id = 1L
        for (d in days - 1 downTo 0) {
            for (s in StationCatalog.all) {
                if (rnd.nextInt(3) != 0) continue  // не кожна підстанція щодоби
                val t = now.minusDays(d.toLong()).withHour(6 + rnd.nextInt(14)).withMinute(rnd.nextInt(60)).withSecond(0).withNano(0)
                val nominal = s.voltageClass.toDouble()
                val u = nominal * (1 + (rnd.nextDouble() - 0.5) * 0.14)
                val i = 80.0 + rnd.nextDouble() * 420
                out.add(Measurement(id++, t, s.name, s.voltageClass, round2(u), round2(i),
                    round2(55 + rnd.nextDouble() * 42), round2(2 + rnd.nextDouble() * (s.voltageClass / 3.0 + 8))))
            }
        }
        return out
    }

    private fun round2(v: Double) = String.format(Locale.ROOT, "%.2f", v).toDouble()
}

/** Файлове сховище вимірювань у каталозі [dir] (app-specific storage: filesDir). */
class MeasurementStore(private val dir: File) {
    val csvFile get() = File(dir, "measurements.csv")
    val jsonFile get() = File(dir, "measurements.json")

    fun saveCsv(items: List<Measurement>): File = csvFile.also { dir.mkdirs(); it.writeText(CsvCodec.encode(items)) }
    fun saveJson(items: List<Measurement>): File = jsonFile.also { dir.mkdirs(); it.writeText(JsonCodec.encode(items)) }

    /** Читання з обробкою відсутнього файлу та помилок введення-виведення. */
    fun loadCsv(): ParseResult = read(csvFile) { CsvCodec.decode(it) }
    fun loadJson(): ParseResult = read(jsonFile) { JsonCodec.decode(it) }

    private fun read(f: File, parse: (String) -> ParseResult): ParseResult =
        if (!f.exists()) ParseResult(emptyList(), listOf("файл ${f.name} ще не створено"))
        else try { parse(f.readText()) } catch (e: java.io.IOException) {
            ParseResult(emptyList(), listOf("помилка читання ${f.name}: ${e.message}"))
        }
}
