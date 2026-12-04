package ua.kpi.substation.rgr.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import ua.kpi.substation.rgr.domain.AutomationSettings
import ua.kpi.substation.rgr.domain.EventCategory
import ua.kpi.substation.rgr.domain.MeasurementPoint
import ua.kpi.substation.rgr.domain.Severity

/** Зріз режиму підстанції (зберігається кожні 10 с та генерується за попередню добу). */
@Entity(tableName = "measurements", indices = [Index("timestamp")])
data class MeasurementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val u1: Double, val u2: Double,          // напруга секцій, кВ
    val p1: Double, val p2: Double,          // активна потужність, МВт
    val q1: Double, val q2: Double,          // реактивна потужність, Мвар
    val t1LoadPct: Double, val t2LoadPct: Double,
    val t1Oil: Double, val t2Oil: Double,    // температура масла, °C
    val tap1: Int, val tap2: Int,            // положення РПН
    val t1On: Boolean, val t2On: Boolean,
    val frequency: Double                    // Гц
) {
    fun toPoint() = MeasurementPoint(timestamp, u1, u2, p1, p2, q1, q2, t1LoadPct, t2LoadPct, t1Oil, t2Oil, tap1, tap2, t1On, t2On, frequency)

    companion object {
        fun from(p: MeasurementPoint) = MeasurementEntity(0, p.timestamp, p.u1, p.u2, p.p1, p.p2, p.q1, p.q2,
            p.t1LoadPct, p.t2LoadPct, p.t1Oil, p.t2Oil, p.tap1, p.tap2, p.t1On, p.t2On, p.frequency)
    }
}

/** Подія журналу: сигналізація, оперативні дії, дії автоматики, системні повідомлення. */
@Entity(tableName = "events", indices = [Index("timestamp"), Index("severity")])
data class EventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val severity: Severity,
    val category: EventCategory,
    val code: String,
    val message: String,
    val acknowledged: Boolean = false,
    val ackTimestamp: Long? = null
)

/** Уставки автоматики — одна строка з id = 1. */
@Entity(tableName = "settings")
data class SettingsEntity(
    @PrimaryKey val id: Int = 1,
    val abrEnabled: Boolean, val abrUndervoltageKv: Double, val abrDelaySec: Int,
    val rpnEnabled: Boolean, val rpnSetpointKv: Double, val rpnDeadbandKv: Double, val rpnDelaySec: Int,
    val uMinKv: Double, val uMaxKv: Double, val overloadPercent: Double, val oilTempMaxC: Double, val frequencyDeviationHz: Double
) {
    fun toDomain() = AutomationSettings(abrEnabled, abrUndervoltageKv, abrDelaySec, rpnEnabled, rpnSetpointKv, rpnDeadbandKv,
        rpnDelaySec, uMinKv, uMaxKv, overloadPercent, oilTempMaxC, frequencyDeviationHz)

    companion object {
        fun from(s: AutomationSettings) = SettingsEntity(1, s.abrEnabled, s.abrUndervoltageKv, s.abrDelaySec, s.rpnEnabled,
            s.rpnSetpointKv, s.rpnDeadbandKv, s.rpnDelaySec, s.uMinKv, s.uMaxKv, s.overloadPercent, s.oilTempMaxC, s.frequencyDeviationHz)
    }
}

@Dao
interface MeasurementDao {
    @Insert
    suspend fun insert(m: MeasurementEntity)

    @Insert
    suspend fun insertAll(list: List<MeasurementEntity>)

    @Query("SELECT * FROM measurements WHERE timestamp >= :since ORDER BY timestamp")
    fun observeSince(since: Long): Flow<List<MeasurementEntity>>

    @Query("SELECT * FROM measurements WHERE timestamp >= :since ORDER BY timestamp")
    suspend fun since(since: Long): List<MeasurementEntity>

    @Query("SELECT COUNT(*) FROM measurements")
    suspend fun count(): Int

    @Query("DELETE FROM measurements WHERE timestamp < :before")
    suspend fun deleteOlderThan(before: Long): Int
}

@Dao
interface EventDao {
    @Insert
    suspend fun insert(e: EventEntity): Long

    /** Пошук, фільтр за важливістю/категорією/квитуванням, сортування — виконуються в SQL. */
    @Query(
        """SELECT * FROM events
           WHERE (:query = '' OR message LIKE '%' || :query || '%' OR code LIKE '%' || :query || '%')
             AND (:severity IS NULL OR severity = :severity)
             AND (:category IS NULL OR category = :category)
             AND (:onlyUnacked = 0 OR acknowledged = 0)
           ORDER BY CASE WHEN :newestFirst = 1 THEN -timestamp ELSE timestamp END, id DESC
           LIMIT 500"""
    )
    fun observe(query: String, severity: Severity?, category: EventCategory?, onlyUnacked: Boolean, newestFirst: Boolean): Flow<List<EventEntity>>

    @Query("SELECT COUNT(*) FROM events WHERE acknowledged = 0 AND severity != 'INFO'")
    fun observeUnackedCount(): Flow<Int>

    @Query("UPDATE events SET acknowledged = 1, ackTimestamp = :now WHERE id = :id")
    suspend fun acknowledge(id: Long, now: Long)

    @Query("UPDATE events SET acknowledged = 1, ackTimestamp = :now WHERE acknowledged = 0")
    suspend fun acknowledgeAll(now: Long)

    @Query("DELETE FROM events WHERE timestamp < :before")
    suspend fun deleteOlderThan(before: Long): Int
}

@Dao
interface SettingsDao {
    @Query("SELECT * FROM settings WHERE id = 1")
    fun observe(): Flow<SettingsEntity?>

    @Upsert
    suspend fun save(s: SettingsEntity)
}

class Converters {
    @TypeConverter fun severityToString(s: Severity): String = s.name
    @TypeConverter fun stringToSeverity(s: String): Severity = Severity.valueOf(s)
    @TypeConverter fun categoryToString(c: EventCategory): String = c.name
    @TypeConverter fun stringToCategory(s: String): EventCategory = EventCategory.valueOf(s)
}

@Database(entities = [MeasurementEntity::class, EventEntity::class, SettingsEntity::class], version = 1, exportSchema = true)
@TypeConverters(Converters::class)
abstract class SubstationDatabase : RoomDatabase() {
    abstract fun measurementDao(): MeasurementDao
    abstract fun eventDao(): EventDao
    abstract fun settingsDao(): SettingsDao

    companion object {
        fun create(context: Context): SubstationDatabase =
            Room.databaseBuilder(context, SubstationDatabase::class.java, "substation.db").build()
    }
}
