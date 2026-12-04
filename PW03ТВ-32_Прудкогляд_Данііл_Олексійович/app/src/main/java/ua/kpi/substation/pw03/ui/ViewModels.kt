package ua.kpi.substation.pw03.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import ua.kpi.substation.pw03.AppContainer
import ua.kpi.substation.pw03.data.local.TokenStorage
import ua.kpi.substation.pw03.data.mock.FailureMode
import ua.kpi.substation.pw03.data.repo.*
import ua.kpi.substation.pw03.domain.*

/** Перетворює будь-який виняток корутини на AppError (репозиторії вже кидають AppException). */
private fun Throwable.toAppError(): AppError = ErrorMapper.map(this)

// ───────────────────────── ПЗ 9: Repository + Data Source ─────────────────────────

/**
 * ViewModel ПЗ 9. Працює ЛИШЕ з SubstationRepository: не знає ні про Retrofit, ні про зберігання.
 * Список = реактивний потік репозиторію, відфільтрований пошуковим запитом (combine).
 */
class RepositoryViewModel(private val repo: SubstationRepository) : ViewModel() {
    val query = MutableStateFlow("")
    val items: StateFlow<List<Substation>> = combine(repo.items, query) { list, q ->
        SubstationRepository.search(list, q)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    /** Статистика рахується за ВСІМА записами, а не лише за відфільтрованими. */
    val stats: StateFlow<SubstationStats> = repo.items.map { SubstationRepository.stats(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SubstationRepository.stats(emptyList()))

    val loading = MutableStateFlow(false)
    /** Одноразові повідомлення для Snackbar. */
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 8)

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            loading.value = true
            try { repo.refresh(); messages.tryEmit("Дані з сервера оновлено") }
            catch (e: Exception) {
                val hint = if (repo.hasCache()) " Показано кешовані дані." else ""
                messages.tryEmit(ErrorMessages.text(e.toAppError()) + hint)
            } finally { loading.value = false }
        }
    }

    /** Повертає текст помилки валідації або null, якщо запис додано. */
    fun add(name: String, voltage: String, load: String, capacity: String): String? =
        repo.add(name, voltage, load, capacity)

    fun updateLoad(id: Int, load: String): String? = repo.updateLoad(id, load)
    fun delete(id: Int) { repo.delete(id)?.let { messages.tryEmit(it) } }
}

// ───────────────────────── ПЗ 10: REST API + JSON ─────────────────────────

enum class SortBy(val title: String) { NAME("Назва"), LOAD("Завантаження"), TEMP("Температура") }

/**
 * ViewModel ПЗ 10: завантажує список через Retrofit (через Repository), тримає UiState,
 * фільтр за класом напруги та сортування. «Сирий» JSON береться з мок-сервера для наочності.
 */
class RestViewModel(private val repo: SubstationRepository, container: AppContainer) : ViewModel() {
    private val _state = MutableStateFlow<UiState<List<Substation>>>(UiState.Loading)
    val state = _state.asStateFlow()
    val voltageFilter = MutableStateFlow<Int?>(null)
    val sortBy = MutableStateFlow(SortBy.NAME)
    val rawJson: StateFlow<String> = container.mock.lastJson

