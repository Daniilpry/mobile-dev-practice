package ua.kpi.substation.pw03.data.repo

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import ua.kpi.substation.pw03.data.local.LocalDataSource
import ua.kpi.substation.pw03.data.remote.RemoteDataSource
import ua.kpi.substation.pw03.domain.*

/**
 * Repository підстанцій (ПЗ 9–10). Єдина точка доступу до даних для ViewModel:
 *  - об'єднує ВІДДАЛЕНЕ джерело (REST API через RemoteDataSource) і ЛОКАЛЬНЕ (кеш + власні записи);
 *  - перетворює DTO у доменні моделі та перевіряє їх;
 *  - тримає бізнес-правила (валідація, CRUD, агрегація), які не належать ні UI, ні мережі.
 * ViewModel не знає, звідки прийшли дані, — тому джерела легко замінюються (Room, інший API, fake).
 */
class SubstationRepository(
    private val remote: RemoteDataSource,
    private val local: LocalDataSource,
    private val caller: ApiCaller
) {
    /** Реактивний потік об'єднаних (кеш + локальні) записів. */
    val items: Flow<List<Substation>> get() = local.items

    /**
     * Оновлення з сервера. Успіх → кеш замінюється, результат повертається. Помилка → кеш
     * ЗБЕРІГАЄТЬСЯ (офлайн-доступ), а AppException піднімається, щоб UI показав повідомлення.
     */
    suspend fun refresh(retry: RetryPolicy = RetryPolicy.NONE, onAttempt: (Int, Int) -> Unit = { _, _ -> }): List<Substation> {
        val response = caller.call("GET substations", retry, onAttempt) { remote.fetchSubstations() }
        // Парсинг/валідацію DTO теж вважаємо частиною запиту: некоректні дані → AppError.Parse.
        val list = try {
            (response.items ?: throw AppException(AppError.Parse("відсутнє поле items"))).map { it.toDomain() }
        } catch (e: AppException) {
            caller.errorLog.record(e.error, "Валідація відповіді"); throw e
        }
        local.replaceRemote(list)
        return list
    }

    fun hasCache(): Boolean = local.hasRemoteCache()

    /** Закешовані записи сервера (для показу під час помилки). */
    fun cachedRemote(): List<Substation> = local.items.value.filter { it.origin == Origin.REMOTE }

    /** Додавання локальної підстанції з валідацією. Повертає null при успіху або текст помилки. */
    fun add(name: String, voltage: String, load: String, capacity: String): String? {
        val v = validate(name, voltage, load, capacity)
        if (v.second != null) return v.second
        val (n, kv, l, c) = v.first!!
        local.addLocal(Substation(local.nextLocalId(), n, kv, l, c, 45.0, true, Origin.LOCAL))
        return null
    }

    /** Оновлення навантаження (дозволено для будь-якого запису у локальному кеші). */
    fun updateLoad(id: Int, load: String): String? {
        val l = load.replace(',', '.').toDoubleOrNull()?.takeIf { it >= 0 } ?: return "Навантаження має бути числом ≥ 0"
        val s = local.items.value.firstOrNull { it.id == id } ?: return "Запис не знайдено"
        local.update(s.copy(loadMw = l))
        return null
    }

    /** Видалення: записи сервера лише читаються, тому видаляти можна тільки локальні. */
    fun delete(id: Int): String? {
        val s = local.items.value.firstOrNull { it.id == id } ?: return "Запис не знайдено"
        if (s.origin == Origin.REMOTE) return "Запис сервера не можна видалити локально"
        local.delete(id)
        return null
    }

    companion object {
        private data class Valid(val name: String, val kv: Int, val load: Double, val cap: Double)

        private fun validate(name: String, voltage: String, load: String, capacity: String): Pair<Valid?, String?> {
            if (name.isBlank()) return null to "Вкажіть назву підстанції"
            val kv = voltage.trim().toIntOrNull()?.takeIf { it in 6..750 } ?: return null to "Напруга: ціле число 6–750 кВ"
            val cap = capacity.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 } ?: return null to "Потужність має бути > 0"
            val l = load.replace(',', '.').toDoubleOrNull()?.takeIf { it >= 0 } ?: return null to "Навантаження має бути ≥ 0"
            return Valid(name.trim(), kv, l, cap) to null
        }

        /** Пошук за фрагментом назви (без урахування регістру) — чиста функція, легко тестується. */
        fun search(list: List<Substation>, query: String) =
            if (query.isBlank()) list else list.filter { it.name.contains(query.trim(), ignoreCase = true) }

        /** Агрегація: кількість, сумарне та середнє навантаження, число перевантажених. */
        fun stats(list: List<Substation>) = SubstationStats(
            count = list.size,
            totalLoadMw = list.sumOf { it.loadMw },
            avgLoadPercent = if (list.isEmpty()) 0.0 else list.map { it.loadPercent }.average(),
            overloaded = list.count { it.status == LoadStatus.OVERLOAD }
        )
    }
}
