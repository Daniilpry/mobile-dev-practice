package ua.kpi.substation.pw06.logic

import java.time.LocalDateTime
import kotlin.math.abs
import kotlin.math.sqrt

/** Стан обладнання підстанції за результатами одного вимірювання. */
enum class Status(val title: String) {
    NORMAL("Норма"), WARNING("Попередження"), ALARM("Аварія");

    companion object {
        /** Пороги температури масла трансформатора, °C (ті самі, що й у PW4). */
        const val TEMP_WARNING = 75.0
        const val TEMP_ALARM = 90.0

        /** Допустиме відхилення напруги від номінальної: 5 % — попередження, 10 % — аварія. */
        const val DEV_WARNING = 0.05
        const val DEV_ALARM = 0.10

        /** Визначає стан за температурою та відхиленням напруги від номіналу [nominalKv]. */
        fun of(tempC: Double, voltageKv: Double, nominalKv: Int): Status {
            val dev = if (nominalKv > 0) abs(voltageKv - nominalKv) / nominalKv else 0.0
            return when {
                tempC >= TEMP_ALARM || dev >= DEV_ALARM -> ALARM
                tempC >= TEMP_WARNING || dev >= DEV_WARNING -> WARNING
                else -> NORMAL
            }
        }
    }
}

/** Підстанція довідника: назва та клас номінальної напруги, кВ. */
data class Station(val name: String, val voltageClass: Int)

/** Довідник підстанцій варіанту 17 (умовні об'єкти енергосистеми Київщини). */
object StationCatalog {
    val all = listOf(
        Station("ПС «Північна»", 330),
        Station("ПС «Дарниця»", 110),
        Station("ПС «Печерська»", 110),
        Station("ПС «Оболонь»", 110),
        Station("ПС «Троєщина»", 35),
        Station("ПС «Біличі»", 35),
        Station("ПС «Лісова»", 10),
        Station("ПС «Харківська»", 10),
    )

    fun byName(name: String): Station? = all.firstOrNull { it.name == name }
    val voltageClasses: List<Int> get() = all.map { it.voltageClass }.distinct().sortedDescending()
}

/** Одне вимірювання телеметрії підстанції — рядок CSV / елемент JSON-масиву. */
data class Measurement(
    val id: Long,
    val time: LocalDateTime,
    val station: String,
    val voltageClass: Int,
    val voltageKv: Double,
    val currentA: Double,
    val tempC: Double,
    val loadMw: Double,
) {
    /** Стан обчислюється, а не зберігається, щоб він завжди відповідав даним. */
    val status: Status get() = Status.of(tempC, voltageKv, voltageClass)

    /** Повна потужність S = √3·U·I, МВ·А (U у кВ, I в А). */
    val apparentMva: Double get() = sqrt(3.0) * voltageKv * currentA / 1000.0
}
