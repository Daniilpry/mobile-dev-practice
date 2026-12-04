package ua.kpi.substation.pw03.data.remote

import okhttp3.Interceptor
import okhttp3.Response
import ua.kpi.substation.pw03.data.local.TokenStorage

/**
 * Додає заголовок «Authorization: Bearer <token>» до кожного запиту, якщо токен збережено.
 * Завдяки interceptor-у ні Repository, ні ViewModel не знають про заголовки. Запит входу
 * токена не потребує, тому для нього заголовок не додається.
 */
class AuthInterceptor(private val storage: TokenStorage) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val token = storage.getToken()
        val request = if (token != null && !original.url.encodedPath.endsWith("auth/login"))
            original.newBuilder().header("Authorization", "Bearer $token").build() else original
        return chain.proceed(request)
    }
}
