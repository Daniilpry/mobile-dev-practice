package ua.kpi.substation.rgr.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ua.kpi.substation.rgr.data.local.EventEntity
import ua.kpi.substation.rgr.data.repo.EventFilter
import ua.kpi.substation.rgr.domain.EventCategory
import ua.kpi.substation.rgr.domain.Severity
import ua.kpi.substation.rgr.ui.components.StatusDot
import ua.kpi.substation.rgr.ui.theme.StatusColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Завдання 4: журнал подій і тривог (Room) — пошук, фільтрація, сортування, квитування. */
@Composable
fun EventsScreen(
    events: List<EventEntity>,
    filter: EventFilter,
    onQuery: (String) -> Unit,
    onSeverity: (Severity?) -> Unit,
    onCategory: (EventCategory?) -> Unit,
    onToggleUnacked: () -> Unit,
    onToggleSort: () -> Unit,
    onAck: (Long) -> Unit,
    onAckAll: () -> Unit
) {
    val df = SimpleDateFormat("dd.MM HH:mm:ss", Locale.getDefault())
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(filter.query, onQuery, Modifier.weight(1f).testTag("search"), singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, null) }, placeholder = { Text("Пошук за текстом або кодом") })
            IconButton(onClick = onToggleSort) { Icon(Icons.Filled.SwapVert, "Сортування") }
            IconButton(onClick = onAckAll) { Icon(Icons.Filled.DoneAll, "Квитувати всі") }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(filter.severity == null, { onSeverity(null) }, { Text("Усі") })
            Severity.entries.forEach { s -> FilterChip(filter.severity == s, { onSeverity(if (filter.severity == s) null else s) }, { Text(s.title) }) }
            FilterChip(filter.onlyUnacked, onToggleUnacked, { Text("Неквитовані") }, modifier = Modifier.testTag("unacked"))
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            EventCategory.entries.forEach { c -> FilterChip(filter.category == c, { onCategory(if (filter.category == c) null else c) }, { Text(c.title) }) }
        }
        Text("Знайдено: ${events.size} · ${if (filter.newestFirst) "спочатку нові" else "спочатку старі"}",
            style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(vertical = 4.dp))
        LazyColumn(Modifier.testTag("events"), contentPadding = PaddingValues(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(events, key = { it.id }) { e ->
                Card(colors = CardDefaults.cardColors(
                    containerColor = if (!e.acknowledged && e.severity == Severity.ALARM) StatusColors.alarm.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surface)) {
                    Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        StatusDot(StatusColors.of(e.severity), 12.dp)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text("${df.format(Date(e.timestamp))} · ${e.category.title} · ${e.code}", style = MaterialTheme.typography.labelSmall)
                            Text(e.message, style = MaterialTheme.typography.bodyMedium, fontWeight = if (e.acknowledged) FontWeight.Normal else FontWeight.SemiBold)
                            if (e.acknowledged && e.ackTimestamp != null && e.severity != Severity.INFO)
                                Text("Квитовано ${df.format(Date(e.ackTimestamp))}", style = MaterialTheme.typography.labelSmall, color = StatusColors.normal)
                        }
                        if (!e.acknowledged) TextButton(onClick = { onAck(e.id) }) { Text("Квитувати") }
                    }
                }
            }
        }
    }
}
