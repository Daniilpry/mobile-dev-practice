package ua.kpi.substation.pw05.logic

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

/** Тривимірний вектор показань датчика (акселерометр, гіроскоп). */
data class Vec3(val x: Float = 0f, val y: Float = 0f, val z: Float = 0f) {
    companion object { val ZERO = Vec3() }
}

/** Математика користувацьких компонентів (ПЗ 20): шкала приладів, нахил, вібрація. */
object GaugeMath {
    const val G = 9.81f

    /** Частка значення в діапазоні, обмежена 0..1. */
    fun fraction(v: Float, min: Float, max: Float): Float =
        if (max <= min) 0f else ((v - min) / (max - min)).coerceIn(0f, 1f)

    /** Кут стрілки (градуси, система Compose: 0° = 3 год, за годинниковою): дуга 270° з початком 135°. */
    fun angle(fraction: Float, startDeg: Float = 135f, sweepDeg: Float = 270f): Float =
        startDeg + sweepDeg * fraction.coerceIn(0f, 1f)

    /** Нахил пристрою (крен, тангаж) у градусах за вектором прискорення. */
    fun tiltDegrees(a: Vec3): Pair<Float, Float> {
        val roll = Math.toDegrees(atan2(a.x.toDouble(), sqrt((a.y * a.y + a.z * a.z).toDouble()))).toFloat()
        val pitch = Math.toDegrees(atan2(a.y.toDouble(), sqrt((a.x * a.x + a.z * a.z).toDouble()))).toFloat()
        return roll to pitch
    }

    /** Нормалізоване зміщення «бульбашки» рівня (-1..1 по осях); бульбашка йде проти нахилу. */
    fun bubbleOffset(a: Vec3): Pair<Float, Float> =
        (-a.x / G).coerceIn(-1f, 1f) to (a.y / G).coerceIn(-1f, 1f)

    /** Динамічна складова прискорення (вібрація) = | |a| − g |. */
    fun vibration(a: Vec3): Float = abs(sqrt(a.x * a.x + a.y * a.y + a.z * a.z) - G)

    /** Рівень масла, % (симуляція): теплове розширення — рівень росте разом з температурою. */
    fun oilLevelPercent(oilTempC: Float): Float = (70f + (oilTempC - 60f) * 0.3f).coerceIn(0f, 100f)

}
