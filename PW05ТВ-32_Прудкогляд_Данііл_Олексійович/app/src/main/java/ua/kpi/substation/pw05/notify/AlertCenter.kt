package ua.kpi.substation.pw05.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import ua.kpi.substation.pw05.logic.*

/** Стан події у списку застосунку (синхронізується зі станом сповіщення). */
enum class AlertStatus(val label: String) {
    ACTIVE("Активне"), ACKNOWLEDGED("Підтверджено"), SNOOZED("Відкладено"), RESOLVED("Усунено")
}

/** Подія, що породила сповіщення (з датчика, «push» або нагадування). */
data class AlertItem(
    val id: Int, val origin: String, val kind: SensorKind?, val level: Level,
    val title: String, val text: String, val timeMs: Long,
    val status: AlertStatus = AlertStatus.ACTIVE, val snoozedUntil: Long = 0L
)

/**
 * Єдиний центр подій: StateFlow зі списком (його показує UI) + показ/скасування системних сповіщень.
 * І ViewModel, і BroadcastReceiver (кнопки сповіщення) змінюють той самий стан — завдяки цьому
 * інтерфейс і сповіщення завжди синхронні (вимога просунутого рівня ПЗ 18).
 */
object AlertCenter {
    private const val SENSOR_ID_BASE = 1000
    private val nextId = AtomicInteger(2000)
    private val decider = AlertDecider(cooldownMs = 60_000L)

    private val _alerts = MutableStateFlow<List<AlertItem>>(emptyList())
    val alerts: StateFlow<List<AlertItem>> = _alerts.asStateFlow()

    private val _enabled = MutableStateFlow(AlertCategory.values().toSet())
    val enabled: StateFlow<Set<AlertCategory>> = _enabled.asStateFlow()

    private val _pendingReminders = MutableStateFlow(0)
    val pendingReminders: StateFlow<Int> = _pendingReminders.asStateFlow()

    fun setEnabled(cat: AlertCategory, on: Boolean) = _enabled.update { if (on) it + cat else it - cat }

    private fun upsert(item: AlertItem) =
        _alerts.update { list -> (listOf(item) + list.filter { it.id != item.id }).take(30) }

    private fun find(id: Int) = _alerts.value.firstOrNull { it.id == id }

    private fun fmt(v: Float) = if (v >= 100f) "%.0f".format(v) else "%.1f".format(v)

    /** Викликається щосекунди для кожного показника: вирішує, чи треба нове сповіщення. */
    fun onSensorLevel(ctx: Context, kind: SensorKind, level: Level, value: Float, th: Thresholds, now: Long = System.currentTimeMillis()) {
        val id = SENSOR_ID_BASE + kind.ordinal
        if (level == Level.NORMAL) {
            val cur = find(id)
            if (cur != null && cur.status != AlertStatus.RESOLVED) {
                upsert(cur.copy(level = Level.NORMAL, status = AlertStatus.RESOLVED, timeMs = now,
                    title = "Усунено: ${kind.label}",
                    text = "${kind.label}: показник повернувся в норму (${fmt(value)} ${kind.unit})"))
                Notifier.cancel(ctx, id)
            }
            decider.shouldNotify(kind, level, now) // скидання внутрішнього стану
            return
        }
        if (!isCategoryEnabled(kind, _enabled.value)) return
        if (!decider.shouldNotify(kind, level, now)) return
        val limit = when (kind) {
            SensorKind.OIL_TEMP -> "поріг ${if (level == Level.ALARM) th.tempAlarm else th.tempWarn} °C"
            SensorKind.CURRENT -> "навантаження ${fmt(loadPercent(value))} %, поріг ${if (level == Level.ALARM) th.loadAlarm else th.loadWarn} %"
            SensorKind.VOLTAGE -> "номінал ${NOMINAL_KV.toInt()} кВ"
            else -> ""
        }
        val item = AlertItem(
            id, "sensor", kind, level, "${level.label}: ${kind.label}",
            "${kind.label} = ${fmt(value)} ${kind.unit}" + if (limit.isNotEmpty()) " ($limit)" else "", now
        )
        upsert(item)
        Notifier.post(ctx, item)
    }

