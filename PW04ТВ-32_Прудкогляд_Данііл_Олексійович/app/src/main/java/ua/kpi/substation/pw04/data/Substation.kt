package ua.kpi.substation.pw04.data

/** Технічний стан підстанції (використовується для кольору маркера та фільтрації). */
enum class SubState(val label: String) {
    NORMAL("Норма"),
    WARNING("Попередження"),
    ALARM("Аварія"),
    OFFLINE("Відключена")
}

/** Географічна точка (широта, довгота у градусах WGS-84). */
data class GeoPoint(val lat: Double, val lon: Double)

/**
 * Енергетичний об'єкт — підстанція варіанту 17.
 * @property voltageKv вища напруга, кВ
 * @property powerMva встановлена потужність, МВА
 * @property loadPercent поточне навантаження, % від номіналу
 */
data class Substation(
    val id: Int,
    val name: String,
    val voltageKv: Int,
    val powerMva: Int,
    val loadPercent: Int,
    val state: SubState,
    val lat: Double,
    val lon: Double,
    val description: String
) {
    /** Тип об'єкта визначається класом напруги. */
    val kind: String
        get() = when {
            voltageKv >= 330 -> "Магістральна ПС"
            voltageKv >= 110 -> "Районна ПС"
            else -> "Розподільча ПС"
        }

    val point: GeoPoint get() = GeoPoint(lat, lon)
}

/** Імітаційне джерело даних (замість мережевого запиту): підстанції навколо Києва. */
object SampleData {
    val substations: List<Substation> = listOf(
        Substation(1, "ПС «Північна»", 330, 500, 72, SubState.NORMAL, 50.5300, 30.4900,
            "Вузлова магістральна підстанція, живить північні райони міста."),
        Substation(2, "ПС «Дарниця»", 110, 80, 88, SubState.WARNING, 50.4400, 30.6400,
            "Районна підстанція лівого берега, підвищене навантаження в пікові години."),
        Substation(3, "ПС «Троєщина»", 110, 125, 64, SubState.NORMAL, 50.5150, 30.6000,
            "Живить житловий масив, два трансформатори по 63 МВА."),
        Substation(4, "ПС «Оболонь»", 35, 40, 51, SubState.NORMAL, 50.5020, 30.4980,
            "Розподільча підстанція з автоматичним резервуванням (АВР)."),
        Substation(5, "ПС «Печерська»", 110, 80, 97, SubState.ALARM, 50.4250, 30.5450,
            "Аварійне відключення вимикача В-110 на секції 2, потрібен виїзд бригади."),
        Substation(6, "ПС «Лівобережна»", 330, 400, 58, SubState.NORMAL, 50.4650, 30.6900,
            "Магістральна підстанція, вузол зв'язку з Лівобережною енергосистемою."),
        Substation(7, "ПС «Академмістечко»", 35, 32, 79, SubState.NORMAL, 50.4640, 30.3550,
            "Розподільча підстанція, живить наукові установи та метро."),
        Substation(8, "ПС «Теремки»", 110, 63, 0, SubState.OFFLINE, 50.3800, 30.4500,
            "Виведена в плановий ремонт: заміна силового трансформатора Т-1."),
        Substation(9, "ПС «Борщагівка»", 35, 25, 83, SubState.WARNING, 50.4350, 30.3750,
            "Розподільча підстанція, температура масла Т-2 вище норми."),
        Substation(10, "ПС «Видубичі»", 110, 100, 46, SubState.NORMAL, 50.3990, 30.5650,
            "Районна підстанція з телемеханікою та віддаленим керуванням.")
    )
}
