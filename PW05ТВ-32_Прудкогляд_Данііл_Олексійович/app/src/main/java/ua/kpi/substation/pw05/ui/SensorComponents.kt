package ua.kpi.substation.pw05.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import ua.kpi.substation.pw05.logic.GaugeMath
import ua.kpi.substation.pw05.logic.Vec3

// ---------------------------------------------------------------------------------------------
// ПЗ 20 — користувацькі Compose-компоненти для датчиків. Усі малюються на Canvas, мають параметри
// (розмір, кольори, шкала, анімація) і не містять стану датчика: значення передаються ззовні
// (state hoisting), тому компоненти легко перевикористовувати й тестувати.
// ---------------------------------------------------------------------------------------------

/** Кольорова зона шкали приладу: від from до to (в одиницях значення). */
data class GaugeZone(val from: Float, val to: Float, val color: Color)

/** Плавна анімація числа: пружина або миттєве значення (параметр animated). */
@Composable
private fun animated(target: Float, animated: Boolean): Float {
    val v by animateFloatAsState(
        target, label = "anim",
        animationSpec = if (animated) spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow) else snap()
    )
    return v
}

/**
 * Стрілочний манометр/gauge: дуга 270° із кольоровими зонами, поділки з підписами, стрілка з
 * пружинною анімацією, цифрове значення в центрі. Параметри: діапазон, зони, колір стрілки, розмір.
 */
@Composable
fun AnalogGauge(
    value: Float, min: Float, max: Float, unit: String, title: String,
    zones: List<GaugeZone>, modifier: Modifier = Modifier, size: Dp = 180.dp,
    needleColor: Color = Color(0xFF263238), animate: Boolean = true, showTicks: Boolean = true
) {
    val measurer = rememberTextMeasurer()
    val textColor = MaterialTheme.colorScheme.onSurface
    val trackColor = MaterialTheme.colorScheme.outlineVariant
    val shown = animated(value.coerceIn(min, max), animate)
    Canvas(modifier.size(size)) {
        val stroke = size.toPx() * 0.07f
        val d = this.size.minDimension - stroke * 2
        val tl = Offset(stroke, stroke)
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        val r = d / 2f
        // фон дуги + кольорові зони
        drawArc(trackColor, 135f, 270f, false, tl, Size(d, d), style = Stroke(stroke))
        zones.forEach { z ->
            val f0 = GaugeMath.fraction(z.from, min, max); val f1 = GaugeMath.fraction(z.to, min, max)
            drawArc(z.color, GaugeMath.angle(f0), 270f * (f1 - f0), false, tl, Size(d, d), style = Stroke(stroke))
        }
        // поділки та підписи
        if (showTicks) for (i in 0..10) {
            val a = Math.toRadians(GaugeMath.angle(i / 10f).toDouble())
            val major = i % 5 == 0
            val r1 = r - stroke * 0.8f; val r2 = r1 - (if (major) 12.dp.toPx() else 6.dp.toPx())
            drawLine(textColor, c + Offset(cos(a).toFloat() * r1, sin(a).toFloat() * r1),
                c + Offset(cos(a).toFloat() * r2, sin(a).toFloat() * r2), if (major) 3f else 1.5f)
            if (major) {
                val t = measurer.measure("%.0f".format(min + (max - min) * i / 10f), TextStyle(fontSize = 9.sp, color = textColor))
                val rt = r2 - 10.dp.toPx()
                drawText(t, topLeft = c + Offset(cos(a).toFloat() * rt - t.size.width / 2f, sin(a).toFloat() * rt - t.size.height / 2f))
            }
        }
        // стрілка
        val ang = Math.toRadians(GaugeMath.angle(GaugeMath.fraction(shown, min, max)).toDouble())
        val len = r - stroke * 1.2f
        drawLine(needleColor, c, c + Offset(cos(ang).toFloat() * len, sin(ang).toFloat() * len), 5.dp.toPx(), StrokeCap.Round)
        drawCircle(needleColor, 8.dp.toPx(), c)
        // цифрове значення й заголовок
        val vt = measurer.measure("%.1f %s".format(value, unit), TextStyle(fontSize = 15.sp, color = textColor))
        drawText(vt, topLeft = Offset(c.x - vt.size.width / 2f, c.y + r * 0.45f))
        val tt = measurer.measure(title, TextStyle(fontSize = 11.sp, color = textColor.copy(alpha = 0.7f)))
        drawText(tt, topLeft = Offset(c.x - tt.size.width / 2f, c.y + r * 0.45f + vt.size.height))
    }
}

/**
 * Термометр: колба й трубка, рівень «ртуті» анімується, колір залежить від порогів (норма/попередження/аварія),
 * риски порогів і шкала кожні 20 °C.
 */
