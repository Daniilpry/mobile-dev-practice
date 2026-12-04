package ua.kpi.substation.pw06

import ua.kpi.substation.pw06.logic.Measurement
import java.time.LocalDateTime

/** Спільні тестові дані: фіксований час, щоб тести були детермінованими. */
object TestData {
    val t0: LocalDateTime = LocalDateTime.of(2025, 3, 10, 12, 30)

    fun m(id: Long, daysAgo: Long = 0, station: String = "ПС «Дарниця»", cls: Int = 110, u: Double = 110.0,
          i: Double = 200.0, temp: Double = 60.0, load: Double = 10.0) =
        Measurement(id, t0.minusDays(daysAgo), station, cls, u, i, temp, load)

    val sample = listOf(
        m(1, 3, "ПС «Дарниця»", 110, 109.0, 210.0, 58.0, 9.0),
        m(2, 2, "ПС «Лісова»", 10, 10.1, 300.0, 80.0, 4.0),
        m(3, 1, "ПС «Північна»", 330, 331.0, 400.0, 93.0, 20.0),
        m(4, 0, "ПС «Дарниця»", 110, 120.5, 250.0, 62.0, 14.0),
    )
}
