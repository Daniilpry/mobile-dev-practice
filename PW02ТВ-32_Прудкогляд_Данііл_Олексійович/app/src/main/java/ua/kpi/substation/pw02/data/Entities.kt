package ua.kpi.substation.pw02.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

/** Таблиця `stations` — довідник підстанцій (батьківська таблиця зв'язку «один-до-багатьох»). */
@Entity(tableName = "stations")
data class StationEntity(
    @PrimaryKey val id: String,
    val name: String,
    val nominalKv: Double,
    val ratedMva: Double
)

/**
 * Таблиця `measurements` — збережені вимірювання. Зовнішній ключ `stationId` посилається на `stations`;
 * при видаленні підстанції її вимірювання видаляються каскадно. Індекс прискорює вибірку за підстанцією.
 */
@Entity(
    tableName = "measurements",
    foreignKeys = [ForeignKey(
        entity = StationEntity::class,
        parentColumns = ["id"],
        childColumns = ["stationId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("stationId")]
)
data class MeasurementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val stationId: String,
    val voltageKv: Double,
    val currentA: Double,
    val temperatureC: Double,
    val comment: String,
    val createdAt: Long
)

/** Результат зв'язку: вимірювання разом зі своєю підстанцією (Room сам виконує другий запит через @Relation). */
data class MeasurementWithStation(
    @Embedded val measurement: MeasurementEntity,
    @Relation(parentColumn = "stationId", entityColumn = "id") val station: StationEntity
)

/** Агрегат «GROUP BY»: статистика по підстанції (обчислювані поля обчислюються в SQL). */
data class StationStats(
    val stationId: String,
    val count: Int,
    val avgTemperature: Double,
    val maxCurrent: Double,
    val avgVoltage: Double
)
