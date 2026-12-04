package ua.kpi.substation.pw03.data.repo

import com.google.gson.JsonParseException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import retrofit2.HttpException
import ua.kpi.substation.pw03.data.remote.ConnectivityChecker
import ua.kpi.substation.pw03.domain.AppError
import ua.kpi.substation.pw03.domain.AppException
import com.google.gson.stream.MalformedJsonException
import java.io.EOFException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** Політика повторів: кількість спроб та початкова пауза (лінійна затримка: пауза × номер спроби). */
data class RetryPolicy(val maxAttempts: Int = 1, val backoffMs: Long = 0) {
    companion object {
        val NONE = RetryPolicy(1, 0)
        val DEFAULT = RetryPolicy(3, 500)
    }
}

/** Запис журналу помилок. */
data class ErrorLogEntry(val time: String, val context: String, val error: String)

/**
 * Журнал помилок мережевих запитів. Приймач sink (наприклад, android.util.Log.e) передається
 * ззовні, тому клас можна тестувати без Android.
 */
class ErrorLog(private val sink: (String) -> Unit = {}, private val clock: () -> Long = System::currentTimeMillis) {
    private val _entries = MutableStateFlow<List<ErrorLogEntry>>(emptyList())
    val entries: StateFlow<List<ErrorLogEntry>> = _entries.asStateFlow()

    fun record(error: AppError, context: String) {
        val t = java.time.LocalTime.ofSecondOfDay((clock() / 1000) % 86400).toString()
        sink("$context -> $error")
        _entries.update { (listOf(ErrorLogEntry(t, context, error.toString())) + it).take(50) }
    }
    fun clear() { _entries.value = emptyList() }
}

/** Централізоване перетворення «сирих» винятків у AppError. */
object ErrorMapper {
    fun map(t: Throwable): AppError = when (t) {
        is AppException -> t.error
        is HttpException -> when (val c = t.code()) {
            401 -> AppError.Unauthorized
            403 -> AppError.Forbidden
            404 -> AppError.NotFound
            in 500..599 -> AppError.Server(c)
            else -> AppError.Http(c)
        }
        is SocketTimeoutException -> AppError.Timeout
        is UnknownHostException, is ConnectException -> AppError.NoNetwork
        // Retrofit-конвертер Gson для обірваного/зламаного JSON кидає EOFException/MalformedJsonException
        // (вони є IOException, але це помилка даних, а не мережі), тому перевіряємо їх ДО загального IOException.
        is EOFException, is MalformedJsonException -> AppError.Parse("обірваний або невалідний JSON")
        is IOException -> AppError.NoNetwork
        is JsonParseException -> AppError.Parse("невалідний JSON")
        else -> AppError.Unknown(t.message ?: t::class.simpleName.orEmpty())
    }
}

/**
 * Єдина точка виконання мережевих викликів для всіх репозиторіїв:
 *  1) перевіряє підключення до мережі;
 *  2) виконує запит;
 *  3) відображає будь-який виняток на AppError та записує його в журнал;
 *  4) автоматично повторює запит для тимчасових збоїв (retry з паузою).
 * Помилки назовні виходять лише як AppException, тож ViewModel не залежить від Retrofit/OkHttp.
 */
class ApiCaller(private val connectivity: ConnectivityChecker, val errorLog: ErrorLog) {
    suspend fun <T> call(
        context: String,
        retry: RetryPolicy = RetryPolicy.NONE,
        onAttempt: (attempt: Int, max: Int) -> Unit = { _, _ -> },
        block: suspend () -> T
    ): T {
        var attempt = 1
        while (true) {
            onAttempt(attempt, retry.maxAttempts)
            try {
                if (!connectivity.isOnline()) throw AppException(AppError.NoNetwork)
                return block()
            } catch (c: CancellationException) {
                throw c // скасування корутини — не помилка мережі
            } catch (t: Throwable) {
                val error = ErrorMapper.map(t)
                errorLog.record(error, "$context (спроба $attempt/${retry.maxAttempts})")
                if (error.isTransient && attempt < retry.maxAttempts) {
                    delay(retry.backoffMs * attempt)
                    attempt++
                } else throw if (t is AppException) t else AppException(error, t)
            }
        }
    }
}
