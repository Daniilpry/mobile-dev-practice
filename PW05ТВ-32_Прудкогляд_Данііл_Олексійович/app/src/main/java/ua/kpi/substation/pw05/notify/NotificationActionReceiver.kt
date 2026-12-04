package ua.kpi.substation.pw05.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Приймає дії зі сповіщень і від AlarmManager, не відкриваючи застосунок:
 * «Підтвердити», «Відкласти», завершення відкладення, спрацювання нагадування.
 */
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(Notifier.EXTRA_ID, -1)
        when (intent.action) {
            Notifier.ACTION_ACK -> AlertCenter.acknowledge(context, id)
            Notifier.ACTION_SNOOZE -> AlertCenter.snooze(context, id, 1)
            Notifier.ACTION_SNOOZE_END -> AlertCenter.snoozeEnded(context, id)
            Notifier.ACTION_REMINDER -> AlertCenter.postReminder(context, intent.getStringExtra(Notifier.EXTRA_TEXT).orEmpty())
        }
    }
}
