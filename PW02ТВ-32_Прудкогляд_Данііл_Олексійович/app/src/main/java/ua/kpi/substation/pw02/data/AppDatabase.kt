package ua.kpi.substation.pw02.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import ua.kpi.substation.pw02.logic.Stations

/** Клас бази даних Room: перелік сутностей, версія та точка доступу до DAO. */
@Database(entities = [StationEntity::class, MeasurementEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun measurementDao(): MeasurementDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        /** Singleton: одна база на весь процес. Початкові підстанції заносяться при першому створенні файлу БД. */
        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "substation.db")
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        // Довідник підстанцій — потрібен для зовнішнього ключа measurements.stationId
                        Stations.all.forEach { s ->
                            db.execSQL(
                                "INSERT INTO stations (id, name, nominalKv, ratedMva) VALUES (?, ?, ?, ?)",
                                arrayOf(s.id, s.name, s.nominalKv, s.ratedMva)
                            )
                        }
                    }
                })
                .build().also { instance = it }
        }
    }
}
