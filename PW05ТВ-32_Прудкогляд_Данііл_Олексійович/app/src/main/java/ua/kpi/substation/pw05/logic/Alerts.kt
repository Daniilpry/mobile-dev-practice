package ua.kpi.substation.pw05.logic

/**
 * Рішення «чи сповіщати» для показників (ПЗ 18). Щоб не засипати користувача, сповіщення
 * надсилається, лише якщо: рівень ЗРІС порівняно з останнім сповіщеним; або рівень той самий,
 * але минув cooldown; і не діє «відкладення» (snooze). Повернення в норму скидає стан.
 */
class AlertDecider(private val cooldownMs: Long = 60_000L) {
    private class St(var level: Level = Level.NORMAL, var at: Long = 0L, var snoozeUntil: Long = 0L)

    private val map = mutableMapOf<SensorKind, St>()

    fun shouldNotify(kind: SensorKind, level: Level, now: Long): Boolean {
        val st = map.getOrPut(kind) { St() }
        if (level == Level.NORMAL) { st.level = Level.NORMAL; st.at = 0L; return false }
        if (now < st.snoozeUntil) return false
        val worse = level.ordinal > st.level.ordinal
        val expired = now - st.at >= cooldownMs
        if (worse || (level == st.level && expired)) {
            st.level = level; st.at = now
            return true
        }
        if (level.ordinal < st.level.ordinal) st.level = level // рівень знизився — запам'ятовуємо без сповіщення
        return false
    }

    /** Відкласти сповіщення для показника до моменту until (мс). */
    fun snooze(kind: SensorKind, until: Long) { map.getOrPut(kind) { St() }.snoozeUntil = until }
}

/** Категорія сповіщення → чи вимкнена користувачем. */
fun isCategoryEnabled(kind: SensorKind, enabled: Set<AlertCategory>): Boolean =
    kind.category?.let { it in enabled } ?: false

/**
 * Вміст «push-повідомлення» (імітація корисного навантаження FCM data-message).
 * Реальний FCM потребує google-services.json і серверу, тому JSON формується й розбирається локально.
 */
data class PushPayload(val type: String, val title: String, val body: String, val severity: String) {
    /** Серйозність → рівень небезпеки. */
    fun level(): Level = when (severity.lowercase()) {
        "high" -> Level.ALARM
        "medium" -> Level.WARNING
        else -> Level.NORMAL
    }

    fun toJson(): String =
        """{"type":"$type","title":"$title","body":"$body","severity":"$severity"}"""

    companion object {
        private fun field(json: String, name: String): String? =
            Regex("\"$name\"\\s*:\\s*\"([^\"]*)\"").find(json)?.groupValues?.get(1)

        /** Розбір JSON; null, якщо немає обов'язкових полів title/body. */
        fun parse(json: String): PushPayload? {
            val title = field(json, "title") ?: return null
            val body = field(json, "body") ?: return null
            return PushPayload(field(json, "type") ?: "generic", title, body, field(json, "severity") ?: "low")
        }
    }
}
