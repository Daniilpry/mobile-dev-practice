package ua.kpi.substation.pw05.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * Обгортка над SensorManager (ПЗ 17). Кожен датчик віддається як холодний Flow:
 * реєстрація слухача відбувається при збиранні (collect), а при скасуванні корутини
 * awaitClose знімає слухача — тому датчик не працює «вхолосту» й не витрачає батарею.
 * Якщо датчика на пристрої немає, isAvailable() повертає false, а stream() одразу завершується.
 */
class SensorRepository(context: Context) {
    private val manager: SensorManager? = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

    /** Чи є на пристрої датчик заданого типу (Sensor.TYPE_*). */
    fun isAvailable(type: Int): Boolean = manager?.getDefaultSensor(type) != null

    /** Назва апаратного датчика або null, якщо його немає. */
    fun name(type: Int): String? = manager?.getDefaultSensor(type)?.name

    /** Усі датчики пристрою (для інформаційної панелі). */
    fun allSensorNames(): List<String> = manager?.getSensorList(Sensor.TYPE_ALL)?.map { it.name }.orEmpty()

    /**
     * Потік сирих значень датчика (event.values). SENSOR_DELAY_UI (~60 мс) — компроміс між
     * плавністю інтерфейсу та навантаженням. Для відсутнього датчика потік порожній.
     */
    fun stream(type: Int): Flow<FloatArray> = callbackFlow {
        val sensor = manager?.getDefaultSensor(type)
        if (manager == null || sensor == null) {
            close() // обробка відсутності датчика: потік просто завершується
            return@callbackFlow
        }
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                trySend(event.values.clone()) // clone: система перевикористовує масив
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        awaitClose { manager.unregisterListener(listener) }
    }
}
