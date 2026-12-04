package ua.kpi.substation.pw02.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ua.kpi.substation.pw02.logic.MeasurementRecord
import ua.kpi.substation.pw02.logic.TelemetryAnalyzer
import ua.kpi.substation.pw02.ui.components.EmptyState
import ua.kpi.substation.pw02.ui.components.ScreenScaffold
import ua.kpi.substation.pw02.ui.components.SectionCard
import ua.kpi.substation.pw02.ui.components.StatusBadge
import ua.kpi.substation.pw02.ui.fmt1
import ua.kpi.substation.pw02.ui.formatTime

/**
 * Екран деталей одного запису (аргумент маршруту — id). Якщо запис уже видалено, показується пояснення.
 */
@Composable
fun DetailScreen(record: MeasurementRecord?, onBack: () -> Unit, onDelete: () -> Unit) {
    ScreenScaffold(title = "Запис №${record?.id ?: "—"}", onBack = onBack) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (record == null) { EmptyState("Запис не знайдено (можливо, видалено)"); return@Column }
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionCard(record.station.name) {
                    StatusBadge(record.status)
                    Text("Напруга: ${fmt1(record.reading.voltageKv)} кВ (номінал ${record.station.nominalKv.toInt()} кВ)")
                    Text("Струм: ${fmt1(record.reading.currentA)} А")
                    Text("Температура: ${fmt1(record.reading.temperatureC)} °C")
                    Text("Повна потужність: ${fmt1(TelemetryAnalyzer.apparentPowerMva(record.reading.voltageKv, record.reading.currentA))} МВА " +
                        "(завантаження ${fmt1(record.loadPercent)} %)")
                    Text("Час: ${formatTime(record.createdAt)}")
                    if (record.comment.isNotBlank()) Text("Коментар: ${record.comment}")
                }
                val reasons = TelemetryAnalyzer.reasons(record.station, record.reading)
                if (reasons.isNotEmpty()) SectionCard("Причини статусу") {
                    reasons.forEach { Text("• $it", color = MaterialTheme.colorScheme.error) }
                }
                Button(onClick = onDelete, modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("Видалити запис") }
            }
        }
    }
}
