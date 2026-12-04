package ua.kpi.substation.pw05.logic

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

// ---------------------------------------------------------------------------------------------
// Чиста бізнес-логіка телеметрії підстанції (без Android API) — її повністю покривають unit-тести.
// Тут: типи датчиків, пороги, перевірка коректності, згладжування, симулятор струму/напруги/
// температури масла, фільтрація та сортування таблиці датчиків.
// ---------------------------------------------------------------------------------------------

/** Номінальний (паспортний) струм обмотки трансформатора, А. Навантаження % = I / I_ном. */
const val RATED_CURRENT_A = 630f

/** Номінальна напруга, кВ. */
const val NOMINAL_KV = 110f

/** Рівень небезпеки показника. Порядок (ordinal) важливий: NORMAL < WARNING < ALARM. */
enum class Level(val label: String) { NORMAL("Норма"), WARNING("Попередження"), ALARM("Аварія") }

/** Категорії сповіщень, які користувач може вмикати/вимикати окремо. */
enum class AlertCategory(val label: String) {
    TEMPERATURE("Температура"), LOAD("Навантаження"), VOLTAGE("Напруга"),
    MECHANICAL("Вібрація"), PUSH("Push (сервер)"), REMINDER("Нагадування")
}

/** Звідки взято значення: справжній апаратний датчик, чесна симуляція чи запасний варіант. */
enum class Source(val label: String) {
    HARDWARE("апаратний"),
    SIMULATED("симульовано"),
    FALLBACK("датчика немає → симуляція")
}

/**
 * Тип «датчика» підстанції. androidType != null — існує відповідний датчик телефону
 * (Sensor.TYPE_*; тут сирі числа, щоб логіка лишалась чистою Kotlin); null — апаратного аналога
 * немає (струм, напруга, температура масла) і значення завжди симульоване.
 */
enum class SensorKind(
    val label: String, val unit: String, val androidType: Int?,
    val min: Float, val max: Float, val category: AlertCategory?
) {
    OIL_TEMP("Температура масла трансформатора", "°C", null, -40f, 200f, AlertCategory.TEMPERATURE),
    CURRENT("Струм обмотки", "А", null, 0f, 2000f, AlertCategory.LOAD),
    VOLTAGE("Напруга шини", "кВ", null, 0f, 200f, AlertCategory.VOLTAGE),
    AMBIENT_TEMP("Температура навколишнього середовища", "°C", 13, -60f, 80f, AlertCategory.TEMPERATURE),
    LIGHT("Освітленість (приміщення ЗРУ)", "лк", 5, 0f, 100_000f, null),
    VIBRATION("Вібрація корпусу (акселерометр)", "м/с²", 1, 0f, 100f, AlertCategory.MECHANICAL)
}

/** Навантаження у відсотках від номінального струму. */
fun loadPercent(currentA: Float): Float = currentA / RATED_CURRENT_A * 100f

/** Градація: значення >= alarm — аварія, >= warn — попередження. */
fun grade(v: Float, warn: Float, alarm: Float): Level =
    if (v >= alarm) Level.ALARM else if (v >= warn) Level.WARNING else Level.NORMAL

/** Базова перевірка коректності показання: не NaN/∞ та в межах фізично можливого діапазону. */
fun isPlausible(kind: SensorKind, v: Float): Boolean =
    !v.isNaN() && !v.isInfinite() && v >= kind.min && v <= kind.max

/** Порогові значення, які користувач може змінювати на панелі (ПЗ 17). */
data class Thresholds(
    val tempWarn: Float = 75f, val tempAlarm: Float = 90f,
    val loadWarn: Float = 80f, val loadAlarm: Float = 95f,
    val ambientWarn: Float = 35f, val ambientAlarm: Float = 45f,
    val vibWarn: Float = 2f, val vibAlarm: Float = 5f
) {
    init {
        require(tempWarn < tempAlarm) { "Поріг попередження температури має бути нижчим за аварійний" }
        require(loadWarn < loadAlarm) { "Поріг попередження навантаження має бути нижчим за аварійний" }
    }

    /** Рівень небезпеки для значення датчика заданого типу. */
    fun levelOf(kind: SensorKind, value: Float): Level = when (kind) {
        SensorKind.OIL_TEMP -> grade(value, tempWarn, tempAlarm)
        SensorKind.CURRENT -> grade(loadPercent(value), loadWarn, loadAlarm)
        // Напруга: відхилення від номіналу ±5 % — попередження, ±10 % — аварія (ГОСТ-подібні межі)
        SensorKind.VOLTAGE -> grade(abs(value - NOMINAL_KV) / NOMINAL_KV * 100f, 5f, 10f)
        SensorKind.AMBIENT_TEMP -> grade(value, ambientWarn, ambientAlarm)
        SensorKind.VIBRATION -> grade(value, vibWarn, vibAlarm)
        SensorKind.LIGHT -> Level.NORMAL
    }
}

