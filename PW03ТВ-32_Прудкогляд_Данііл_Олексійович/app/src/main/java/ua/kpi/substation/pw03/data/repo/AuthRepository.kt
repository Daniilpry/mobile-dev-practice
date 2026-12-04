package ua.kpi.substation.pw03.data.repo

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import ua.kpi.substation.pw03.data.local.TokenStorage
import ua.kpi.substation.pw03.data.mock.JwtCodec
import ua.kpi.substation.pw03.data.remote.LoginRequest
import ua.kpi.substation.pw03.data.remote.RemoteDataSource
import ua.kpi.substation.pw03.domain.*

/**
 * Автентифікація (ПЗ 11): логін → JWT-токен → збереження у TokenStorage (SharedPreferences) →
 * автоматична підстановка в заголовок AuthInterceptor-ом → вихід (очищення токена).
 * Роль і термін дії беруться з payload токена, тож UI може адаптуватись без додаткових запитів.
 */
class AuthRepository(
    private val remote: RemoteDataSource,
    private val storage: TokenStorage,
    private val caller: ApiCaller,
    private val clock: () -> Long = System::currentTimeMillis
) {
    private val _session = MutableStateFlow(restore())
    /** Поточна сесія (null — користувач не увійшов). */
    val session: StateFlow<Session?> = _session.asStateFlow()

    /** Відновлення сесії зі збереженого токена при старті; прострочений токен відкидається. */
    private fun restore(): Session? {
        val s = storage.getToken()?.let { JwtCodec.decode(it) }
        if (s == null || s.isExpired(clock())) { storage.clear(); return null }
        return s
    }

    /** Вхід. Порожні поля → Validation; 401 на логіні → InvalidCredentials. */
    suspend fun login(username: String, password: String): Session {
        if (username.isBlank() || password.isBlank())
            throw AppException(AppError.Validation("Введіть логін і пароль"))
        val response = try {
            caller.call("POST auth/login") { remote.login(LoginRequest(username.trim(), password)) }
        } catch (e: AppException) {
            if (e.error is AppError.Unauthorized) throw AppException(AppError.InvalidCredentials, e) else throw e
        }
        val token = response.token ?: throw AppException(AppError.Parse("відповідь без токена"))
        val session = JwtCodec.decode(token) ?: throw AppException(AppError.Parse("токен має невірний формат"))
        storage.saveToken(token)
        _session.value = session
        return session
    }

    /** Вихід: токен видаляється зі сховища, наступні запити підуть без Authorization. */
    fun logout() { storage.clear(); _session.value = null }

    /**
     * Клієнтська перевірка перед захищеним запитом: немає токена або він прострочений →
     * Unauthorized без звернення до мережі (і повідомлення «увійдіть повторно»).
     */
    fun requireSession(): Session {
        val s = _session.value
        if (s == null) throw AppException(AppError.Unauthorized)
        if (s.isExpired(clock())) { logout(); throw AppException(AppError.Unauthorized) }
        return s
    }

    /** Сервер відхилив токен (401) — локальну сесію теж скидаємо. */
    fun onServerRejectedToken() = logout()
}
