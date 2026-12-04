package ua.kpi.substation.pw03.data.mock

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** Режим «збою» мок-сервера: перемикач для імітації помилок мережі (ПЗ 12). */
enum class FailureMode(val title: String) {
    NONE("Норма"),
    TIMEOUT("Таймаут"),
    SERVER_500("HTTP 500"),
    UNAUTHORIZED("HTTP 401"),
    NO_NETWORK("Без мережі"),
    FLAKY("Нестабільна (2 збої)"),
    MALFORMED("Битий JSON")
}

/** Спільний стан мок-сервера: режим збою, журнал запитів, останній JSON та стан вимикачів. */
class MockServerState {
    private val _mode = MutableStateFlow(FailureMode.NONE)
    val mode: StateFlow<FailureMode> = _mode.asStateFlow()

    private val _lastJson = MutableStateFlow("")
    /** Останнє тіло відповіді — для показу «сирого» JSON на екрані ПЗ 10. */
    val lastJson: StateFlow<String> = _lastJson.asStateFlow()

    private val _requestLog = MutableStateFlow<List<String>>(emptyList())
    val requestLog: StateFlow<List<String>> = _requestLog.asStateFlow()

    /** Скільки найближчих запитів має завершитись збоєм у режимі FLAKY. */
    val flakyLeft = AtomicInteger(0)
    val requestCounter = AtomicInteger(0)
    /** Стани вимикачів, змінені командами оператора (id → closed). */
    val breakers = ConcurrentHashMap<Int, Boolean>()
    /** Тривалість життя токена, що видається при вході, с. */
    @Volatile var tokenTtlSec: Long = 120
    /** Затримка відповіді, мс (щоб було видно стан Loading). */
    @Volatile var latencyMs: Long = 700

    fun setMode(m: FailureMode) {
        _mode.value = m
        if (m == FailureMode.FLAKY) flakyLeft.set(2)
    }
    fun publish(json: String) { _lastJson.value = json }
    fun log(line: String) { _requestLog.update { (listOf(line) + it).take(30) } }
}
