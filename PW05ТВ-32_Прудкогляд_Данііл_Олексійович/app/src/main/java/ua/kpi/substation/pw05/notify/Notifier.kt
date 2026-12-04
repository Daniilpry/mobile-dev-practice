package ua.kpi.substation.pw05.notify

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import ua.kpi.substation.pw05.MainActivity
import ua.kpi.substation.pw05.R
import ua.kpi.substation.pw05.logic.Level

/** Побудова та показ локальних сповіщень (ПЗ 18): канали, дозвіл, інтерактивні дії. */
object Notifier {
    const val CH_ALARM = "pw05_alarm"
    const val CH_WARN = "pw05_warning"
    const val CH_INFO = "pw05_info"

    const val ACTION_ACK = "ua.kpi.substation.pw05.ACK"
    const val ACTION_SNOOZE = "ua.kpi.substation.pw05.SNOOZE"
    const val ACTION_SNOOZE_END = "ua.kpi.substation.pw05.SNOOZE_END"
    const val ACTION_REMINDER = "ua.kpi.substation.pw05.REMINDER"
    const val EXTRA_ID = "alert_id"
    const val EXTRA_TEXT = "text"
    const val EXTRA_TAB = "tab"

    /**
     * Три канали з різним пріоритетом (з API 26 пріоритет і звук задаються каналом):
     * аварії — IMPORTANCE_HIGH (з вібрацією, спливаюче), попередження — DEFAULT, інформація — LOW (без звуку).
     */
    fun ensureChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_ALARM, "Аварії підстанції", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Критичні перевищення порогів (температура, навантаження, напруга)"
            enableVibration(true)
        })
        nm.createNotificationChannel(NotificationChannel(CH_WARN, "Попередження", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Наближення показників до аварійних значень"
        })
        nm.createNotificationChannel(NotificationChannel(CH_INFO, "Інформація та нагадування", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Нагадування, відновлення норми, службові повідомлення"
        })
    }

    /** Чи можна показувати сповіщення: runtime-дозвіл POST_NOTIFICATIONS (API 33+) і ввімкнені сповіщення. */
    fun canPost(ctx: Context): Boolean {
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return granted && NotificationManagerCompat.from(ctx).areNotificationsEnabled()
    }

    private fun broadcast(ctx: Context, action: String, id: Int, n: Int): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, id * 10 + n,
            Intent(ctx, NotificationActionReceiver::class.java).setAction(action).putExtra(EXTRA_ID, id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    /** Відкриває застосунок на вкладці «ПЗ 18» (кнопка «Деталі» та тап по сповіщенню). */
    private fun openApp(ctx: Context, id: Int): PendingIntent =
        PendingIntent.getActivity(
            ctx, id * 10 + 9,
            Intent(ctx, MainActivity::class.java).putExtra(EXTRA_TAB, 1).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    /** Показує (або оновлює, бо id стабільний) сповіщення про подію; без дозволу нічого не робить. */
    @SuppressLint("MissingPermission")
    fun post(ctx: Context, item: AlertItem) {
        ensureChannels(ctx)
        if (!canPost(ctx)) return
        val (channel, priority) = when (item.level) {
            Level.ALARM -> CH_ALARM to NotificationCompat.PRIORITY_HIGH
            Level.WARNING -> CH_WARN to NotificationCompat.PRIORITY_DEFAULT
            Level.NORMAL -> CH_INFO to NotificationCompat.PRIORITY_LOW
        }
        val b = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_substation)
            .setContentTitle(item.title)
            .setContentText(item.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(item.text))
            .setPriority(priority)
            .setCategory(if (item.level == Level.ALARM) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_STATUS)
            .setWhen(item.timeMs)
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx, item.id))
        if (item.level != Level.NORMAL) {
            // Дії без відкриття застосунку: підтвердити / відкласти / переглянути деталі
            b.addAction(0, "Підтвердити", broadcast(ctx, Notifier.ACTION_ACK, item.id, 1))
            b.addAction(0, "Відкласти 1 хв", broadcast(ctx, Notifier.ACTION_SNOOZE, item.id, 2))
            b.addAction(0, "Деталі", openApp(ctx, item.id))
        }
        NotificationManagerCompat.from(ctx).notify(item.id, b.build())
    }

    fun cancel(ctx: Context, id: Int) = NotificationManagerCompat.from(ctx).cancel(id)
}
