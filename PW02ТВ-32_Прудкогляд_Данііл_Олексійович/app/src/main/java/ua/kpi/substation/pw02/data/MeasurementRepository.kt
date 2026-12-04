package ua.kpi.substation.pw02.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import ua.kpi.substation.pw02.logic.DemoData
import ua.kpi.substation.pw02.logic.MeasurementDraft
import ua.kpi.substation.pw02.logic.MeasurementRecord
import ua.kpi.substation.pw02.logic.Reading
import ua.kpi.substation.pw02.logic.Station
import ua.kpi.substation.pw02.logic.Stations

/** Агрегат по підстанції для UI (обчислений у SQL через GROUP BY). */
data class StationSummary(val station: Station, val count: Int, val avgTemperature: Double, val maxCurrent: Double)

/**
 * Репозиторій — єдине місце, через яке ViewModel працює з даними. UI та ViewModel
 * не знають про Room: для тестів достатньо підставити фейкову реалізацію цього інтерфейсу.
 */
interface MeasurementRepository {
    val records: Flow<List<MeasurementRecord>>
    val summaries: Flow<List<StationSummary>>
    suspend fun add(draft: MeasurementDraft): Long
    suspend fun delete(id: Long)
    suspend fun clear()
    suspend fun seedDemo()
}

/** Реалізація на Room. Перетворює Entity ↔ доменні моделі й ізолює решту коду від бази. */
class RoomMeasurementRepository(
    private val dao: MeasurementDao,
    private val clock: () -> Long = System::currentTimeMillis
) : MeasurementRepository {

    override val records: Flow<List<MeasurementRecord>> =
        dao.observeAll().map { list -> list.map { it.toRecord() } }

    override val summaries: Flow<List<StationSummary>> = dao.observeStats().map { list ->
        list.map { StationSummary(Stations.byId(it.stationId), it.count, it.avgTemperature, it.maxCurrent) }
    }

    override suspend fun add(draft: MeasurementDraft): Long = dao.insert(draft.toEntity(clock()))

    override suspend fun delete(id: Long) = dao.deleteById(id)

    override suspend fun clear() = dao.clear()

    /** Атомарно замінює вміст таблиці демонстраційними даними (одна транзакція). */
    override suspend fun seedDemo() {
        dao.replaceAll(DemoData.generate(clock()).map { it.draft.toEntity(it.createdAt) })
    }

    private fun MeasurementDraft.toEntity(time: Long) = MeasurementEntity(
        stationId = station.id, voltageKv = reading.voltageKv, currentA = reading.currentA,
        temperatureC = reading.temperatureC, comment = comment, createdAt = time
    )

    private fun MeasurementWithStation.toRecord() = MeasurementRecord(
        id = measurement.id,
        station = Station(station.id, station.name, station.nominalKv, station.ratedMva),
        reading = Reading(measurement.voltageKv, measurement.currentA, measurement.temperatureC),
        comment = measurement.comment,
        createdAt = measurement.createdAt
    )
}

/** Найпростіший «контейнер залежностей»: створює репозиторій над єдиною базою даних. */
object AppContainer {
    fun repository(context: android.content.Context): MeasurementRepository =
        RoomMeasurementRepository(AppDatabase.get(context).measurementDao())
}
