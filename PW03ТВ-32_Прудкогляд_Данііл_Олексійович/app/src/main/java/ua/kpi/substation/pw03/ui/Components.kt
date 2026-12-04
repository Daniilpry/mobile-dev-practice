package ua.kpi.substation.pw03.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ua.kpi.substation.pw03.domain.*

/** Колір статусу завантаження (зелений / жовтий / червоний). */
fun statusColor(s: LoadStatus): Color = when (s) {
    LoadStatus.NORMAL -> Color(0xFF2E7D32)
    LoadStatus.HIGH -> Color(0xFFF9A825)
    LoadStatus.OVERLOAD -> Color(0xFFC62828)
}

/** Заголовок екрана з номером заняття. */
@Composable
fun ScreenTitle(lesson: String, title: String) {
    Column(Modifier.padding(bottom = 8.dp)) {
        Text(lesson, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    }
}

/** Картка підстанції: назва, джерело, індикатор завантаження, температура, стан вимикача. */
@Composable
fun SubstationCard(s: Substation, actions: @Composable RowScope.() -> Unit = {}) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(s.name, fontWeight = FontWeight.SemiBold)
                    Text("${s.voltageKv} кВ · ${if (s.origin == Origin.REMOTE) "сервер" else "локально"}",
                        style = MaterialTheme.typography.bodySmall)
                }
                actions()
            }
            LinearProgressIndicator(progress = { (s.loadPercent / 100).toFloat().coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(), color = statusColor(s.status))
            Text("%.1f / %.1f МВт (%.0f %%) — %s".format(s.loadMw, s.capacityMw, s.loadPercent, s.status.title),
                style = MaterialTheme.typography.bodySmall, color = statusColor(s.status))
            Text("T трансформатора: %.1f °C%s · вимикач: %s".format(s.transformerTempC, if (s.overheated) " (ПЕРЕГРІВ)" else "",
                if (s.breakerClosed) "увімкнено" else "вимкнено"), style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Індикатор завантаження з підписом. */
@Composable
fun LoadingBox(text: String) {
    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
        Text(text)
    }
}

/** Картка помилки з кнопкою «Повторити» — єдина для всіх екранів. */
@Composable
fun ErrorCard(error: AppError, onRetry: (() -> Unit)?) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Помилка: $error", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onErrorContainer)
            Text(ErrorMessages.text(error), color = MaterialTheme.colorScheme.onErrorContainer)
            if (onRetry != null) Button(onClick = onRetry) { Text("Повторити") }
        }
    }
}
