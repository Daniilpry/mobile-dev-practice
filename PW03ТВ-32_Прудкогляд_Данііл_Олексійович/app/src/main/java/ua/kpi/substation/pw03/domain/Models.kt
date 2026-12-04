package ua.kpi.substation.pw03.domain

/**
 * Доменні моделі застосунку. Це «чисті» Kotlin-класи без залежностей від Android, Retrofit чи Gson:
 * ViewModel та UI працюють лише з ними, а DTO (формат JSON) лишаються у шарі data.
 */

/** Звідки прийшов запис: з віддаленого API чи створений локально оператором. */
enum class Origin { REMOTE, LOCAL }

/** Підстанція з основними показниками (варіант 17). */
data class Substation(
    val id: Int,
    val name: String,
    val voltageKv: Int,          // клас напруги, кВ
    val loadMw: Double,          // поточне навантаження, МВт
    val capacityMw: Double,      // встановлена потужність, МВт
    val transformerTempC: Double, // температура трансформатора, °C
    val breakerClosed: Boolean,  // стан вимикача
    val origin: Origin
) {
    /** Завантаження у відсотках від встановленої потужності (бізнес-логіка, не UI). */
    val loadPercent: Double get() = if (capacityMw > 0) loadMw / capacityMw * 100.0 else 0.0

    /** Статус за завантаженням: < 80 % норма, 80–100 % підвищене, > 100 % перевантаження. */
    val status: LoadStatus
        get() = when {
            loadPercent > 100.0 -> LoadStatus.OVERLOAD
            loadPercent >= 80.0 -> LoadStatus.HIGH
            else -> LoadStatus.NORMAL
        }

    /** Перегрів трансформатора (поріг 85 °C). */
    val overheated: Boolean get() = transformerTempC > 85.0
}

enum class LoadStatus(val title: String) {
    NORMAL("Норма"), HIGH("Підвищене"), OVERLOAD("Перевантаження")
}

/** Агрегована статистика по списку підстанцій. */
data class SubstationStats(val count: Int, val totalLoadMw: Double, val avgLoadPercent: Double, val overloaded: Int)

/** Результат одного вимірювання телеметрії (захищений ресурс, потрібен токен). */
data class Telemetry(
    val substationId: Int,
    val voltageKv: Double,
    val currentA: Double,
    val transformerTempC: Double,
    val frequencyHz: Double,
    val timestamp: String
) {
    /** Повна потужність S = √3·U·I, МВ·А (U у кВ, I в А → результат у МВ·А після ділення на 1000). */
    val apparentMva: Double get() = Math.sqrt(3.0) * voltageKv * currentA / 1000.0
}

/** Роль користувача, закодована в JWT (claim "role"). */
enum class Role(val title: String) {
    OPERATOR("Оператор"), VIEWER("Спостерігач");

    /** Лише оператор має право керувати вимикачем. */
    val canControl: Boolean get() = this == OPERATOR

    companion object { fun from(s: String?): Role? = entries.firstOrNull { it.name.equals(s, ignoreCase = true) } }
}

/** Сесія користувача, розібрана з токена. */
data class Session(val username: String, val role: Role, val expiresAtMs: Long, val token: String) {
    fun isExpired(nowMs: Long) = nowMs >= expiresAtMs
}
