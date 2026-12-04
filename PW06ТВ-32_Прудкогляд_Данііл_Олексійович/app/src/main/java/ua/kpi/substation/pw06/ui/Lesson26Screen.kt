@file:OptIn(ExperimentalLayoutApi::class)

package ua.kpi.substation.pw06.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ua.kpi.substation.pw06.data.ResourceViewModel
import ua.kpi.substation.pw06.data.SettingsRepository
import ua.kpi.substation.pw06.data.ThemeMode
import ua.kpi.substation.pw06.logic.Level
import ua.kpi.substation.pw06.logic.ResourceLogic

/**
 * ПЗ 26. Моніторинг ресурсів пристрою в реальному часі: батарея, RAM, пам'ять процесу, сховище,
 * CPU процесу, мережа. Дані надходять потоком Flow (Dispatchers.Default), індикатори анімуються,
 * на широких екранах плитки розкладаються у дві колонки, тема (системна/світла/темна) зберігається.
 */
@Composable
fun Lesson26Screen(vm: ResourceViewModel, settings: SettingsRepository, onBack: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val theme by settings.theme.collectAsStateWithLifecycle()
    val cur = ui.current

    LessonScaffold("ПЗ 26 · Ресурси пристрою", onBack) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Тема:", Modifier.padding(top = 10.dp), fontSize = 13.sp)
                ThemeMode.entries.forEach { m ->
                    FilterChip(theme == m, { settings.setTheme(m) }, label = { Text(m.title, fontSize = 12.sp) }, modifier = Modifier.testTag("theme_${m.name}"))
                }
            }
            if (cur == null) { Text("Очікування даних…"); return@Column }

            val batLevel = ResourceLogic.levelBattery(cur.batteryPercent, cur.charging)
            val ramPct = ResourceLogic.percent(cur.ramUsedBytes, cur.ramTotalBytes)
            val heapPct = ResourceLogic.percent(cur.heapUsedBytes, cur.heapMaxBytes)
            val stPct = ResourceLogic.percent(cur.storageUsedBytes, cur.storageTotalBytes)

            // Адаптивність: ≥ 600 dp — дві колонки плиток, інакше одна.
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val tiles: List<@Composable () -> Unit> = listOf(
                    { Meter("Батарея", cur.batteryPercent, ResourceLogic.levelBattery(cur.batteryPercent, cur.charging),
                        "${cur.batteryPercent} %" + (if (cur.charging) " · заряджається" else "") + " · ${"%.1f".format(java.util.Locale.ROOT, cur.batteryTempC)} °C", "meterBattery") },
                    { Meter("Оперативна пам'ять", ramPct, ResourceLogic.levelUsed(ramPct),
                        "${ResourceLogic.formatBytes(cur.ramUsedBytes)} із ${ResourceLogic.formatBytes(cur.ramTotalBytes)}", "meterRam") },
                    { Meter("Купа застосунку (Runtime)", heapPct, ResourceLogic.levelUsed(heapPct),
                        "${ResourceLogic.formatBytes(cur.heapUsedBytes)} із ${ResourceLogic.formatBytes(cur.heapMaxBytes)}", "meterHeap") },
                    { Meter("Сховище даних", stPct, ResourceLogic.levelUsed(stPct),
                        "${ResourceLogic.formatBytes(cur.storageUsedBytes)} із ${ResourceLogic.formatBytes(cur.storageTotalBytes)}", "meterStorage") },
                    { Meter("CPU (процес застосунку)", cur.cpuPercent, ResourceLogic.levelUsed(cur.cpuPercent), "${cur.cpuPercent} %", "meterCpu") },
                    { NetworkTile(cur.network, cur.networkValidated) },
                )
                if (maxWidth >= 600.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        tiles.chunked(2).forEach { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                pair.forEach { t -> Column(Modifier.weight(1f)) { t() } }
                            }
                        }
                    }
                } else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { tiles.forEach { it() } }
            }

            SectionCard("Історія CPU та RAM, % (останні ${ui.cpuHistory.size} с)") {
                HistoryChart(ui.cpuHistory, ui.ramHistory, Modifier.fillMaxWidth().height(110.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("— CPU", color = Color(0xFFEF6C00), fontSize = 12.sp)
                    Text("— RAM", color = Color(0xFF1565C0), fontSize = 12.sp)
                }
            }
            Text("Оновлення щосекунди; збір зупиняється, коли екран не видимий.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Індикатор ресурсу: заповнення й колір плавно анімуються. */
@Composable
private fun Meter(title: String, percent: Int, level: Level, detail: String, tag: String) {
    val frac by animateFloatAsState(percent / 100f, tween(600), label = "meter")
    val color by animateColorAsState(StatusColors.of(level), tween(500), label = "meterColor")
    SectionCard(title, Modifier.testTag(tag)) {
        LinearProgressIndicator(progress = { frac }, color = color, modifier = Modifier.fillMaxWidth().height(10.dp))
        Text(detail, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun NetworkTile(label: String, validated: Boolean) {
    SectionCard("Мережа", Modifier.testTag("meterNetwork")) {
        Text(label, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(if (label == "Немає") "Підключення відсутнє" else if (validated) "Інтернет доступний" else "Підключення без доступу до інтернету",
            fontSize = 12.sp, color = if (label != "Немає" && validated) StatusColors.ok else StatusColors.warn)
    }
}

/** Двосерійний лінійний графік відсотків (0–100). */
@Composable
private fun HistoryChart(cpu: List<Int>, ram: List<Int>, modifier: Modifier) {
    val grid = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier) {
        for (i in 0..4) drawLine(grid, Offset(0f, size.height * i / 4), Offset(size.width, size.height * i / 4), 1f)
        fun line(d: List<Int>, c: Color) {
            if (d.size < 2) return
            val p = Path()
            d.forEachIndexed { i, v ->
                val x = size.width * i / 39f      // шкала завжди на 40 точок — графік «набігає» справа
                val y = size.height - v / 100f * size.height
                if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            drawPath(p, c, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
        }
        line(cpu, Color(0xFFEF6C00)); line(ram, Color(0xFF1565C0))
    }
}
