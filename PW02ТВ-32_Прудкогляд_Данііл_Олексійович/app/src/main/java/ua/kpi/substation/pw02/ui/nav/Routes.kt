package ua.kpi.substation.pw02.ui.nav

/**
 * Маршрути навігаційного графа (ПЗ 5). Шаблони містять аргументи в фігурних дужках,
 * а допоміжні функції будують конкретний маршрут для navigate().
 */
object Routes {
    const val MENU = "menu"
    const val INFO = "info/{station}"                 // обов'язковий аргумент шляху
    const val FORM = "form?station={station}"         // необов'язковий аргумент запиту (є значення за замовчуванням)
    const val MONITOR = "monitor/{station}"
    const val STORAGE = "storage"
    const val DETAIL = "detail/{id}"                  // числовий аргумент Long

    const val ARG_STATION = "station"
    const val ARG_ID = "id"
    /** Ключ результату, який форма передає в меню через savedStateHandle. */
    const val KEY_SAVED = "saved"

    fun info(station: String) = "info/$station"
    fun form(station: String) = "form?station=$station"
    fun monitor(station: String) = "monitor/$station"
    fun detail(id: Long) = "detail/$id"
}
