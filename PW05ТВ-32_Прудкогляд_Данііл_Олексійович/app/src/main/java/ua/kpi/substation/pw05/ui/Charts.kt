package ua.kpi.substation.pw05.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ua.kpi.substation.pw05.logic.ChartMath

/**
 * Універсальний інтерактивний графік на Canvas (ПЗ 19), без зовнішніх бібліотек.
 *  - showBars / showLine — стовпчики та/або лінія для ОДНОГО набору даних (комбінований графік);
 *  - showMovingAvg — додаткова лінія ковзного середнього (3 точки);
 *  - showStats — штрихові лінії середнього та піку з підписами;
 *  - zoom/pan — масштабування (щипок/кнопки) та прокручування видимого вікна даних;
 *  - тап по графіку показує підказку (tooltip) з назвою та значенням.
 * Нормалізація осі Y: верхня межа — «гарне» число (ChartMath.niceCeil), тому осі коректні при зміні даних.
 */
@Composable
fun ValueChart(
    values: List<Float>, labels: List<String>, unit: String,
    modifier: Modifier = Modifier,
    showBars: Boolean = true, showLine: Boolean = true, showMovingAvg: Boolean = false, showStats: Boolean = false,
    barColor: Color = Color(0xFF64B5F6), lineColor: Color = Color(0xFF1565C0),
    zoom: Float = 1f, pan: Float = 0f, onViewport: ((Float, Float) -> Unit)? = null
) {
    val measurer = rememberTextMeasurer()
    var selected by remember { mutableIntStateOf(-1) }
    val range = ChartMath.visibleRange(values.size, zoom, pan)
    val vis = if (values.isEmpty()) emptyList() else values.slice(range)
    val visLabels = if (labels.size == values.size && values.isNotEmpty()) labels.slice(range) else emptyList()
    val sel = if (selected in vis.indices) selected else -1
    val axisColor = Color.Gray
    val textColor = MaterialTheme.colorScheme.onSurface

    Canvas(
        modifier.fillMaxWidth().height(220.dp)
            .pointerInput(vis.size) {
                detectTapGestures { o ->
                    val left = 40.dp.toPx()
                    selected = ChartMath.nearestIndex(o.x - left, size.width - left, vis.size)
                }
            }
            .pointerInput(onViewport, zoom, pan) {
                if (onViewport != null) detectTransformGestures { _, panChange, zoomChange, _ ->
                    val z = (zoom * zoomChange).coerceIn(1f, 8f)
                    // перетягування вліво зсуває вікно вправо (до нових даних)
                    val p = (pan - panChange.x / size.width * 1.5f).coerceIn(0f, 1f)
                    onViewport(z, p)
                }
            }
    ) {
        if (vis.isEmpty()) return@Canvas
        val left = 40.dp.toPx(); val bottom = 22.dp.toPx(); val top = 10.dp.toPx()
        val w = size.width - left; val h = size.height - bottom - top
        val maxY = ChartMath.niceCeil(vis.max() * 1.05f)
        fun y(v: Float) = top + h * (1f - v / maxY)
        val slot = w / vis.size
        fun cx(i: Int) = left + slot * (i + 0.5f)

        // сітка й підписи осі Y (4 поділки)
        for (g in 0..4) {
            val v = maxY * g / 4f
            drawLine(axisColor.copy(alpha = 0.25f), Offset(left, y(v)), Offset(size.width, y(v)), 1f)
            drawLabel(measurer, fmtAxis(v), Offset(2.dp.toPx(), y(v) - 7.dp.toPx()), textColor)
        }
        // підписи осі X (не більше ~6)
        val step = maxOf(1, vis.size / 6)
        for (i in vis.indices step step) {
            if (visLabels.isNotEmpty()) drawLabel(measurer, visLabels[i], Offset(cx(i) - 8.dp.toPx(), size.height - 17.dp.toPx()), textColor)
        }
        // стовпчики
        if (showBars) vis.forEachIndexed { i, v ->
            val bw = slot * 0.7f
            val col = if (i == sel) Color(0xFFEF6C00) else barColor
            drawRoundRect(col, Offset(cx(i) - bw / 2, y(v)), Size(bw, top + h - y(v)), CornerRadius(3.dp.toPx()))
        }
        // лінія
        if (showLine) drawSeries(vis.indices.map { Offset(cx(it), y(vis[it])) }, lineColor, 3.dp.toPx(), true)
        // ковзне середнє
        if (showMovingAvg) {
            val ma = ChartMath.movingAverage(vis, 3)
            drawSeries(ma.indices.map { Offset(cx(it), y(ma[it])) }, Color(0xFF2E7D32), 2.dp.toPx(), false)
        }
        // середнє та пік
        if (showStats) ChartMath.stats(vis)?.let { st ->
            val dash = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))
            drawLine(Color(0xFF8E24AA), Offset(left, y(st.avg)), Offset(size.width, y(st.avg)), 2f, pathEffect = dash)
            drawLabel(measurer, "сер. ${fmtAxis(st.avg)}", Offset(size.width - 62.dp.toPx(), y(st.avg) - 15.dp.toPx()), Color(0xFF8E24AA))
            drawLine(Color(0xFFC62828), Offset(left, y(st.peak)), Offset(size.width, y(st.peak)), 2f, pathEffect = dash)
            drawLabel(measurer, "пік ${fmtAxis(st.peak)}", Offset(left + 4.dp.toPx(), y(st.peak) - 15.dp.toPx()), Color(0xFFC62828))
            drawCircle(Color(0xFFC62828), 5.dp.toPx(), Offset(cx(st.peakIndex), y(st.peak)))
        }
        drawLine(axisColor, Offset(left, top + h), Offset(size.width, top + h), 2f)
        // підказка
        if (sel >= 0) {
            val px = cx(sel); val py = y(vis[sel])
            drawCircle(Color(0xFFEF6C00), 6.dp.toPx(), Offset(px, py))
            val txt = (visLabels.getOrNull(sel)?.let { "$it: " } ?: "") + "${fmtAxis(vis[sel])} $unit"
            val tl = measurer.measure(txt, TextStyle(fontSize = 11.sp, color = Color.White))
            val bx = (px - tl.size.width / 2f).coerceIn(left, size.width - tl.size.width - 12.dp.toPx())
            val by = (py - tl.size.height - 14.dp.toPx()).coerceAtLeast(0f)
            drawRoundRect(Color(0xE6333333), Offset(bx - 6.dp.toPx(), by - 3.dp.toPx()),
                Size(tl.size.width + 12.dp.toPx(), tl.size.height + 6.dp.toPx()), CornerRadius(6.dp.toPx()))
            drawText(tl, topLeft = Offset(bx, by))
        }
    }
}