@Composable
fun Thermometer(
    value: Float, min: Float, max: Float, warn: Float, alarm: Float,
    modifier: Modifier = Modifier, width: Dp = 90.dp, height: Dp = 200.dp, animate: Boolean = true
) {
    val measurer = rememberTextMeasurer()
    val textColor = MaterialTheme.colorScheme.onSurface
    val trackColor = MaterialTheme.colorScheme.outlineVariant
    val shown = animated(value.coerceIn(min, max), animate)
    val fill = when { value >= alarm -> Color(0xFFC62828); value >= warn -> Color(0xFFF9A825); else -> Color(0xFF2E7D32) }
    Canvas(modifier.size(width, height)) {
        val bulbR = size.width * 0.22f
        val tubeW = bulbR * 0.8f
        val cx = size.width * 0.35f
        val top = 14.dp.toPx(); val bulbC = Offset(cx, size.height - bulbR - 4.dp.toPx())
        val tubeBottom = bulbC.y - bulbR * 0.5f
        fun yOf(v: Float) = tubeBottom - (tubeBottom - top) * GaugeMath.fraction(v, min, max)
        // трубка та колба (фон)
        drawRoundRect(trackColor, Offset(cx - tubeW / 2, top), Size(tubeW, tubeBottom - top + bulbR), CornerRadius(tubeW / 2))
        drawCircle(trackColor, bulbR, bulbC)
        // «ртуть»
        val inner = tubeW * 0.55f
        drawRoundRect(fill, Offset(cx - inner / 2, yOf(shown)), Size(inner, tubeBottom - yOf(shown) + bulbR * 0.5f), CornerRadius(inner / 2))
        drawCircle(fill, bulbR * 0.8f, bulbC)
        // шкала та пороги
        var v = (kotlin.math.ceil(min / 20f) * 20f)
        while (v <= max) {
            drawLine(textColor, Offset(cx + tubeW / 2 + 3.dp.toPx(), yOf(v)), Offset(cx + tubeW / 2 + 10.dp.toPx(), yOf(v)), 2f)
            val t = measurer.measure("%.0f".format(v), TextStyle(fontSize = 9.sp, color = textColor))
            drawText(t, topLeft = Offset(cx + tubeW / 2 + 12.dp.toPx(), yOf(v) - t.size.height / 2f))
            v += 20f
        }
        drawLine(Color(0xFFF9A825), Offset(cx - tubeW, yOf(warn)), Offset(cx + tubeW / 2 + 3.dp.toPx(), yOf(warn)), 3f)
        drawLine(Color(0xFFC62828), Offset(cx - tubeW, yOf(alarm)), Offset(cx + tubeW / 2 + 3.dp.toPx(), yOf(alarm)), 3f)
    }
}

/**
 * Індикатор рівня масла в баку: прямокутний резервуар, рівень анімується, а поверхня «хвилює»
 * (нескінченна анімація фази синусоїди). Нижче lowLimit — червоний колір.
 */
@Composable
fun LevelIndicator(
    percent: Float, modifier: Modifier = Modifier, width: Dp = 110.dp, height: Dp = 200.dp,
    lowLimit: Float = 30f, color: Color = Color(0xFF8D6E63), animate: Boolean = true
) {
    val measurer = rememberTextMeasurer()
    val textColor = MaterialTheme.colorScheme.onSurface
    val frame = MaterialTheme.colorScheme.outline
    val level = animated(percent.coerceIn(0f, 100f), animate)
    val phase by rememberInfiniteTransition(label = "wave").animateFloat(
        0f, (2 * PI).toFloat(), infiniteRepeatable(tween(2500, easing = LinearEasing), RepeatMode.Restart), label = "phase"
    )
    Canvas(modifier.size(width, height)) {
        val pad = 6.dp.toPx()
        val tank = Size(size.width - pad * 2, size.height - pad * 2)
        val surfaceY = pad + tank.height * (1f - level / 100f)
        val col = if (percent < lowLimit) Color(0xFFC62828) else color
        // рідина з хвилею на поверхні
        val path = Path().apply {
            moveTo(pad, size.height - pad)
            lineTo(pad, surfaceY)
            val steps = 24
            for (i in 0..steps) {
                val x = pad + tank.width * i / steps
                lineTo(x, surfaceY + (if (animate) 3.dp.toPx() * sin(phase + i * 0.6f) else 0f))
            }
            lineTo(pad + tank.width, size.height - pad)
            close()
        }
        drawPath(path, col.copy(alpha = 0.85f))
        drawRoundRect(frame, Offset(pad, pad), tank, CornerRadius(8.dp.toPx()), style = Stroke(3.dp.toPx()))
        // мітка мінімального рівня
        val lowY = pad + tank.height * (1f - lowLimit / 100f)
        drawLine(Color(0xFFC62828), Offset(pad, lowY), Offset(pad + tank.width, lowY), 2f)
        val t = measurer.measure("%.0f %%".format(percent), TextStyle(fontSize = 16.sp, color = textColor))
        drawText(t, topLeft = Offset(size.width / 2f - t.size.width / 2f, pad + tank.height / 2f - t.size.height / 2f))
    }
}