    /** Ручне (тестове) сповіщення — обходить антидублювання, щоб його можна було викликати кнопкою. */
    fun postManual(ctx: Context, kind: SensorKind, level: Level, value: Float) {
        val id = SENSOR_ID_BASE + kind.ordinal
        val item = AlertItem(id, "sensor", kind, level, "${level.label}: ${kind.label}",
            "${kind.label} = ${fmt(value)} ${kind.unit} (тестова подія)", System.currentTimeMillis())
        upsert(item); Notifier.post(ctx, item)
    }

    /** Обробка «push»: приймає JSON як FirebaseMessagingService.onMessageReceived і показує сповіщення. */
    fun handlePush(ctx: Context, json: String): Boolean {
        if (AlertCategory.PUSH !in _enabled.value) return false
        val p = PushPayload.parse(json) ?: return false
        val item = AlertItem(nextId.getAndIncrement(), "push", null, p.level(), p.title, p.body, System.currentTimeMillis())
        upsert(item); Notifier.post(ctx, item)
        return true
    }

    /** Нагадування «на певний час»: AlarmManager (неточний будильник, дозволу не потребує). */
    fun scheduleReminder(ctx: Context, seconds: Int, text: String) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(
            ctx, nextId.getAndIncrement(),
            Intent(ctx, NotificationActionReceiver::class.java).setAction(Notifier.ACTION_REMINDER).putExtra(Notifier.EXTRA_TEXT, text),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + seconds * 1000L, pi)
        _pendingReminders.update { it + 1 }
    }

    /** Спрацювало нагадування (викликає приймач). */
    fun postReminder(ctx: Context, text: String) {
        _pendingReminders.update { (it - 1).coerceAtLeast(0) }
        if (AlertCategory.REMINDER !in _enabled.value) return
        val item = AlertItem(nextId.getAndIncrement(), "reminder", null, Level.NORMAL, "Нагадування", text, System.currentTimeMillis())
        upsert(item); Notifier.post(ctx, item)
    }

    /** Підтвердити подію: статус у списку + прибрати сповіщення. */
    fun acknowledge(ctx: Context, id: Int) {
        find(id)?.let { upsert(it.copy(status = AlertStatus.ACKNOWLEDGED)) }
        Notifier.cancel(ctx, id)
    }

    /** Відкласти подію на minutes хвилин; по завершенні приймач повторно покаже сповіщення. */
    fun snooze(ctx: Context, id: Int, minutes: Int) {
        val until = System.currentTimeMillis() + minutes * 60_000L
        val item = find(id) ?: return
        item.kind?.let { decider.snooze(it, until) }
        upsert(item.copy(status = AlertStatus.SNOOZED, snoozedUntil = until))
        Notifier.cancel(ctx, id)
        val pi = PendingIntent.getBroadcast(
            ctx, id * 10 + 5,
            Intent(ctx, NotificationActionReceiver::class.java).setAction(Notifier.ACTION_SNOOZE_END).putExtra(Notifier.EXTRA_ID, id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        ctx.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, until, pi)
    }

    /** Завершення відкладення: подія знову активна, сповіщення показується ще раз. */
    fun snoozeEnded(ctx: Context, id: Int) {
        val item = find(id) ?: return
        if (item.status != AlertStatus.SNOOZED) return
        val again = item.copy(status = AlertStatus.ACTIVE, snoozedUntil = 0L, text = "Відкладене: " + item.text, timeMs = System.currentTimeMillis())
        upsert(again); Notifier.post(ctx, again)
    }

    fun clear(ctx: Context) {
        _alerts.value.forEach { Notifier.cancel(ctx, it.id) }
        _alerts.value = emptyList()
    }
}
