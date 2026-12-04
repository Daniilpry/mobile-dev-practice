package ua.kpi.substation.pw05.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import ua.kpi.substation.pw05.logic.*
import ua.kpi.substation.pw05.notify.AlertCenter
import ua.kpi.substation.pw05.notify.AlertItem
import ua.kpi.substation.pw05.notify.AlertStatus
import ua.kpi.substation.pw05.notify.Notifier

/**
 * ПЗ 18 — локальні сповіщення: дозвіл POST_NOTIFICATIONS, канали з різним пріоритетом,
 * категорії (вмикання/вимикання), інтерактивні дії (підтвердити/відкласти/деталі), планування
 * нагадування (AlarmManager) та локальна імітація серверного push. Список подій синхронізований
 * зі сповіщеннями через спільний AlertCenter.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Lesson18Screen(vm: TelemetryViewModel = viewModel()) {
    val ctx = LocalContext.current
    val alerts by AlertCenter.alerts.collectAsStateWithLifecycle()
    val enabled by AlertCenter.enabled.collectAsStateWithLifecycle()
    val pending by AlertCenter.pendingReminders.collectAsStateWithLifecycle()
    val overload by vm.overload.collectAsStateWithLifecycle()

    // стан дозволу перечитується при поверненні в застосунок (користувач міг змінити в налаштуваннях)
    var canPost by remember { mutableStateOf(Notifier.canPost(ctx)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { canPost = Notifier.canPost(ctx) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        canPost = Notifier.canPost(ctx)
    }

    val pushSample = remember {
        PushPayload("transformer_alert", "Перегрів трансформатора Т-1", "Температура масла 92 °C, перевірте охолодження", "high")
    }
    var lastPushJson by remember { mutableStateOf<String?>(null) }

    LazyColumn(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item { ScreenTitle("Сповіщення підстанції", "Локальні сповіщення про перевищення порогів, push — імітація") }

        item {
            SectionCard("Дозвіл на сповіщення") {
                Text(if (canPost) "✔ Сповіщення дозволені" else "✘ Сповіщення вимкнені або немає дозволу (події лишаються у списку нижче)",
                    color = if (canPost) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!canPost && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        Button(onClick = { permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text("Надати дозвіл") }
                    }
                    OutlinedButton(onClick = {
                        ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }) { Text("Канали (налаштування)") }
                }
            }
        }

        item {
            SectionCard("Категорії сповіщень") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AlertCategory.values().forEach { c ->
                        FilterChip(selected = c in enabled, onClick = { AlertCenter.setEnabled(c, c !in enabled) },
                            label = { Text(c.label) })
                    }
                }
                Text("Канали: «Аварії» (високий пріоритет, вібрація), «Попередження» (звичайний), «Інформація» (тихий).",
                    style = MaterialTheme.typography.bodySmall)
            }
        }

        item {
            SectionCard("Створення подій") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Перевантаження (автосповіщення за порогами)", Modifier.weight(1f))
                    Switch(checked = overload, onCheckedChange = vm::setOverload)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { AlertCenter.postManual(ctx, SensorKind.OIL_TEMP, Level.ALARM, 93f) }) { Text("Тест: аварія t°") }
                    Button(onClick = { AlertCenter.postManual(ctx, SensorKind.CURRENT, Level.WARNING, 520f) }) { Text("Тест: навантаження") }
                    OutlinedButton(onClick = { AlertCenter.scheduleReminder(ctx, 10, "Час зняти покази лічильників ПС «Дарниця»") }) {
                        Text("Нагадування через 10 с")
                    }
                    OutlinedButton(onClick = { lastPushJson = pushSample.toJson(); vm.simulatePush(pushSample) }) {
                        Text("Імітувати push")
                    }
                    TextButton(onClick = { AlertCenter.clear(ctx) }) { Text("Очистити") }
                }
                if (pending > 0) Text("Заплановано нагадувань: $pending", style = MaterialTheme.typography.labelMedium)
                lastPushJson?.let {
                    Text("«Сервер» надіслав (через 2 с обробить служба):", style = MaterialTheme.typography.labelMedium)
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        item {
            SectionCard("Про push") {
                Text("Справжній push (Firebase Cloud Messaging) потребує google-services.json та серверу, тому тут " +
                    "серверне сповіщення замінено локальною симуляцією: JSON-повідомлення розбирається так, як це робив би " +
                    "FirebaseMessagingService.onMessageReceived, і показується тим самим механізмом сповіщень.",
                    style = MaterialTheme.typography.bodySmall)
            }
        }

        item { Text("Події (${alerts.size})", Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold) }
        if (alerts.isEmpty()) item {
            Text("Подій ще немає. Увімкніть перевантаження або натисніть тестову кнопку.", Modifier.padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(alerts, key = { it.id }) { a -> AlertCard(a, onAck = { AlertCenter.acknowledge(ctx, a.id) },
            onSnooze = { AlertCenter.snooze(ctx, a.id, 1) }) }
    }
}

@Composable
private fun AlertCard(a: AlertItem, onAck: () -> Unit, onSnooze: () -> Unit) {
    val color = levelColor(a.level)
    val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(a.timeMs))
    Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(12.dp)) {
            Row {
                Text(a.title, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, color = color)
                Text(time, style = MaterialTheme.typography.labelMedium)
            }
            Text(a.text, style = MaterialTheme.typography.bodySmall)
            Text("${a.status.label} • джерело: ${originLabel(a.origin)}", style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (a.status == AlertStatus.ACTIVE && a.level != Level.NORMAL) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onAck) { Text("Підтвердити") }
                    OutlinedButton(onClick = onSnooze) { Text("Відкласти 1 хв") }
                }
            }
        }
    }
}

private fun originLabel(o: String) = when (o) {
    "sensor" -> "датчик"
    "push" -> "push (симуляція)"
    else -> "планувальник"
}