    /** Відображуваний список = дані · фільтр · сортування. */
    val visible: StateFlow<List<Substation>> = combine(state, voltageFilter, sortBy) { st, f, s ->
        val data = (st as? UiState.Success)?.data.orEmpty().filter { f == null || it.voltageKv == f }
        when (s) {
            SortBy.NAME -> data.sortedBy { it.name }
            SortBy.LOAD -> data.sortedByDescending { it.loadPercent }
            SortBy.TEMP -> data.sortedByDescending { it.transformerTempC }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init { load() }

    fun load() {
        viewModelScope.launch {
            _state.value = UiState.Loading
            _state.value = try { UiState.Success(repo.refresh().filter { it.origin == Origin.REMOTE }) }
            catch (e: Exception) { UiState.Error(e.toAppError()) }
        }
    }
}

// ───────────────────────── ПЗ 11: автентифікація ─────────────────────────

/** ViewModel ПЗ 11: вхід/вихід, захищена телеметрія, керування вимикачем залежно від ролі. */
class AuthViewModel(
    private val auth: AuthRepository,
    private val telemetryRepo: TelemetryRepository,
    private val storage: TokenStorage,
    private val container: AppContainer
) : ViewModel() {
    val session = auth.session
    val loginState = MutableStateFlow<UiState<Session>?>(null)
    val telemetry = MutableStateFlow<UiState<Telemetry>?>(null)
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val shortToken = MutableStateFlow(false)

    fun setShortToken(on: Boolean) { shortToken.value = on; container.mock.tokenTtlSec = if (on) 15 else 120 }

    fun login(user: String, pass: String) {
        viewModelScope.launch {
            loginState.value = UiState.Loading
            loginState.value = try { UiState.Success(auth.login(user, pass)) }
            catch (e: Exception) { UiState.Error(e.toAppError()) }
        }
    }

    fun logout() { auth.logout(); telemetry.value = null; loginState.value = null; messages.tryEmit("Ви вийшли із системи") }

    /** Захищений запит телеметрії підстанції №1. */
    fun loadTelemetry() {
        viewModelScope.launch {
            telemetry.value = UiState.Loading
            telemetry.value = try { UiState.Success(telemetryRepo.telemetry(1)) }
            catch (e: Exception) { UiState.Error(e.toAppError()) }
        }
    }

    /** Лише для ролі OPERATOR (кнопка для інших ролей у UI взагалі не показується). */
    fun setBreaker(closed: Boolean) {
        viewModelScope.launch {
            try { telemetryRepo.setBreaker(1, closed); messages.tryEmit(if (closed) "Вимикач увімкнено" else "Вимикач вимкнено") }
            catch (e: Exception) { messages.tryEmit(ErrorMessages.text(e.toAppError())) }
        }
    }

    /** Демонстрація некоректного токена: псуємо підпис, сервер має відповісти 401. */
    fun tamperToken() {
        storage.getToken()?.let { storage.saveToken(it.dropLast(4) + "AAAA") }
        messages.tryEmit("Підпис токена пошкоджено — спробуйте запит телеметрії")
    }
}

// ───────────────────────── ПЗ 12: обробка помилок ─────────────────────────

/** Повний стан екрана ПЗ 12. */
data class NetState(
    val state: UiState<List<Substation>>? = null,
    val attempt: Pair<Int, Int>? = null,   // (поточна спроба, максимум) під час завантаження
    val stale: List<Substation> = emptyList() // кеш, який показується разом з помилкою
)

/** ViewModel ПЗ 12: стани Loading/Success/Error, повтор, автоповтор, журнал помилок, повідомлення. */
class ErrorHandlingViewModel(private val repo: SubstationRepository, private val container: AppContainer) : ViewModel() {
    private val _ui = MutableStateFlow(NetState())
    val ui = _ui.asStateFlow()
    val mode = container.mock.mode
    val autoRetry = MutableStateFlow(true)
    val errorLog = container.errorLog.entries
    /** Події для Snackbar (текст) та діалогу 401. */
    val snack = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val showAuthDialog = MutableStateFlow(false)

    fun setMode(m: FailureMode) = container.mock.setMode(m)
    fun setAutoRetry(on: Boolean) { autoRetry.value = on }
    fun clearLog() = container.errorLog.clear()

    fun load() {
        viewModelScope.launch {
            _ui.update { it.copy(state = UiState.Loading, attempt = 1 to 1) }
            val policy = if (autoRetry.value) RetryPolicy.DEFAULT else RetryPolicy.NONE
            try {
                val list = repo.refresh(policy) { n, max -> _ui.update { it.copy(attempt = n to max) } }
                _ui.value = NetState(UiState.Success(list))
            } catch (e: Exception) {
                val err = e.toAppError()
                // Кеш (якщо він є) лишається видимим — застосунок працює офлайн.
                _ui.value = NetState(UiState.Error(err), stale = repo.cachedRemote())
                snack.tryEmit(ErrorMessages.text(err))
                if (err is AppError.Unauthorized) showAuthDialog.value = true
            }
        }
    }

    fun dismissAuthDialog() { showAuthDialog.value = false }
}
