@file:OptIn(ExperimentalLayoutApi::class)

package ua.kpi.substation.pw06.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ua.kpi.substation.pw06.data.AnimationViewModel
import ua.kpi.substation.pw06.logic.Status
import java.util.Locale

/** Кольорові схеми графіка (налаштовується користувачем — просунутий рівень). */
private enum class Palette(val title: String, val temp: Color, val load: Color) {
    CLASSIC("Класична", Color(0xFFD84315), Color(0xFF1565C0)),
    CONTRAST("Контрастна", Color(0xFFAD1457), Color(0xFF00695C)),
    COOL("Холодна", Color(0xFF6A1B9A), Color(0xFF00838F)),
}

/**
 * ПЗ 21. Анімована динамічна візуалізація телеметрії трансформатора:
 *  - animateFloatAsState — плавні дугові індикатори U, I, T;
 *  - animateColorAsState + AnimatedContent — зміна статусу з переходом;
 *  - AnimatedVisibility — поява аварійного банера;
 *  - rememberInfiniteTransition — пульсація індикатора тривоги;
 *  - Animatable — «домальовування» лінії графіка при відкритті;
 *  - animateDpAsState — масштаб висоти графіка (користувацьке налаштування).
 */
@Composable
fun Lesson21Screen(vm: AnimationViewModel, onBack: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    var palette by rememberSaveable { mutableStateOf(Palette.CLASSIC) }
    var chartScale by rememberSaveable { mutableFloatStateOf(1f) }
    var showTemp by rememberSaveable { mutableStateOf(true) }
    var showLoad by rememberSaveable { mutableStateOf(true) }

    LessonScaffold("ПЗ 21 · Анімація даних", onBack) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // --- Статус із анімованим переходом ---
            SectionCard("Стан трансформатора Т-1, 110 кВ") {
                StatusHeader(s.status, s.tempC)
                // Банер тривоги з'являється/зникає анімовано (розгортання + прозорість).
                AnimatedVisibility(
                    visible = s.status != Status.NORMAL,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    AlarmBanner(s.status)
                }
            }

            // --- Три дугові індикатори ---
            SectionCard("Анімовані індикатори") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    ArcGauge("U, кВ", s.voltageKv.toFloat(), 90f, 130f, Color(0xFF1565C0), "%.1f")
                    ArcGauge("I, А", s.currentA.toFloat(), 0f, 600f, Color(0xFF00897B), "%.0f")
                    ArcGauge("T, °C", s.tempC.toFloat(), 30f, 120f, StatusColors.of(s.status), "%.1f")
                }
            }

            // --- Графік із двома рядами даних ---
            SectionCard("Динаміка T та P (останні 30 вимірювань)") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(showTemp, { showTemp = !showTemp }, label = { Text("Температура") }, modifier = Modifier.testTag("chipTemp"))
                    FilterChip(showLoad, { showLoad = !showLoad }, label = { Text("Потужність") })
                }
                // Висота графіка анімується при зміні масштабу.
                val chartHeight by animateDpAsState(160.dp * chartScale, tween(400), label = "chartH")
                LiveChart(s.tempHistory, s.loadHistory, showTemp, showLoad, palette, Modifier.fillMaxWidth().height(chartHeight))
                Text("Масштаб: ${String.format(Locale.ROOT, "%.1f", chartScale)}×", fontSize = 12.sp)
                Slider(chartScale, { chartScale = it }, valueRange = 0.6f..1.6f, modifier = Modifier.testTag("scaleSlider"))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Palette.entries.forEach { p ->
                        FilterChip(palette == p, { palette = p }, label = { Text(p.title, fontSize = 12.sp) })
                    }
                }
            }

            // --- Анімований лічильник та керування ---
            SectionCard("Керування та лічильник вимірювань") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Вимірювань: ", fontSize = 14.sp)
                    // AnimatedContent: число «вилітає» вгору й замінюється новим.
                    AnimatedContent(
                        targetState = s.tick,
                        transitionSpec = {
                            (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut())
                        },
                        label = "counter",
                    ) { n -> Text("$n", fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.testTag("tickValue")) }
                    Spacer(Modifier.width(16.dp))
                    Text(if (s.paused) "пауза" else "оновлення кожні 1,2 с", fontSize = 12.sp)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(vm::togglePause, modifier = Modifier.testTag("pauseBtn")) { Text(if (s.paused) "Продовжити" else "Пауза") }
                    Button(vm::peak, modifier = Modifier.testTag("peakBtn")) { Text("Піковий режим") }
                    OutlinedButton(vm::cool) { Text("Охолодити") }
                }
            }
        }
    }
}

