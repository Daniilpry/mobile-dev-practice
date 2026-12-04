package ua.kpi.substation.rgr.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ua.kpi.substation.rgr.ui.theme.StatusColors

@Composable
fun SectionCard(title: String, modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}, content: @Composable () -> Unit) {
    Card(modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(2.dp)) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                trailing()
            }
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
fun StatusDot(color: Color, size: Dp = 10.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(color))
}

/** Плитка показника: назва, значення з одиницею та кольоровий індикатор стану. */
@Composable
fun MetricTile(label: String, value: String, unit: String, color: Color = StatusColors.normal, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(10.dp)
        .semantics { contentDescription = "$label $value $unit" }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusDot(color, 8.dp)
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(3.dp))
            Text(unit, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(bottom = 3.dp))
        }
    }
}

/** Горизонтальний індикатор завантаження з анімацією та позначкою допустимого рівня. */
@Composable
fun LoadBar(percent: Double, limitPercent: Double, color: Color, modifier: Modifier = Modifier) {
    val animated by animateFloatAsState((percent / 130.0).coerceIn(0.0, 1.0).toFloat(), tween(600), label = "load")
    val track = MaterialTheme.colorScheme.surfaceVariant
    Canvas(modifier.fillMaxWidth().height(14.dp)) {
        drawRoundRect(track, cornerRadius = androidx.compose.ui.geometry.CornerRadius(7f, 7f))
        drawRoundRect(color, size = size.copy(width = size.width * animated), cornerRadius = androidx.compose.ui.geometry.CornerRadius(7f, 7f))
        val x = size.width * (limitPercent / 130.0).toFloat()
        drawLine(Color.Black, Offset(x, 0f), Offset(x, size.height), strokeWidth = 3f)
    }
}

data class ChartSeries(val name: String, val color: Color, val values: List<Float>)

/**
 * Лінійний графік на Canvas: кілька рядів, автоматичний масштаб, сітка, підписи осей,
 * необов'язкові горизонтальні лінії уставок.
 */
@Composable
fun LineChart(
    series: List<ChartSeries>,
    modifier: Modifier = Modifier,
    xLabels: List<String> = emptyList(),
    limits: List<Pair<Float, Color>> = emptyList(),
    yMin: Float? = null,
    yMax: Float? = null,
    unit: String = ""
) {
    val all = series.flatMap { it.values } + limits.map { it.first }
    if (all.isEmpty()) {
        Box(modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) { Text("Немає даних") }
        return
    }
    val lo = yMin ?: (all.min() - (all.max() - all.min()) * 0.1f)
    val hiRaw = yMax ?: (all.max() + (all.max() - all.min()) * 0.1f)
    val hi = if (hiRaw - lo < 1e-3f) lo + 1f else hiRaw
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val textColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.9f)
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(180.dp).semantics { contentDescription = "Графік ${series.joinToString { it.name }}" }) {
            val left = 44f; val bottom = size.height - 22f; val right = size.width - 6f; val top = 6f
            val paint = android.graphics.Paint().apply { color = android.graphics.Color.argb(230, 90, 90, 90); textSize = 24f; isAntiAlias = true }
            for (i in 0..4) {
                val y = top + (bottom - top) * i / 4
                drawLine(gridColor, Offset(left, y), Offset(right, y), strokeWidth = 1f)
                val v = hi - (hi - lo) * i / 4
                drawContext.canvas.nativeCanvas.drawText(String.format(java.util.Locale.US, "%.1f", v), 0f, y + 8f, paint)
            }
            limits.forEach { (v, c) ->
                val y = bottom - (v - lo) / (hi - lo) * (bottom - top)
                drawLine(c, Offset(left, y), Offset(right, y), strokeWidth = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
            }
            series.forEach { s ->
                if (s.values.size < 2) return@forEach
                val path = Path()
                s.values.forEachIndexed { i, v ->
                    val x = left + (right - left) * i / (s.values.size - 1)
                    val y = bottom - (v.coerceIn(lo, hi) - lo) / (hi - lo) * (bottom - top)
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, s.color, style = Stroke(width = 4f))
            }
            if (xLabels.isNotEmpty()) {
                val n = xLabels.size
                xLabels.forEachIndexed { i, l ->
                    val x = left + (right - left) * i / (n - 1).coerceAtLeast(1)
                    drawContext.canvas.nativeCanvas.drawText(l, (x - 26f).coerceAtLeast(left - 10f).coerceAtMost(right - 60f), size.height - 2f, paint)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            series.forEach { s ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(s.color, 8.dp); Spacer(Modifier.width(4.dp))
                    Text(s.name, style = MaterialTheme.typography.labelSmall, color = textColor)
                }
            }
            if (unit.isNotEmpty()) Text(unit, style = MaterialTheme.typography.labelSmall, color = textColor)
        }
    }
}
