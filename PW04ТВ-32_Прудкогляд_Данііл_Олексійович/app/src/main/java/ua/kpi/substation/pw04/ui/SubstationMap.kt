package ua.kpi.substation.pw04.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import ua.kpi.substation.pw04.data.GeoPoint
import ua.kpi.substation.pw04.data.Substation
import ua.kpi.substation.pw04.logic.GeoMath
import ua.kpi.substation.pw04.logic.MapHit
import ua.kpi.substation.pw04.logic.MapViewport

/**
 * Схематична мапа на Canvas (без Google Maps SDK та API-ключа): сітка, лінії електропередачі,
 * кольорові маркери підстанцій і позиція користувача. Вибір підстанції плавно «наближає» мапу.
 */
@Composable
fun SubstationMap(
    stations: List<Substation>,
    selectedId: Int?,
    user: GeoPoint?,
    onMarkerClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val measurer = rememberTextMeasurer()
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val bg = MaterialTheme.colorScheme.surfaceVariant
    val textColor = MaterialTheme.colorScheme.onSurface
    val userColor = Color(0xFF1E88E5)

    // Базовий вигляд — усі об'єкти (та користувач); при виборі — наближення до маркера.
    val base = remember(stations, user) { MapViewport.fit(stations.map { it.point } + listOfNotNull(user)) }
    val selected = stations.firstOrNull { it.id == selectedId }
    val target = if (selected != null) MapViewport.focus(selected.point, base) else base
    val spec = tween<Float>(450)
    val cLat by animateFloatAsState(target.centerLat.toFloat(), spec, label = "lat")
    val cLon by animateFloatAsState(target.centerLon.toFloat(), spec, label = "lon")
    val sLat by animateFloatAsState(target.spanLat.toFloat(), spec, label = "slat")
    val sLon by animateFloatAsState(target.spanLon.toFloat(), spec, label = "slon")
    val vp = MapViewport(cLat.toDouble(), cLon.toDouble(), sLat.toDouble(), sLon.toDouble())
    val vpState = rememberUpdatedState(vp)
    val stationsState = rememberUpdatedState(stations)
    val clickState = rememberUpdatedState(onMarkerClick)
    val links = remember(stations) { GeoMath.links(stations) }

    Canvas(
        modifier.fillMaxSize().pointerInput(Unit) {
            // Тап по маркеру: переводимо координати об'єктів у пікселі та шукаємо найближчий.
            detectTapGestures { tap ->
                val w = size.width.toFloat(); val h = size.height.toFloat()
                val markers = stationsState.value.map { s ->
                    val (x, y) = vpState.value.project(s.lat, s.lon, w, h)
                    Triple(s.id, x, y)
                }
                MapHit.nearest(markers, tap.x, tap.y, 36f)?.let { clickState.value(it) }
            }
        }
    ) {
        val w = size.width; val h = size.height
        drawRect(bg)
        // Сітка (схематична основа мапи)
        for (i in 1..5) drawLine(gridColor, Offset(w * i / 6, 0f), Offset(w * i / 6, h), 1f)
        for (i in 1..3) drawLine(gridColor, Offset(0f, h * i / 4), Offset(w, h * i / 4), 1f)

        fun pos(s: Substation): Offset { val (x, y) = vp.project(s.lat, s.lon, w, h); return Offset(x, y) }
        val byId = stations.associateBy { it.id }
        // Лінії електропередачі
        links.forEach { (a, b) ->
            val sa = byId[a] ?: return@forEach; val sb = byId[b] ?: return@forEach
            drawLine(Color(0xFF90A4AE), pos(sa), pos(sb), 3f)
        }
        // Маркери підстанцій
        stations.forEach { s ->
            val p = pos(s)
            val isSel = s.id == selectedId
            val r = if (isSel) 17f else 11f
            if (isSel) drawCircle(stateColor(s.state).copy(alpha = 0.25f), r * 2f, p)
            drawCircle(Color.White, r + 3f, p)
            drawCircle(stateColor(s.state), r, p)
            if (isSel) drawCircle(Color.Black, r + 3f, p, style = Stroke(3f))
            val label = measurer.measure(s.name.replace("ПС ", "").trim('«', '»'), TextStyle(fontSize = 11.sp, color = textColor))
            drawText(label, topLeft = Offset(p.x - label.size.width / 2f, p.y + r + 5f))
        }
        // Позиція користувача
        user?.let {
            val (ux, uy) = vp.project(it.lat, it.lon, w, h)
            drawCircle(userColor.copy(alpha = 0.22f), 34f, Offset(ux, uy))
            drawCircle(Color.White, 15f, Offset(ux, uy))
            drawCircle(userColor, 11f, Offset(ux, uy))
            val label = measurer.measure("Ви", TextStyle(fontSize = 11.sp, color = userColor))
            drawText(label, topLeft = Offset(ux - label.size.width / 2f, uy - 50f))
        }
    }
}