/** Експоненційне згладжування: усуває шум датчика (фільтрація, контрольне питання 10). */
class Smoother(private val alpha: Float = 0.3f) {
    private var last: Float? = null
    fun next(v: Float): Float {
        val l = last
        val r = if (l == null) v else l + alpha * (v - l)
        last = r
        return r
    }
}

/** Знімок усіх показників на момент часу. */
data class Snapshot(
    val timeMs: Long,
    val values: Map<SensorKind, Float>,
    val sources: Map<SensorKind, Source>
)

/**
 * Симулятор електричної частини: струм, напруга та температура масла (апаратних датчиків немає).
 * Температура масла — інерційна ланка першого порядку, що прагне до рівноважного значення,
 * яке залежить від навантаження і температури середовища. Режим overload піднімає навантаження
 * до ~98 % і веде температуру в зону аварії.
 */
class Simulator(seed: Long = 1L) {
    private val rnd = Random(seed)
    private var t = 0
    private var oil = 58f

    /** Один крок моделі (1 с). ambient — температура середовища для рівноважної температури. */
    fun step(overload: Boolean, ambient: Float): Map<SensorKind, Float> {
        t++
        val loadFrac = if (overload) 0.98f + noise(0.01f)
        else 0.58f + 0.12f * sin(2 * PI * t / 90.0).toFloat() + noise(0.02f)
        val current = RATED_CURRENT_A * loadFrac
        val voltage = NOMINAL_KV + 1.2f * sin(2 * PI * t / 60.0).toFloat() - (if (overload) 2.5f else 0f) + noise(0.15f)
        val amb = ambient.coerceIn(-30f, 50f)
        val target = amb + 20f + 55f * loadFrac * loadFrac
        oil += (target - oil) * 0.15f
        return mapOf(SensorKind.CURRENT to current, SensorKind.VOLTAGE to voltage, SensorKind.OIL_TEMP to oil)
    }

    private fun noise(a: Float) = (rnd.nextFloat() * 2f - 1f) * a
}

/** Параметр відбору рядків за походженням даних. */
enum class SourceFilter(val label: String) { ALL("Усі"), HARDWARE("Апаратні"), SIMULATED("Симульовані") }

/** Ключ сортування таблиці датчиків. */
enum class SortKey(val label: String) { NAME("Назва"), VALUE("Значення"), LEVEL("Рівень") }

/** Рядок таблиці датчиків. */
data class SensorRow(val kind: SensorKind, val value: Float, val level: Level, val source: Source)

/** Будує рядки таблиці зі знімка та порогів. */
fun buildRows(s: Snapshot, th: Thresholds): List<SensorRow> =
    SensorKind.values().mapNotNull { k ->
        val v = s.values[k] ?: return@mapNotNull null
        SensorRow(k, v, th.levelOf(k, v), s.sources[k] ?: Source.SIMULATED)
    }

/**
 * Відбір (обрані датчики, походження, рівні небезпеки) та сортування рядків таблиці.
 * Для рівної ознаки другий ключ — назва, щоб порядок був стабільним.
 */
fun filterSortRows(
    rows: List<SensorRow>, selected: Set<SensorKind>, sourceFilter: SourceFilter,
    levels: Set<Level>, sort: SortKey, ascending: Boolean
): List<SensorRow> {
    val filtered = rows.filter { r ->
        r.kind in selected && r.level in levels && when (sourceFilter) {
            SourceFilter.ALL -> true
            SourceFilter.HARDWARE -> r.source == Source.HARDWARE
            SourceFilter.SIMULATED -> r.source != Source.HARDWARE
        }
    }
    val cmp: Comparator<SensorRow> = when (sort) {
        SortKey.NAME -> compareBy { it.kind.label }
        SortKey.VALUE -> compareBy<SensorRow> { it.value }.thenBy { it.kind.label }
        SortKey.LEVEL -> compareBy<SensorRow> { it.level.ordinal }.thenBy { it.kind.label }
    }
    return filtered.sortedWith(if (ascending) cmp else cmp.reversed())
}

/** Активна (повна) потужність, МВт: P = √3·U·I·cosφ (cosφ = 0,95). */
fun powerMw(currentA: Float, kv: Float, cosPhi: Float = 0.95f): Float =
    1.7320508f * kv * currentA * cosPhi / 1000f
