package ua.kpi.substation.pw05

import org.junit.Assert.*
import org.junit.Test
import ua.kpi.substation.pw05.logic.*

/** Тести агрегації та нормалізації даних графіків (ПЗ 19) і математики компонентів (ПЗ 20). */
class ChartMathTest {
    @Test fun normalizeRange() {
        assertEquals(listOf(0f, 0.5f, 1f), ChartMath.normalize(listOf(10f, 20f, 30f)))
        assertEquals(listOf(0f, 1f, 1f), ChartMath.normalize(listOf(0f, 50f, 200f), 0f, 50f))
        assertEquals(listOf(0.5f, 0.5f), ChartMath.normalize(listOf(7f, 7f)))
        assertTrue(ChartMath.normalize(emptyList()).isEmpty())
    }

    @Test fun niceCeil() {
        assertEquals(100f, ChartMath.niceCeil(87f), 1e-3f)
        assertEquals(120f, ChartMath.niceCeil(101f), 1e-3f)
        assertEquals(60f, ChartMath.niceCeil(59.9f), 1e-3f)
        assertEquals(4f, ChartMath.niceCeil(3.2f), 1e-3f)
        assertEquals(1f, ChartMath.niceCeil(0f), 1e-3f)
    }

    @Test fun movingAverage() {
        val r = ChartMath.movingAverage(listOf(2f, 4f, 6f, 8f), 2)
        assertEquals(listOf(2f, 3f, 5f, 7f), r)
    }

    @Test fun stats() {
        val s = ChartMath.stats(listOf(1f, 5f, 3f))!!
        assertEquals(3f, s.avg, 1e-6f); assertEquals(5f, s.peak, 1e-6f)
        assertEquals(1, s.peakIndex); assertEquals(1f, s.min, 1e-6f); assertEquals(9f, s.sum, 1e-6f)
        assertNull(ChartMath.stats(emptyList()))
    }

    @Test fun sharesSumToOne() {
        val s = ChartMath.shares(listOf(1f, 1f, 2f))
        assertEquals(1f, s.sum(), 1e-6f); assertEquals(0.5f, s[2], 1e-6f)
        assertEquals(listOf(0f, 0f), ChartMath.shares(listOf(0f, 0f)))
    }

    @Test fun aggregate() {
        assertEquals(listOf(1.5f, 3.5f, 5f), ChartMath.aggregate(listOf(1f, 2f, 3f, 4f, 5f), 2))
        assertEquals(listOf(1f, 2f), ChartMath.aggregate(listOf(1f, 2f), 1))
    }

    @Test fun visibleRange() {
        assertEquals(0..23, ChartMath.visibleRange(24, 1f, 0.5f))
        assertEquals(0..11, ChartMath.visibleRange(24, 2f, 0f))
        assertEquals(12..23, ChartMath.visibleRange(24, 2f, 1f))
        assertEquals(0..1, ChartMath.visibleRange(24, 100f, 0f)) // мінімум 2 точки
    }

    @Test fun nearestIndex() {
        assertEquals(0, ChartMath.nearestIndex(-5f, 100f, 4))
        assertEquals(1, ChartMath.nearestIndex(30f, 100f, 4))
        assertEquals(3, ChartMath.nearestIndex(500f, 100f, 4))
        assertEquals(-1, ChartMath.nearestIndex(10f, 100f, 0))
    }

    @Test fun pieHitTest() {
        val sh = listOf(0.5f, 0.25f, 0.25f)
        assertEquals(0, ChartMath.pieIndexAt(10f, 0f, 50f, sh))   // праворуч від центру — перший сектор
        assertEquals(1, ChartMath.pieIndexAt(0f, 10f, 50f, sh))   // знизу — другий
        assertEquals(2, ChartMath.pieIndexAt(-10f, 0f, 50f, sh))  // ліворуч — третій
        assertEquals(-1, ChartMath.pieIndexAt(100f, 0f, 50f, sh)) // поза колом
    }

    @Test fun energyDataLive() {
        val base = EnergyData.hourly()
        assertEquals(24, base.size)
        assertTrue(base.all { it in 30f..130f })
        assertEquals(77f, EnergyData.withLive(base, 77f).last(), 0f)
        assertEquals(base, EnergyData.withLive(base, null))
        val f = EnergyData.feeders(100f, 3)
        assertEquals(100f, f.sum(), 1e-3f)
        assertEquals(EnergyData.feeders.size, f.size)
    }

    @Test fun gaugeMath() {
        assertEquals(0.5f, GaugeMath.fraction(50f, 0f, 100f), 1e-6f)
        assertEquals(1f, GaugeMath.fraction(500f, 0f, 100f), 1e-6f)
        assertEquals(0f, GaugeMath.fraction(5f, 10f, 10f), 1e-6f)
        assertEquals(135f, GaugeMath.angle(0f), 1e-6f)
        assertEquals(270f, GaugeMath.angle(0.5f), 1e-6f)
        assertEquals(405f, GaugeMath.angle(2f), 1e-6f)
    }

    @Test fun tiltAndVibration() {
        val flat = Vec3(0f, 0f, GaugeMath.G)
        val (r, p) = GaugeMath.tiltDegrees(flat)
        assertEquals(0f, r, 1e-3f); assertEquals(0f, p, 1e-3f)
        assertEquals(0f, GaugeMath.vibration(flat), 1e-3f)
        val (r2, _) = GaugeMath.tiltDegrees(Vec3(GaugeMath.G, 0f, 0.0001f))
        assertEquals(90f, r2, 0.1f)
        assertEquals(6.19f, GaugeMath.vibration(Vec3(0f, 0f, 16f)), 0.01f)
        val (bx, by) = GaugeMath.bubbleOffset(Vec3(20f, -20f, 0f))
        assertEquals(-1f, bx, 0f); assertEquals(-1f, by, 0f)
        assertTrue(GaugeMath.oilLevelPercent(90f) > GaugeMath.oilLevelPercent(40f))
    }
}
