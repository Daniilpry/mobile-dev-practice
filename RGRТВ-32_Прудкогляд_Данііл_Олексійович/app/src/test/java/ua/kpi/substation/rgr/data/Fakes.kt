package ua.kpi.substation.rgr.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import ua.kpi.substation.rgr.data.local.EventDao
import ua.kpi.substation.rgr.data.local.EventEntity
import ua.kpi.substation.rgr.data.local.MeasurementDao
import ua.kpi.substation.rgr.data.local.MeasurementEntity
import ua.kpi.substation.rgr.data.local.SettingsDao
import ua.kpi.substation.rgr.data.local.SettingsEntity
import ua.kpi.substation.rgr.domain.EventCategory
import ua.kpi.substation.rgr.domain.Severity

/** Фейкові DAO в пам'яті: повторюють семантику SQL-запитів Room без Android-середовища. */
class FakeMeasurementDao : MeasurementDao {
    val rows = MutableStateFlow<List<MeasurementEntity>>(emptyList())
    override suspend fun insert(m: MeasurementEntity) { rows.update { it + m.copy(id = it.size + 1L) } }
    override suspend fun insertAll(list: List<MeasurementEntity>) { list.forEach { insert(it) } }
    override fun observeSince(since: Long): Flow<List<MeasurementEntity>> = rows.map { l -> l.filter { it.timestamp >= since }.sortedBy { it.timestamp } }
    override suspend fun since(since: Long) = rows.value.filter { it.timestamp >= since }
    override suspend fun count() = rows.value.size
    override suspend fun deleteOlderThan(before: Long): Int {
        val old = rows.value.count { it.timestamp < before }
        rows.update { l -> l.filter { it.timestamp >= before } }
        return old
    }
}

class FakeEventDao : EventDao {
    val rows = MutableStateFlow<List<EventEntity>>(emptyList())
    override suspend fun insert(e: EventEntity): Long {
        val id = rows.value.size + 1L
        rows.update { it + e.copy(id = id) }
        return id
    }
    override fun observe(query: String, severity: Severity?, category: EventCategory?, onlyUnacked: Boolean, newestFirst: Boolean) =
        rows.map { l ->
            l.filter { (query.isEmpty() || it.message.contains(query, true) || it.code.contains(query, true)) &&
                (severity == null || it.severity == severity) && (category == null || it.category == category) &&
                (!onlyUnacked || !it.acknowledged) }
                .let { f -> if (newestFirst) f.sortedByDescending { it.timestamp } else f.sortedBy { it.timestamp } }
        }
    override fun observeUnackedCount() = rows.map { l -> l.count { !it.acknowledged && it.severity != Severity.INFO } }
    override suspend fun acknowledge(id: Long, now: Long) {
        rows.update { l -> l.map { if (it.id == id) it.copy(acknowledged = true, ackTimestamp = now) else it } }
    }
    override suspend fun acknowledgeAll(now: Long) {
        rows.update { l -> l.map { if (!it.acknowledged) it.copy(acknowledged = true, ackTimestamp = now) else it } }
    }
    override suspend fun deleteOlderThan(before: Long): Int {
        val old = rows.value.count { it.timestamp < before }
        rows.update { l -> l.filter { it.timestamp >= before } }
        return old
    }
}

class FakeSettingsDao : SettingsDao {
    val row = MutableStateFlow<SettingsEntity?>(null)
    override fun observe(): Flow<SettingsEntity?> = row
    override suspend fun save(s: SettingsEntity) { row.value = s }
}
