package ua.kpi.substation.pw03.domain

/**
 * Типізований опис помилок. Замість «голих» винятків різних бібліотек (IOException, HttpException,
 * JsonSyntaxException) решта застосунку бачить лише ці категорії — це і є «централізована обробка помилок».
 */
sealed class AppError(val code: Int? = null) {
    /** Немає підключення до мережі. */
    data object NoNetwork : AppError()
    /** Перевищено час очікування відповіді. */
    data object Timeout : AppError()
    /** HTTP 401: токена немає, він недійсний або прострочений. */
    data object Unauthorized : AppError(401)
    /** Невірний логін/пароль (401 саме на етапі входу). */
    data object InvalidCredentials : AppError(401)
    /** HTTP 403: роль не має доступу до ресурсу. */
    data object Forbidden : AppError(403)
    /** HTTP 404. */
    data object NotFound : AppError(404)
    /** HTTP 5xx: помилка сервера. */
    class Server(code: Int) : AppError(code)
    /** Інший HTTP-код помилки. */
    class Http(code: Int) : AppError(code)
    /** Відповідь не вдалося розібрати або дані некоректні. */
    class Parse(val details: String) : AppError()
    /** Локальна валідація введених користувачем даних. */
    class Validation(val details: String) : AppError()
    /** Непередбачена помилка. */
    class Unknown(val details: String) : AppError()

    /** Чи варто автоматично повторювати запит: лише для тимчасових збоїв. */
    val isTransient: Boolean
        get() = this is Timeout || this is NoNetwork || (this is Server && (code == 502 || code == 503 || code == 504))

    override fun toString(): String = this::class.simpleName + (code?.let { "($it)" } ?: "")
}

/** Виняток-обгортка, яким репозиторії повідомляють ViewModel про типізовану помилку. */
class AppException(val error: AppError, cause: Throwable? = null) : Exception(error.toString(), cause)

/** Стан екрана: завантаження / успіх / помилка (ПЗ 12). */
sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val error: AppError) : UiState<Nothing>
}

/** Повідомлення користувачу для кожної категорії помилки (різні HTTP-коди — різні тексти). */
object ErrorMessages {
    fun text(e: AppError): String = when (e) {
        AppError.NoNetwork -> "Немає підключення до мережі. Перевірте з'єднання та повторіть спробу."
        AppError.Timeout -> "Сервер не відповів вчасно (таймаут). Спробуйте ще раз."
        AppError.Unauthorized -> "Сесія недійсна або прострочена (401). Увійдіть повторно."
        AppError.InvalidCredentials -> "Невірний логін або пароль."
        AppError.Forbidden -> "Недостатньо прав для цієї дії (403)."
        AppError.NotFound -> "Ресурс не знайдено (404)."
        is AppError.Server -> "Помилка сервера (${e.code}). Спробуйте пізніше."
        is AppError.Http -> "Помилка запиту (HTTP ${e.code})."
        is AppError.Parse -> "Некоректні дані від сервера: ${e.details}"
        is AppError.Validation -> e.details
        is AppError.Unknown -> "Непередбачена помилка: ${e.details}"
    }
}
