package ua.kpi.substation.pw03.data.local

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import ua.kpi.substation.pw03.domain.Origin
import ua.kpi.substation.pw03.domain.Substation

/**
 * Абстракція ЛОКАЛЬНОГО джерела даних (ПЗ 9): кеш відповіді API + записи, створені оператором.
 * Потік items «реактивний» — UI автоматично перемальовується при будь-якій зміні.
 */
interface LocalDataSource {
    val items: StateFlow<List<Substation>>
    /** Замінює кеш віддалених записів, не чіпаючи локальні. */
    fun replaceRemote(list: List<Substation>)
    fun addLocal(s: Substation)
    fun update(s: Substation)
    fun delete(id: Int)
    fun nextLocalId(): Int
    fun hasRemoteCache(): Boolean
}

/**
 * Реалізація у пам'яті (у повноцінному проєкті тут був би Room DAO — інтерфейс не змінився б,
 * тому ViewModel і Repository переписувати не довелося б).
 */
class InMemoryLocalDataSource : LocalDataSource {
    private val _items = MutableStateFlow<List<Substation>>(emptyList())
    override val items: StateFlow<List<Substation>> = _items.asStateFlow()

    override fun replaceRemote(list: List<Substation>) =
        _items.update { old -> list + old.filter { it.origin == Origin.LOCAL } }

    override fun addLocal(s: Substation) = _items.update { it + s }
    override fun update(s: Substation) = _items.update { old -> old.map { if (it.id == s.id) s else it } }
    override fun delete(id: Int) = _items.update { old -> old.filterNot { it.id == id } }
    /** Локальні id починаються з 1000, щоб не перетинатися з id сервера. */
    override fun nextLocalId(): Int = (_items.value.filter { it.origin == Origin.LOCAL }.maxOfOrNull { it.id } ?: 999) + 1
    override fun hasRemoteCache(): Boolean = _items.value.any { it.origin == Origin.REMOTE }
}
