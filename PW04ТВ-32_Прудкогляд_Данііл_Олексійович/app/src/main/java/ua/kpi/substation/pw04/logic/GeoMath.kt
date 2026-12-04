package ua.kpi.substation.pw04.logic

import ua.kpi.substation.pw04.data.GeoPoint
import ua.kpi.substation.pw04.data.Substation
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Тип функції відстані (метри) між двома точками — щоб підміняти реалізацію (Haversine / Location). */
typealias DistanceFn = (GeoPoint, GeoPoint) -> Double

/** Геодезичні обчислення та проєкція для схематичної мапи (ПЗ 16). */
object GeoMath {
    private const val EARTH_RADIUS_M = 6_371_000.0

    /** Відстань по великому колу (формула гаверсинуса), метри. Еквівалент Location.distanceBetween. */
    fun haversine(a: GeoPoint, b: GeoPoint): Double {
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLon = Math.toRadians(b.lon - a.lon)
        val h = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * EARTH_RADIUS_M * atan2(sqrt(h), sqrt(1 - h))
    }

    /** Найближча підстанція до користувача та відстань до неї (null, якщо список порожній). */
    fun nearest(user: GeoPoint, list: List<Substation>, dist: DistanceFn = ::haversine): Pair<Substation, Double>? =
        list.map { it to dist(user, it.point) }.minByOrNull { it.second }

    /** Список «підстанція → відстань», відсортований від найближчої. */
    fun sortedByDistance(user: GeoPoint, list: List<Substation>, dist: DistanceFn = ::haversine): List<Pair<Substation, Double>> =
        list.map { it to dist(user, it.point) }.sortedBy { it.second }

    /** Форматування відстані: до 1 км — метри, далі — кілометри з комою. */
    fun formatDistance(meters: Double): String =
        if (meters < 1000) "${meters.toInt()} м" else String.format(java.util.Locale("uk"), "%.1f км", meters / 1000)

    /**
     * Лінії електропередачі для схеми: кожна підстанція з’єднується з найближчою,
     * що має таку ж або вищу напругу (найвищі з’єднуються між собою ланцюжком).
     */
    fun links(list: List<Substation>, dist: DistanceFn = ::haversine): List<Pair<Int, Int>> {
        if (list.size < 2) return emptyList()
        val result = linkedSetOf<Pair<Int, Int>>()
        for (s in list) {
            val parent = list.filter { it.id != s.id && it.voltageKv >= s.voltageKv &&
                (it.voltageKv > s.voltageKv || it.id < s.id) }
                .minByOrNull { dist(s.point, it.point) }
            if (parent != null) result += (min(s.id, parent.id) to maxOf(s.id, parent.id))
        }
        return result.toList()
    }
}

/**
 * Область перегляду мапи: центр та розмір у градусах. Проєкція рівнопроміжна з поправкою
 * довготи на cos(широти), щоб схема не була розтягнутою.
 */
data class MapViewport(val centerLat: Double, val centerLon: Double, val spanLat: Double, val spanLon: Double) {

    /** Перетворює координати в піксельні (x, y) полотна розміром w×h. */
    fun project(lat: Double, lon: Double, w: Float, h: Float): Pair<Float, Float> {
        val k = cos(Math.toRadians(centerLat))
        val scale = min(w / (spanLon * k), h / spanLat).toFloat()
        val x = w / 2f + ((lon - centerLon) * k).toFloat() * scale
        val y = h / 2f - (lat - centerLat).toFloat() * scale
        return x to y
    }

    companion object {
        /** Область, що вміщує всі точки з полями (padding — частка від розміру). */
        fun fit(points: List<GeoPoint>, padding: Double = 0.2, minSpan: Double = 0.02): MapViewport {
            if (points.isEmpty()) return MapViewport(50.45, 30.52, 0.2, 0.3)
            val minLat = points.minOf { it.lat }; val maxLat = points.maxOf { it.lat }
            val minLon = points.minOf { it.lon }; val maxLon = points.maxOf { it.lon }
            return MapViewport(
                (minLat + maxLat) / 2, (minLon + maxLon) / 2,
                maxOf((maxLat - minLat) * (1 + 2 * padding), minSpan),
                maxOf((maxLon - minLon) * (1 + 2 * padding), minSpan)
            )
        }

        /** Область-«наближення» навколо однієї точки. */
        fun focus(p: GeoPoint, base: MapViewport, zoom: Double = 0.4) =
            MapViewport(p.lat, p.lon, base.spanLat * zoom, base.spanLon * zoom)
    }
}

/** Визначення маркера, по якому влучив дотик. */
object MapHit {
    /** Повертає id найближчого маркера в межах radius пікселів (або null). */
    fun nearest(markers: List<Triple<Int, Float, Float>>, x: Float, y: Float, radius: Float): Int? =
        markers.map { (id, mx, my) -> id to ((mx - x) * (mx - x) + (my - y) * (my - y)) }
            .filter { it.second <= radius * radius }
            .minByOrNull { it.second }?.first
}
