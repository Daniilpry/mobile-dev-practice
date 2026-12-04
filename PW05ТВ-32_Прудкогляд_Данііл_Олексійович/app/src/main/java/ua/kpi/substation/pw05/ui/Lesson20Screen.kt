package ua.kpi.substation.pw05.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ua.kpi.substation.pw05.logic.*

/** Кольорова схема компонентів, яку обирає користувач. */
private enum class Palette(val label: String, val primary: Color, val secondary: Color) {
    BLUE("Синя", Color(0xFF1565C0), Color(0xFFEF6C00)),
    GREEN("Зелена", Color(0xFF2E7D32), Color(0xFF6A1B9A)),
    RED("Червона", Color(0xFFC62828), Color(0xFF00838F))
}

/**
 * ПЗ 20 — користувацькі Compose-компоненти для датчиків: стрілочні манометри струму й напруги,
 * термометр, індикатор рівня масла, рівень-бульбашка (акселерометр) та векторна панель
 * (акселерометр + гіроскоп). Користувач налаштовує розмір, кольори, масштаб векторів, анімацію й поділки.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Lesson20Screen(vm: TelemetryViewModel = viewModel()) {
    val history by vm.history.collectAsStateWithLifecycle()
    val th by vm.thresholds.collectAsStateWithLifecycle()
    val accel by vm.accel.collectAsStateWithLifecycle()
    val gyro by vm.gyro.collectAsStateWithLifecycle()

    // налаштування відображення (state hoisting: компоненти лише приймають параметри)
    var palette by remember { mutableStateOf(Palette.BLUE) }
    var sizeDp by remember { mutableFloatStateOf(170f) }
    var vecScale by remember { mutableFloatStateOf(1f) }
    var animate by remember { mutableStateOf(true) }
    var ticks by remember { mutableStateOf(true) }
    var grid by remember { mutableStateOf(true) }

    val v = history.lastOrNull()?.values.orEmpty()
    val current = v[SensorKind.CURRENT] ?: 0f
    val voltage = v[SensorKind.VOLTAGE] ?: NOMINAL_KV
    val oil = v[SensorKind.OIL_TEMP] ?: 20f
    val oilLevel = GaugeMath.oilLevelPercent(oil)
    val src = history.lastOrNull()?.sources.orEmpty()
    val hwAccel = vm.hardwareNames[SensorKind.VIBRATION] != null

    // зони шкал із порогів
    val ratedWarn = RATED_CURRENT_A * th.loadWarn / 100f
    val ratedAlarm = RATED_CURRENT_A * th.loadAlarm / 100f
    val currentZones = listOf(
        GaugeZone(0f, ratedWarn, Color(0xFF2E7D32)), GaugeZone(ratedWarn, ratedAlarm, Color(0xFFF9A825)),
        GaugeZone(ratedAlarm, 800f, Color(0xFFC62828))
    )
    val voltageZones = listOf(
        GaugeZone(95f, NOMINAL_KV * 0.9f, Color(0xFFC62828)), GaugeZone(NOMINAL_KV * 0.9f, NOMINAL_KV * 0.95f, Color(0xFFF9A825)),
        GaugeZone(NOMINAL_KV * 0.95f, NOMINAL_KV * 1.05f, Color(0xFF2E7D32)),
        GaugeZone(NOMINAL_KV * 1.05f, NOMINAL_KV * 1.1f, Color(0xFFF9A825)), GaugeZone(NOMINAL_KV * 1.1f, 125f, Color(0xFFC62828))
    )

    LazyColumn(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item { ScreenTitle("Прилади підстанції", "Користувацькі Canvas-компоненти з анімацією та параметрами") }

        item {
            SectionCard("Налаштування компонентів") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Palette.values().forEach { p ->
                        FilterChip(selected = palette == p, onClick = { palette = p }, label = { Text(p.label) })
                    }
                }
                Text("Розмір: ${sizeDp.toInt()} dp", style = MaterialTheme.typography.bodySmall)
                Slider(sizeDp, { sizeDp = it }, valueRange = 120f..190f)
                Text("Масштаб векторів: ×${"%.1f".format(vecScale)}", style = MaterialTheme.typography.bodySmall)
                Slider(vecScale, { vecScale = it }, valueRange = 0.5f..4f)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Анімація", Modifier.weight(1f)); Switch(animate, { animate = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Поділки на шкалах", Modifier.weight(1f)); Switch(ticks, { ticks = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Сітка векторної панелі", Modifier.weight(1f)); Switch(grid, { grid = it })
                }
            }
        }

        item {
            SectionCard("Манометри: струм та напруга (${src[SensorKind.CURRENT]?.label ?: "симульовано"})") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    AnalogGauge(current, 0f, 800f, "А", "Струм обмотки", currentZones, size = sizeDp.dp,
                        needleColor = palette.primary, animate = animate, showTicks = ticks)
                    AnalogGauge(voltage, 95f, 125f, "кВ", "Напруга шини", voltageZones, size = sizeDp.dp,
                        needleColor = palette.primary, animate = animate, showTicks = ticks)
                }
            }
        }

        item {
            SectionCard("Термометр і рівень масла (симульовано)") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Thermometer(oil, 0f, 120f, th.tempWarn, th.tempAlarm, height = (sizeDp + 30).dp, animate = animate)
                        Text("%.1f °C".format(oil), style = MaterialTheme.typography.titleSmall)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        LevelIndicator(oilLevel, height = (sizeDp + 30).dp, animate = animate, color = palette.secondary)
                        Text("Рівень масла", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        item {
            SectionCard("Рівень-бульбашка (акселерометр: ${if (hwAccel) "апаратний" else "немає → нуль"})") {
                val (roll, pitch) = GaugeMath.tiltDegrees(accel)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    TiltBubble(accel, size = sizeDp.dp, accent = palette.primary, animate = animate)
                    Column {
                        Text("Крен: ${"%.1f".format(roll)}°", style = MaterialTheme.typography.titleSmall)
                        Text("Тангаж: ${"%.1f".format(pitch)}°", style = MaterialTheme.typography.titleSmall)
                        Text("Нахил корпусу шафи/трансформатора", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        item {
            SectionCard("Векторна панель: акселерометр + гіроскоп${if (vm.hasGyro) "" else " (гіроскопа немає)"}") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    VectorPad(accel, gyro, size = (sizeDp + 20).dp, accelColor = palette.primary, gyroColor = palette.secondary,
                        scale = vecScale, showGrid = grid, animate = animate)
                    Column {
                        Text("Прискорення", color = palette.primary, style = MaterialTheme.typography.labelLarge)
                        Text("x ${"%.1f".format(accel.x)}  y ${"%.1f".format(accel.y)}  z ${"%.1f".format(accel.z)}", style = MaterialTheme.typography.bodySmall)
                        Text("Гіроскоп", color = palette.secondary, style = MaterialTheme.typography.labelLarge)
                        Text("x ${"%.2f".format(gyro.x)}  y ${"%.2f".format(gyro.y)}", style = MaterialTheme.typography.bodySmall)
                        Text("Вібрація: ${"%.2f".format(GaugeMath.vibration(accel))} м/с²", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        item { Text("", Modifier.padding(8.dp)) }
    }
}
