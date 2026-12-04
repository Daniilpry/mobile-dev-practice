package ua.kpi.substation.pw04.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ua.kpi.substation.pw04.data.Substation

/** Кольорова крапка стану. */
@Composable
fun StateDot(s: Substation, size: Int = 12) {
    Box(Modifier.size(size.dp).background(stateColor(s.state), CircleShape))
}

/**
 * Картка підстанції (спільна для ПЗ 14–16): назва, тип, опис, напруга/потужність, смуга навантаження.
 * selected підсвічує картку (синхронізація з маркером на мапі); extra — додатковий рядок (напр. відстань).
 */
@Composable
fun SubstationCard(
    s: Substation,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    extra: String? = null,
    content: @Composable () -> Unit = {}
) {
    Card(
        modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surface
        ),
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        elevation = CardDefaults.cardElevation(if (selected) 4.dp else 1.dp)
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StateDot(s)
                Spacer(Modifier.width(8.dp))
                Text(s.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${s.voltageKv} кВ", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            }
            Text("${s.kind} • ${s.state.label} • ${s.powerMva} МВА", style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (extra != null) Text(extra, style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.tertiary, fontWeight = FontWeight.Medium)
            Text(s.description, style = MaterialTheme.typography.bodySmall, maxLines = 2,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                LinearProgressIndicator(progress = { s.loadPercent / 100f },
                    modifier = Modifier.weight(1f).height(6.dp), color = stateColor(s.state))
                Text("  ${s.loadPercent}%", style = MaterialTheme.typography.labelMedium)
            }
            content()
        }
    }
}

/** Відступ між картками в списках. */
val ListSpacing = Arrangement.spacedBy(8.dp)

@Composable
fun ScreenTitle(text: String, sub: String? = null) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
