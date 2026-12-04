package ua.kpi.substation.pw04.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import ua.kpi.substation.pw04.data.GeoPoint

/**
 * Обгортка над Android LocationManager (без Google Play Services):
 * перетворює колбеки оновлення позиції на Flow<GeoPoint>.
 */
class LocationTracker(private val context: Context) {
    private val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    /** Чи надано користувачем точний або приблизний дозвіл геолокації. */
    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Чи ввімкнено хоча б одного провайдера (GPS або мережу) в налаштуваннях пристрою. */
    fun providerEnabled(): Boolean =
        runCatching { manager.isProviderEnabled(LocationManager.GPS_PROVIDER) || manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }
            .getOrDefault(false)

    /** Потік позицій: спочатку остання відома, далі — оновлення кожні ~2 с / 5 м. */
    @SuppressLint("MissingPermission") // дозвіл перевіряється в hasPermission() перед викликом
    fun updates(): Flow<GeoPoint> = callbackFlow {
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                trySend(GeoPoint(location.latitude, location.longitude))
            }
            // Порожні реалізації потрібні для API < 30, де ці методи ще абстрактні.
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        }
        try {
            val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
                .filter { manager.isProviderEnabled(it) }
            providers.forEach { p ->
                manager.getLastKnownLocation(p)?.let { trySend(GeoPoint(it.latitude, it.longitude)) }
                manager.requestLocationUpdates(p, 2000L, 5f, listener, Looper.getMainLooper())
            }
        } catch (e: SecurityException) {
            close(e) // дозвіл відкликано під час роботи
        }
        awaitClose { manager.removeUpdates(listener) }
    }

    companion object {
        /** Відстань через системний Location.distanceBetween (метри) — використовується в UI. */
        fun androidDistance(a: GeoPoint, b: GeoPoint): Double {
            val r = FloatArray(1)
            Location.distanceBetween(a.lat, a.lon, b.lat, b.lon, r)
            return r[0].toDouble()
        }
    }
}