/** Заголовок статусу: колір анімується, текст змінюється через AnimatedContent (fade). */
@Composable
private fun StatusHeader(status: Status, temp: Double) {
    val color by animateColorAsState(StatusColors.of(status), tween(600), label = "statusColor")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(14.dp).background(color, CircleShape))
        Spacer(Modifier.width(8.dp))
        AnimatedContent(targetState = status, transitionSpec = { fadeIn(tween(400)) togetherWith fadeOut(tween(400)) }, label = "status") { st ->
            Text(st.title, color = StatusColors.of(st), fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.testTag("statusText"))
        }
        Spacer(Modifier.width(12.dp))
        Text("T = ${String.format(Locale.ROOT, "%.1f", temp)} °C", fontSize = 14.sp)
    }
}

/** Банер тривоги з нескінченною пульсацією (infinite transition). */
@Composable
private fun AlarmBanner(status: Status) {
    val t = rememberInfiniteTransition(label = "pulse")
    val scale by t.animateFloat(1f, 1.35f, infiniteRepeatable(tween(700, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "scale")
    val alpha by t.animateFloat(1f, 0.35f, infiniteRepeatable(tween(700, easing = LinearEasing), RepeatMode.Reverse), label = "alpha")
    val c = StatusColors.of(status)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.testTag("alarmBanner")) {
        Box(Modifier.size(18.dp).scale(scale).background(c.copy(alpha = alpha), CircleShape))
        Spacer(Modifier.width(12.dp))
        Text(
            if (status == Status.ALARM) "АВАРІЯ: температура масла перевищила 90 °C" else "Увага: температура масла вище 75 °C",
            color = c, fontSize = 13.sp, fontWeight = FontWeight.Medium,
        )
    }
}

/** Дуговий індикатор: кут сектора плавно змінюється animateFloatAsState. */
@Composable
private fun ArcGauge(label: String, value: Float, min: Float, max: Float, color: Color, fmt: String) {
    val target = ((value - min) / (max - min)).coerceIn(0f, 1f)
    val frac by animateFloatAsState(target, tween(900, easing = FastOutSlowInEasing), label = "arc")
    val animColor by animateColorAsState(color, tween(600), label = "arcColor")
    val track = MaterialTheme.colorScheme.outlineVariant
    Box(Modifier.size(104.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(100.dp)) {
            val stroke = Stroke(width = 14.dp.toPx(), cap = StrokeCap.Round)
            val inset = 7.dp.toPx()
            val sz = Size(size.width - inset * 2, size.height - inset * 2)
            drawArc(track, 135f, 270f, false, Offset(inset, inset), sz, style = stroke)
            drawArc(animColor, 135f, 270f * frac, false, Offset(inset, inset), sz, style = stroke)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(String.format(Locale.ROOT, fmt, value), fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(label, fontSize = 11.sp)
        }
    }
}

/**
 * Лінійний графік двох рядів (температура та потужність, кожен нормалізований до своєї шкали).
 * Animatable "малює" лінію зліва направо при першому показі; пороги 75/90 °C — пунктир.
 */
@Composable
private fun LiveChart(temp: List<Float>, load: List<Float>, showTemp: Boolean, showLoad: Boolean, p: Palette, modifier: Modifier) {
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(Unit) { reveal.animateTo(1f, tween(1200, easing = FastOutSlowInEasing)) }
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier) {
        val w = size.width; val h = size.height
        // Горизонтальна сітка
        for (i in 0..4) drawLine(gridColor, Offset(0f, h * i / 4), Offset(w, h * i / 4), 1f)
        fun series(data: List<Float>, lo: Float, hi: Float, color: Color) {
            if (data.size < 2) return
            val path = Path()
            val n = data.size
            data.forEachIndexed { i, v ->
                val x = w * i / (n - 1) * reveal.value
                val y = h - ((v - lo) / (hi - lo)).coerceIn(0f, 1f) * h
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
        }
        if (showTemp) {
            series(temp, 30f, 120f, p.temp)
            // Пороги температури
            for ((thr, c) in listOf(75f to StatusColors.warn, 90f to StatusColors.crit)) {
                val y = h - (thr - 30f) / 90f * h
                drawLine(c, Offset(0f, y), Offset(w, y), 1.5f, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
            }
        }
        if (showLoad) series(load, 0f, 28f, p.load)
    }
}
