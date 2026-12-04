package ua.kpi.substation.pw02.logic

import kotlin.math.sqrt

/**
 * Модель (Model) — підстанція з номінальними параметрами.
 * Це чиста Kotlin-модель без залежностей від Android, тому її легко тестувати.
 *
 * @property nominalKv номінальна напруга, кВ
 * @property ratedMva номінальна потужність трансформатора, МВА
 */
data class Station(val id: String, val name: String, val nominalKv: Double, val ratedMva: Double) {
    /** Номінальний струм: I = S / (√3 · U), А. */
    val nominalCurrentA: Double get() = ratedMva * 1000.0 / (sqrt(3.0) * nominalKv)
}

/** Довідник підстанцій застосунку (також заноситься у таблицю `stations` бази Room). */
object Stations {
    val all: List<Station> = listOf(
        Station("north", "ПС-110/10 «Північна»", 110.0, 25.0),
        Station("east", "ПС-35/10 «Східна»", 35.0, 10.0),
        Station("center", "ПС-330/110 «Центральна»", 330.0, 250.0)
    )

    /** Повертає підстанцію за id; для невідомого/порожнього id — першу зі списку (безпечне значення за замовчуванням). */
    fun byId(id: String?): Station = all.firstOrNull { it.id == id } ?: all.first()
}
