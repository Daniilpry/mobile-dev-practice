package ua.kpi.substation.pw05.logic

import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Статистика ряду для підписів «середнє / пік / мінімум» (ПЗ 19). */
data class Stats(val avg: Float, val peak: Float, val peakIndex: Int, val min: Float, val sum: Float)

/** Дані енергоспоживання (ПЗ 19): синтетична добова крива та розподіл по фідерах. */
object EnergyData {
    /** Назви фідерів (зон споживання). */
    val feeders = listOf("Промзона", "Житловий", "Транспорт", "Сільський", "Власні потреби")
    private val feederShare = listOf(0.34f, 0.27f, 0.17f, 0.15f, 0.07f)

    /** Добова крива навантаження, МВт: два піки (ранок і вечір) + детермінований «шум». */
    fun hourly(): List<Float> = List(24) { h ->
        val morning = 22f * gauss(h, 8.5f, 2.2f)
        val evening = 30f * gauss(h, 19f, 2.6f)
        val noise = ((h * 37) % 11 - 5) * 0.6f
        45f + morning + evening + noise
    }

    private fun gauss(x: Int, mu: Float, s: Float): Float =
        kotlin.math.exp(-((x - mu) * (x - mu)) / (2 * s * s))

    /** Підставляє живе значення потужності в останню годину (реактивність графіка). */
    fun withLive(base: List<Float>, liveMw: Float?): List<Float> =
        if (liveMw == null || base.isEmpty()) base else base.dropLast(1) + liveMw

    /** Розподіл повної потужності по фідерах (МВт); невеликі коливання з часом t. */
    fun feeders(totalMw: Float, t: Int): List<Float> {
        val raw = feederShare.mapIndexed { i, s -> s * (1f + 0.04f * kotlin.math.sin((t + i * 7) / 5f)) }
        val sum = raw.sum()
        return raw.map { totalMw * it / sum }
    }
}

/** Математика графіків: нормалізація, «гарні» осі, статистика, масштабування, влучання курсору. */
object ChartMath {
    /** Нормалізація до 0..1; плоский ряд → 0,5; lo/hi задають межі явно. */
    fun normalize(values: List<Float>, lo: Float? = null, hi: Float? = null): List<Float> {
        if (values.isEmpty()) return emptyList()
        val mn = lo ?: values.min()
        val mx = hi ?: values.max()
        if (mx - mn < 1e-6f) return values.map { 0.5f }
        return values.map { ((it - mn) / (mx - mn)).coerceIn(0f, 1f) }
    }

    /**
     * Округлення вгору до «гарного» числа з ряду 1; 1,2; 1,5; 2; 2,5; 3; 4; 5; 6; 8; 10 (×10^k)
     * для верхньої межі осі Y — тісніше за ряд 1/2/5, тому графік не «тоне» у порожньому полі.
     */
    fun niceCeil(max: Float): Float {
        if (max <= 0f) return 1f
        val base = 10.0.pow(floor(log10(max.toDouble())))
        val f = max / base
        val nice = listOf(1.0, 1.2, 1.5, 2.0, 2.5, 3.0, 4.0, 5.0, 6.0, 8.0, 10.0).first { f <= it + 1e-9 }
        return (nice * base).toFloat()
    }

    /** Ковзне середнє з вікном window (на початку вікно коротше). */
    fun movingAverage(values: List<Float>, window: Int): List<Float> =
        values.indices.map { i ->
            val from = maxOf(0, i - window + 1)
            values.subList(from, i + 1).average().toFloat()
        }

    /** Середнє, пік (з індексом), мінімум та сума; null для порожнього ряду. */
    fun stats(values: List<Float>): Stats? {
        if (values.isEmpty()) return null
        val peak = values.max()
        return Stats(values.average().toFloat(), peak, values.indexOf(peak), values.min(), values.sum())
    }

    /** Частки (сума = 1) для кругової діаграми; нульова сума → нулі. */
    fun shares(values: List<Float>): List<Float> {
        val total = values.sum()
        return if (total <= 0f) values.map { 0f } else values.map { it / total }
    }

    /** Агрегація: середнє по блоках по bucket елементів (зменшення кількості точок). */
    fun aggregate(values: List<Float>, bucket: Int): List<Float> =
        if (bucket <= 1) values else values.chunked(bucket).map { it.average().toFloat() }

    /**
     * Видимий діапазон індексів при масштабуванні: zoom >= 1 (у скільки разів ближче),
     * pan 0..1 — положення вікна в доступному проміжку.
     */
    fun visibleRange(n: Int, zoom: Float, pan: Float): IntRange {
        if (n <= 2) return 0 until n
        val size = ceil(n / zoom.coerceAtLeast(1f)).toInt().coerceIn(2, n)
        val start = ((n - size) * pan.coerceIn(0f, 1f)).roundToInt()
        return start until (start + size)
    }

    /** Індекс стовпчика/точки за координатою x (слоти однакової ширини) — для підказок. */
    fun nearestIndex(x: Float, width: Float, count: Int): Int {
        if (count <= 0 || width <= 0f) return -1
        return floor(x / (width / count)).toInt().coerceIn(0, count - 1)
    }

    /**
     * Індекс сектора кругової діаграми, в який влучив дотик (або -1, якщо поза кільцем/колом).
     * Сектори йдуть за годинниковою стрілкою від 12:00 (-90°).
     */
    fun pieIndexAt(dx: Float, dy: Float, radius: Float, shares: List<Float>): Int {
        if (sqrt(dx * dx + dy * dy) > radius) return -1
        var ang = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())) + 90.0 // 0° = 12:00
        if (ang < 0) ang += 360.0
        var acc = 0.0
        shares.forEachIndexed { i, s ->
            acc += s * 360.0
            if (ang < acc) return i
        }
        return if (shares.isEmpty()) -1 else shares.lastIndex
    }

}
