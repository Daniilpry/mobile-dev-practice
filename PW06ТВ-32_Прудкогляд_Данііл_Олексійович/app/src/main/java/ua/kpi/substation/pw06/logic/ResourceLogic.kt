package ua.kpi.substation.pw06.logic

import java.util.Locale

/** Рівень завантаженості ресурсу — визначає колір індикатора. */
enum class Level { OK, WARN, CRIT }

/** Знімок ресурсів пристрою в один момент часу. */
data class ResourceSnapshot(
    val batteryPercent: Int,
    val charging: Boolean,
    val batteryTempC: Double,
    val ramUsedBytes: Long,
    val ramTotalBytes: Long,
    val heapUsedBytes: Long,
    val heapMaxBytes: Long,
    val storageUsedBytes: Long,
    val storageTotalBytes: Long,
    val network: String,          // "Wi-Fi", "Мобільна", "Немає"…
    val networkValidated: Boolean,
    val cpuPercent: Int,          // частка CPU, спожита процесом застосунку
    val timeMillis: Long,
)

object ResourceLogic {
    fun percent(used: Long, total: Long): Int =
        if (total <= 0) 0 else ((used * 100.0) / total).toInt().coerceIn(0, 100)

    /** Для «заповнюваних» ресурсів (RAM, сховище, CPU): >70 % — увага, >90 % — критично. */
    fun levelUsed(pct: Int): Level = when {
        pct >= 90 -> Level.CRIT
        pct >= 70 -> Level.WARN
        else -> Level.OK
    }

    /** Для батареї навпаки: низький заряд — погано; під час зарядки завжди OK. */
    fun levelBattery(pct: Int, charging: Boolean): Level = when {
        charging -> Level.OK
        pct <= 15 -> Level.CRIT
        pct <= 30 -> Level.WARN
        else -> Level.OK
    }

    fun formatBytes(b: Long): String = when {
        b >= 1L shl 30 -> String.format(Locale.ROOT, "%.1f ГБ", b / (1024.0 * 1024 * 1024))
        b >= 1L shl 20 -> String.format(Locale.ROOT, "%.0f МБ", b / (1024.0 * 1024))
        b >= 1L shl 10 -> String.format(Locale.ROOT, "%.0f КБ", b / 1024.0)
        else -> "$b Б"
    }

    /** Частка CPU за інтервал: приріст CPU-часу процесу / приріст реального часу (обидва в мс). */
    fun cpuPercent(deltaCpuMs: Long, deltaWallMs: Long, cores: Int): Int =
        if (deltaWallMs <= 0 || cores <= 0) 0
        else ((deltaCpuMs * 100.0) / (deltaWallMs * cores)).toInt().coerceIn(0, 100)

    /** Ковзне середнє для згладжування графіка. */
    fun movingAverage(values: List<Int>, window: Int): List<Double> =
        values.indices.map { i -> values.subList(maxOf(0, i - window + 1), i + 1).average() }
}
