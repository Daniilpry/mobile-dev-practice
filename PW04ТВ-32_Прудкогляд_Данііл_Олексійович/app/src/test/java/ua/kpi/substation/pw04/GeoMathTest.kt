package ua.kpi.substation.pw04

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.kpi.substation.pw04.data.GeoPoint
import ua.kpi.substation.pw04.data.SampleData
import ua.kpi.substation.pw04.logic.GeoMath
import ua.kpi.substation.pw04.logic.MapHit
import ua.kpi.substation.pw04.logic.MapViewport

/** Тести відстані, найближчої підстанції, проєкції та влучання по маркеру (ПЗ 16). */
class GeoMathTest {
    private val kyiv = GeoPoint(50.4501, 30.5234)
    private val lviv = GeoPoint(49.8397, 24.0297)

    @Test fun haversineKyivLviv() {
        val km = GeoMath.haversine(kyiv, lviv) / 1000
        assertEquals(469.0, km, 5.0) // відомі ~469 км по прямій
    }

    @Test fun zeroDistanceToSelfAndSymmetry() {
        assertEquals(0.0, GeoMath.haversine(kyiv, kyiv), 1e-6)
        assertEquals(GeoMath.haversine(kyiv, lviv), GeoMath.haversine(lviv, kyiv), 1e-6)
    }

    @Test fun nearestSubstationFromUser() {
        // Позиція біля «Теремок» (50.38, 30.45)
        val (s, d) = GeoMath.nearest(GeoPoint(50.381, 30.451), SampleData.substations)!!
        assertEquals("ПС «Теремки»", s.name)
        assertTrue(d < 500)
    }

    @Test fun nearestOfEmptyListIsNull() {
        assertNull(GeoMath.nearest(kyiv, emptyList()))
    }

    @Test fun nearestAcceptsCustomDistanceFunction() {
        // Підставляємо власну функцію: «відстань» = різниця широт — найближча за широтою
        val r = GeoMath.nearest(GeoPoint(50.53, 0.0), SampleData.substations) { a, b -> Math.abs(a.lat - b.lat) }
        assertEquals(1, r!!.first.id)
    }

    @Test fun sortedByDistanceIsAscending() {
        val r = GeoMath.sortedByDistance(kyiv, SampleData.substations).map { it.second }
        assertEquals(r.sorted(), r)
        assertEquals(SampleData.substations.size, r.size)
    }

    @Test fun formatDistance() {
        assertEquals("850 м", GeoMath.formatDistance(850.4))
        assertTrue(GeoMath.formatDistance(12_340.0).endsWith("км"))
        assertTrue(GeoMath.formatDistance(12_340.0).startsWith("12"))
    }

    @Test fun linksConnectEveryStationAndHaveNoDuplicates() {
        val links = GeoMath.links(SampleData.substations)
        assertEquals(links.size, links.toSet().size)
        val linked = links.flatMap { listOf(it.first, it.second) }.toSet()
        assertEquals(SampleData.substations.map { it.id }.toSet(), linked)
    }

    @Test fun viewportCenterProjectsToCanvasCenter() {
        val vp = MapViewport(50.45, 30.52, 0.2, 0.3)
        val (x, y) = vp.project(50.45, 30.52, 400f, 300f)
        assertEquals(200f, x, 0.01f); assertEquals(150f, y, 0.01f)
    }

    @Test fun northIsUpAndEastIsRight() {
        val vp = MapViewport(50.45, 30.52, 0.2, 0.3)
        val (cx, cy) = vp.project(50.45, 30.52, 400f, 300f)
        val (nx, ny) = vp.project(50.50, 30.52, 400f, 300f)
        val (ex, _) = vp.project(50.45, 30.60, 400f, 300f)
        assertTrue(ny < cy); assertEquals(cx, nx, 0.01f); assertTrue(ex > cx)
    }

    @Test fun fitViewportContainsAllPointsInsideCanvas() {
        val pts = SampleData.substations.map { it.point } + kyiv
        val vp = MapViewport.fit(pts)
        pts.forEach { p ->
            val (x, y) = vp.project(p.lat, p.lon, 400f, 300f)
            assertTrue("x=$x", x in 0f..400f); assertTrue("y=$y", y in 0f..300f)
        }
    }

    @Test fun focusViewportIsSmallerAroundPoint() {
        val base = MapViewport.fit(SampleData.substations.map { it.point })
        val f = MapViewport.focus(kyiv, base)
        assertTrue(f.spanLat < base.spanLat); assertEquals(kyiv.lat, f.centerLat, 1e-9)
    }

    @Test fun hitTestPicksClosestMarkerWithinRadius() {
        val m = listOf(Triple(1, 100f, 100f), Triple(2, 120f, 100f))
        assertEquals(2, MapHit.nearest(m, 115f, 100f, 30f))
        assertNull(MapHit.nearest(m, 300f, 300f, 30f))
    }
}
