package ua.kpi.substation.rgr.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ua.kpi.substation.rgr.domain.DeviceId
import ua.kpi.substation.rgr.domain.DeviceType
import ua.kpi.substation.rgr.domain.SwitchgearState
import ua.kpi.substation.rgr.domain.Telemetry
import ua.kpi.substation.rgr.ui.ControlUiState
import ua.kpi.substation.rgr.ui.components.SectionCard
import ua.kpi.substation.rgr.ui.theme.StatusColors
import kotlin.math.hypot

/** Завдання 2: мнемосхема та дистанційне керування комутаційними апаратами з блокуваннями. */
@Composable
fun ControlScreen(state: ControlUiState, onDevice: (DeviceId) -> Unit, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val sw = state.switchgear
    LazyColumn(Modifier.fillMaxSize().testTag("control"), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            SectionCard("Мнемосхема ПС 110/10 кВ") {
                if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (sw != null) SingleLineDiagram(sw, state.telemetry, onDevice)
                Text("Червоний — увімкнено / під напругою, зелений — вимкнено / знеструмлено. Торкніться апарата для команди.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (sw != null) items(DeviceId.entries) { d ->
            val closed = sw.isClosed(d)
            val perm = state.permissions[d]
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (perm?.allowed == true) Icons.Filled.CheckCircle else Icons.Filled.Block, null,
                    tint = if (perm?.allowed == true) StatusColors.normal else StatusColors.off)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(d.title, style = MaterialTheme.typography.bodyMedium)
                    Text(if (closed) "увімкнено" else "вимкнено", style = MaterialTheme.typography.labelMedium,
                        color = if (closed) StatusColors.energized else StatusColors.deenergized)
                    if (perm != null && !perm.allowed)
                        Text(perm.reason, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedButton(onClick = { onDevice(d) }, enabled = !state.busy, modifier = Modifier.testTag("btn_${d.label}")) {
                    Text(if (closed) "Вимкнути" else "Увімкнути")
                }
            }
        }
    }

    state.pending?.let { p ->
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Підтвердження команди") },
            text = {
                Column {
                    Text("${p.device.title}: ${if (p.close) "УВІМКНУТИ" else "ВИМКНУТИ"}?")
                    Spacer(Modifier.height(8.dp))
                    Text(if (p.interlock.allowed) "Перевірка блокувань: дозволено" else "Блокування: ${p.interlock.reason}",
                        color = if (p.interlock.allowed) StatusColors.normal else StatusColors.alarm)
                }
            },
            confirmButton = { Button(onClick = onConfirm, enabled = p.interlock.allowed, modifier = Modifier.testTag("confirm")) { Text("Виконати") } },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Скасувати") } }
        )
    }
}

/** Координати апаратів на схемі у частках ширини/висоти полотна. */
private val devicePos: Map<DeviceId, Offset> = mapOf(
    DeviceId.QS1 to Offset(0.27f, 0.14f), DeviceId.Q1 to Offset(0.27f, 0.25f), DeviceId.QE1 to Offset(0.12f, 0.31f), DeviceId.Q3 to Offset(0.27f, 0.58f),
    DeviceId.QS2 to Offset(0.73f, 0.14f), DeviceId.Q2 to Offset(0.73f, 0.25f), DeviceId.QE2 to Offset(0.88f, 0.31f), DeviceId.Q4 to Offset(0.73f, 0.58f),
    DeviceId.QB to Offset(0.50f, 0.69f),
    DeviceId.QF1 to Offset(0.13f, 0.82f), DeviceId.QF2 to Offset(0.37f, 0.82f), DeviceId.QF3 to Offset(0.63f, 0.82f), DeviceId.QF4 to Offset(0.87f, 0.82f)
)