/**
 * Рівень-«бульбашка» за акселерометром: бульбашка зміщується проти нахилу з пружинною анімацією;
 * кільця на 5° і 10°; зелений колір, коли нахил менший за 2°.
 */
@Composable
fun TiltBubble(
    accel: Vec3, modifier: Modifier = Modifier, size: Dp = 180.dp,
    accent: Color = Color(0xFF1565C0), animate: Boolean = true
) {
    val (roll, pitch) = GaugeMath.tiltDegrees(accel)
    val (ox, oy) = GaugeMath.bubbleOffset(accel)
    val bx = animated(ox, animate); val by = animated(oy, animate)
    val ring = MaterialTheme.colorScheme.outline
    val level = kotlin.math.abs(roll) < 2f && kotlin.math.abs(pitch) < 2f
    Canvas(modifier.size(size)) {
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        val r = this.size.minDimension / 2f - 6.dp.toPx()
        for (k in 1..3) drawCircle(ring.copy(alpha = 0.4f), r * k / 3f, c, style = Stroke(1.5f))
        drawLine(ring, Offset(c.x - r, c.y), Offset(c.x + r, c.y), 1.5f)
        drawLine(ring, Offset(c.x, c.y - r), Offset(c.x, c.y + r), 1.5f)
        drawCircle(if (level) Color(0xFF2E7D32) else accent, r * 0.14f, c + Offset(bx * r * 0.85f, by * r * 0.85f))
    }
}

/**
 * Векторна панель кількох датчиків одночасно: стрілка прискорення (x, y) та стрілка кутової швидкості
 * (гіроскоп). scale — «збільшення» (більше — довші стрілки), кольори налаштовуються, сітка вмикається.
 */
@Composable
fun VectorPad(
    accel: Vec3, gyro: Vec3, modifier: Modifier = Modifier, size: Dp = 200.dp,
    accelColor: Color = Color(0xFF1565C0), gyroColor: Color = Color(0xFFEF6C00),
    scale: Float = 1f, showGrid: Boolean = true, animate: Boolean = true
) {
    val ax = animated(accel.x, animate); val ay = animated(accel.y, animate)
    val gx = animated(gyro.x, animate); val gy = animated(gyro.y, animate)
    val grid = MaterialTheme.colorScheme.outline
    Canvas(modifier.size(size)) {
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        val r = this.size.minDimension / 2f - 6.dp.toPx()
        if (showGrid) {
            for (k in 1..4) drawCircle(grid.copy(alpha = 0.3f), r * k / 4f, c, style = Stroke(1.2f))
            drawLine(grid, Offset(c.x - r, c.y), Offset(c.x + r, c.y), 1.5f)
            drawLine(grid, Offset(c.x, c.y - r), Offset(c.x, c.y + r), 1.5f)
        }
        // прискорення: на межі кола — 10 м/с² / scale; екранна вісь Y спрямована вниз, тож інвертуємо
        arrow(c, Offset(-ax / 10f * r * scale, ay / 10f * r * scale), r, accelColor)
        // гіроскоп: на межі кола — 2 рад/с / scale
        arrow(c, Offset(-gx / 2f * r * scale, gy / 2f * r * scale), r, gyroColor)
    }
}

/** Стрілка з вершиною, довжина обмежена радіусом кола. */
private fun DrawScope.arrow(from: Offset, delta: Offset, maxLen: Float, color: Color) {
    val len = kotlin.math.sqrt(delta.x * delta.x + delta.y * delta.y)
    if (len < 2f) { drawCircle(color, 4.dp.toPx(), from); return }
    val k = if (len > maxLen) maxLen / len else 1f
    val to = from + Offset(delta.x * k, delta.y * k)
    drawLine(color, from, to, 4.dp.toPx(), StrokeCap.Round)
    val a = kotlin.math.atan2(to.y - from.y, to.x - from.x)
    val head = 10.dp.toPx()
    for (s in listOf(-0.5f, 0.5f)) {
        drawLine(color, to, Offset(to.x - head * cos(a + s), to.y - head * sin(a + s)), 4.dp.toPx(), StrokeCap.Round)
    }
}
