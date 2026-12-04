package ua.kpi.substation.pw02.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * DAO — інтерфейс доступу до даних. Усі запити, що змінюють дані, — suspend (виконуються
 * у корутині поза головним потоком), а запити на читання повертають Flow, що «перевипромінює»
 * список після кожної зміни таблиці — завдяки цьому UI оновлюється реактивно.
 * Клас абстрактний, щоб мати тіло у методі з @Transaction.
 */
@Dao
abstract class MeasurementDao {

    // ---- довідник підстанцій ----
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertStations(stations: List<StationEntity>)

    // ---- створення / оновлення ----
    @Insert
    abstract suspend fun insert(measurement: MeasurementEntity): Long

    @Insert
    abstract suspend fun insertAll(list: List<MeasurementEntity>)

    @Update
    abstract suspend fun update(measurement: MeasurementEntity)

    // ---- читання ----
    /** Усі вимірювання разом із підстанціями (зв'язок читається в одній транзакції). */
    @Transaction
    @Query("SELECT * FROM measurements ORDER BY createdAt DESC")
    abstract fun observeAll(): Flow<List<MeasurementWithStation>>

    @Transaction
    @Query("SELECT * FROM measurements WHERE id = :id")
    abstract suspend fun getById(id: Long): MeasurementWithStation?

    /** Вибірка з параметром WHERE (для фільтра за підстанцією на рівні SQL). */
    @Transaction
    @Query("SELECT * FROM measurements WHERE stationId = :stationId ORDER BY createdAt DESC")
    abstract fun observeByStation(stationId: String): Flow<List<MeasurementWithStation>>

    /** Агрегація на боці SQL: кількість, середня температура, максимальний струм, середня напруга. */
    @Query(
        "SELECT stationId, COUNT(*) AS count, AVG(temperatureC) AS avgTemperature, " +
            "MAX(currentA) AS maxCurrent, AVG(voltageKv) AS avgVoltage " +
            "FROM measurements GROUP BY stationId ORDER BY stationId"
    )
    abstract fun observeStats(): Flow<List<StationStats>>

    // ---- видалення ----
    @Query("DELETE FROM measurements WHERE id = :id")
    abstract suspend fun deleteById(id: Long)

    @Query("DELETE FROM measurements")
    abstract suspend fun clear()

    /** Атомарна заміна всіх даних: або виконається повністю, або не виконається зовсім. */
    @Transaction
    open suspend fun replaceAll(list: List<MeasurementEntity>) {
        clear()
        insertAll(list)
    }
}