@Composable
private fun SingleLineDiagram(sw: SwitchgearState, tel: Telemetry?, onDevice: (DeviceId) -> Unit) {
    val line = listOf((tel?.line1Kv ?: 0.0) > 1, (tel?.line2Kv ?: 0.0) > 1)
    val busOn = listOf(tel?.section(1)?.energized == true, tel?.section(2)?.energized == true)
    Canvas(
        Modifier.fillMaxWidth().height(430.dp)
            .semantics { contentDescription = "Однолінійна схема підстанції" }
            .pointerInput(sw) {
                detectTapGestures { p ->
                    val hit = devicePos.minByOrNull { (_, o) -> hypot(o.x * size.width - p.x, o.y * size.height - p.y) }
                    if (hit != null && hypot(hit.value.x * size.width - p.x, hit.value.y * size.height - p.y) < 34.dp.toPx()) onDevice(hit.key)
                }
            }
    ) {
        val w = size.width; val h = size.height
        fun at(x: Float, y: Float) = Offset(x * w, y * h)
        fun col(on: Boolean) = if (on) StatusColors.energized else StatusColors.deenergized
        val paint = android.graphics.Paint().apply { textSize = 30f; isAntiAlias = true; color = android.graphics.Color.DKGRAY }

        for (c in 0..1) {
            val x = if (c == 0) 0.27f else 0.73f
            val qs = if (c == 0) DeviceId.QS1 else DeviceId.QS2
            val q = if (c == 0) DeviceId.Q1 else DeviceId.Q2
            val qe = if (c == 0) DeviceId.QE1 else DeviceId.QE2
            val qLv = if (c == 0) DeviceId.Q3 else DeviceId.Q4
            val e1 = line[c]
            val e2 = e1 && sw.isClosed(qs)
            val e3 = e2 && sw.isClosed(q) && !sw.isClosed(qe)
            drawContext.canvas.nativeCanvas.drawText("W${c + 1} 110 кВ", x * w - 60f, 0.035f * h, paint)
            drawLine(col(e1), at(x, 0.05f), at(x, 0.12f), 5f)
            drawLine(col(e2), at(x, 0.16f), at(x, 0.23f), 5f)
            drawLine(col(e3), at(x, 0.27f), at(x, 0.38f), 5f)
            // заземлювач на відгалуженні
            drawLine(col(e3), at(x, 0.31f), at(if (c == 0) 0.15f else 0.85f, 0.31f), 3f)
            val gx = if (c == 0) 0.08f else 0.92f
            drawLine(Color.DarkGray, at(gx, 0.29f), at(gx, 0.33f), 4f)
            // трансформатор: два кола
            drawCircle(col(e3), radius = 0.045f * h, center = at(x, 0.42f), style = Stroke(5f))
            drawCircle(col(e3), radius = 0.045f * h, center = at(x, 0.48f), style = Stroke(5f))
            drawContext.canvas.nativeCanvas.drawText("Т${c + 1}", (x + if (c == 0) -0.17f else 0.08f) * w, 0.46f * h, paint)
            drawLine(col(e3), at(x, 0.525f), at(x, 0.56f), 5f)
            drawLine(col(busOn[c] && sw.isClosed(qLv) || (e3 && sw.isClosed(qLv))), at(x, 0.60f), at(x, 0.69f), 5f)
            drawDevice(qs, at(x, 0.14f), sw.isClosed(qs))
            drawDevice(q, at(x, 0.25f), sw.isClosed(q))
            drawDevice(qe, at(if (c == 0) 0.12f else 0.88f, 0.31f), sw.isClosed(qe))
            drawDevice(qLv, at(x, 0.58f), sw.isClosed(qLv))
            listOf(qs, q, qe, qLv).forEach { d ->
                val p = devicePos.getValue(d)
                drawContext.canvas.nativeCanvas.drawText(d.label, p.x * w + (if (d == DeviceId.QE2) -95f else 22f), p.y * h + (if (d.type == DeviceType.EARTHING) -30f else 10f), paint)
            }
        }
        // шини 10 кВ і секційний вимикач
        drawLine(col(busOn[0]), at(0.04f, 0.69f), at(0.47f, 0.69f), 9f)
        drawLine(col(busOn[1]), at(0.53f, 0.69f), at(0.96f, 0.69f), 9f)
        drawContext.canvas.nativeCanvas.drawText("С1 10 кВ", 0.04f * w, 0.665f * h, paint)
        drawContext.canvas.nativeCanvas.drawText("С2 10 кВ", 0.78f * w, 0.665f * h, paint)
        drawDevice(DeviceId.QB, at(0.5f, 0.69f), sw.isClosed(DeviceId.QB))
        drawContext.canvas.nativeCanvas.drawText("QB", 0.47f * w, 0.75f * h, paint)
        // фідери
        listOf(DeviceId.QF1, DeviceId.QF2, DeviceId.QF3, DeviceId.QF4).forEachIndexed { i, d ->
            val p = devicePos.getValue(d)
            val bus = busOn[if (i < 2) 0 else 1]
            drawLine(col(bus), at(p.x, 0.69f), at(p.x, 0.80f), 4f)
            drawLine(col(bus && sw.isClosed(d)), at(p.x, 0.84f), at(p.x, 0.93f), 4f)
            drawDevice(d, at(p.x, p.y), sw.isClosed(d))
            drawContext.canvas.nativeCanvas.drawText(d.label, p.x * w - 26f, 0.975f * h, paint)
        }
    }
}

/** Умовні позначення: вимикач — квадрат, роз'єднувач — ніж, заземлювач — ніж із «землею». */
private fun DrawScope.drawDevice(d: DeviceId, c: Offset, closed: Boolean) {
    val color = if (closed) StatusColors.energized else StatusColors.deenergized
    val s = 26f
    when (d.type) {
        DeviceType.BREAKER -> {
            if (closed) drawRect(color, Offset(c.x - s, c.y - s), Size(2 * s, 2 * s))
            else drawRect(color, Offset(c.x - s, c.y - s), Size(2 * s, 2 * s), style = Stroke(5f))
        }
        DeviceType.DISCONNECTOR, DeviceType.EARTHING -> {
            drawCircle(color, 6f, Offset(c.x, c.y + s))
            if (closed) drawLine(color, Offset(c.x, c.y + s), Offset(c.x, c.y - s), 6f)
            else drawLine(color, Offset(c.x, c.y + s), Offset(c.x + s * 1.1f, c.y - s * 0.7f), 6f)
        }
    }
}
