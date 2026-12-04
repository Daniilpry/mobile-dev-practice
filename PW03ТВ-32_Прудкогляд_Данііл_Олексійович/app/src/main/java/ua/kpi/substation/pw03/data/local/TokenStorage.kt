package ua.kpi.substation.pw03.data.local

import android.content.Context

/** Сховище токена: інтерфейс дозволяє підставити SharedPreferences у застосунку та пам'ять у тестах. */
interface TokenStorage {
    fun getToken(): String?
    fun saveToken(token: String)
    fun clear()
}

/** Токен у пам'яті (для тестів та режиму без збереження). */
class InMemoryTokenStorage : TokenStorage {
    @Volatile private var token: String? = null
    override fun getToken() = token
    override fun saveToken(token: String) { this.token = token }
    override fun clear() { token = null }
}

/**
 * Токен у SharedPreferences. Це навчальний варіант; у production токени зберігають у
 * EncryptedSharedPreferences / Android Keystore.
 */
class SharedPrefsTokenStorage(context: Context) : TokenStorage {
    private val prefs = context.applicationContext.getSharedPreferences("auth", Context.MODE_PRIVATE)
    override fun getToken(): String? = prefs.getString("token", null)
    override fun saveToken(token: String) { prefs.edit().putString("token", token).apply() }
    override fun clear() { prefs.edit().remove("token").apply() }
}