/** Малює ламану (за потреби — з маркерами точок). */
private fun DrawScope.drawSeries(pts: List<Offset>, color: Color, width: Float, markers: Boolean) {
    if (pts.size < 2) return
    val path = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }
    drawPath(path, color, style = Stroke(width = width))
    if (markers && pts.size <= 30) pts.forEach { drawCircle(color, width * 0.9f, it) }
}

private fun DrawScope.drawLabel(m: TextMeasurer, text: String, at: Offset, color: Color) =
    drawText(m, text, at, TextStyle(fontSize = 10.sp, color = color))

/** Формат підпису осі: без дробової частини для великих чисел. */
fun fmtAxis(v: Float) = if (v >= 100f) "%.0f".format(v) else "%.1f".format(v)

/** Кругова діаграма з кільцем, тап по сектору вибирає його (підказка з назвою й часткою). */
@Composable
fun PieChart(values: List<Float>, names: List<String>, colors: List<Color>, unit: String, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    var selected by remember { mutableIntStateOf(-1) }
    val shares = ChartMath.shares(values)
    val hole = MaterialTheme.colorScheme.surface
    val textColor = MaterialTheme.colorScheme.onSurface
    Canvas(
        modifier.height(200.dp).fillMaxWidth().pointerInput(values.size) {
            detectTapGestures { o ->
                val c = Offset(size.width / 2f, size.height / 2f)
                val r = minOf(size.width, size.height) / 2f
                selected = ChartMath.pieIndexAt(o.x - c.x, o.y - c.y, r, shares)
            }
        }
    ) {
        val d = minOf(size.width, size.height) - 16.dp.toPx()
        val tl = Offset((size.width - d) / 2f, (size.height - d) / 2f)
        var start = -90f
        shares.forEachIndexed { i, s ->
            val sweep = s * 360f
            val grow = if (i == selected) 8.dp.toPx() else 0f
            drawArc(colors[i % colors.size], start, sweep, true,
                Offset(tl.x - grow / 2, tl.y - grow / 2), Size(d + grow, d + grow))
            start += sweep
        }
        // «отвір» перетворює діаграму на кільце
        drawCircle(hole, d * 0.28f, Offset(size.width / 2f, size.height / 2f))
        val label = if (selected in values.indices)
            "${names[selected]}\n${fmtAxis(values[selected])} $unit\n${"%.0f".format(shares[selected] * 100)} %"
        else "Σ ${fmtAxis(values.sum())}\n$unit"
        val t = measurer.measure(label, TextStyle(fontSize = 11.sp, color = textColor, textAlign = androidx.compose.ui.text.style.TextAlign.Center))
        drawText(t, topLeft = Offset(size.width / 2f - t.size.width / 2f, size.height / 2f - t.size.height / 2f))
    }
}
