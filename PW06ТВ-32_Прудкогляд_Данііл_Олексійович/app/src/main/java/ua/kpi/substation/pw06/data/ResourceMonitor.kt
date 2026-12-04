package ua.kpi.substation.pw06.data

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Environment
import android.os.Process
import android.os.StatFs
import android.os.SystemClock
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers
import ua.kpi.substation.pw06.logic.ResourceLogic
import ua.kpi.substation.pw06.logic.ResourceSnapshot

/** Стан живлення з липкого broadcast ACTION_BATTERY_CHANGED. */
private data class BatteryState(val percent: Int, val charging: Boolean, val tempC: Double)

/** Стан мережі з ConnectivityManager. */
private data class NetState(val label: String, val validated: Boolean)

/**
 * Моніторинг ресурсів пристрою (ПЗ 26). Кожне джерело — окремий Flow:
 *  - батарея: callbackFlow із BroadcastReceiver (події, а не опитування);
 *  - мережа: callbackFlow із NetworkCallback (миттєва реакція на зміну Wi-Fi/мобільної);
 *  - RAM, пам'ять процесу, сховище, CPU: зчитуються за таймером.
 * Вони об'єднуються combine у ResourceSnapshot, а все виконується на Dispatchers.Default,
 * тому головний потік не блокується.
 */
class ResourceMonitor(context: Context) {
    private val app = context.applicationContext

    private fun batteryFlow(): Flow<BatteryState> = callbackFlow {
        fun read(i: Intent?): BatteryState {
            val level = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            val status = i?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val temp = i?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0   // десяті частки °C
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            val pct = if (level >= 0 && scale > 0) level * 100 / scale else 0
            return BatteryState(pct, charging, temp / 10.0)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) { trySend(read(intent)) }
        }
        // registerReceiver для липкого broadcast одразу повертає останнє значення.
        trySend(read(app.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))))
        awaitClose { app.unregisterReceiver(receiver) }
    }.distinctUntilChanged()

    private fun networkFlow(): Flow<NetState> = callbackFlow {
        val cm = app.getSystemService(ConnectivityManager::class.java)
        fun current(): NetState {
            val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return NetState("Немає", false)
            val label = when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Мобільна"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                else -> "Інша"
            }
            return NetState(label, caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
        }
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { trySend(current()) }
            override fun onLost(network: Network) { trySend(NetState("Немає", false)) }
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) { trySend(current()) }
        }
        trySend(current())
        cm.registerDefaultNetworkCallback(cb)
        awaitClose { cm.unregisterNetworkCallback(cb) }
    }.distinctUntilChanged()

    private fun ticker(intervalMs: Long): Flow<Long> = flow {
        while (true) { emit(SystemClock.elapsedRealtime()); delay(intervalMs) }
    }

    /** Потік знімків ресурсів з заданим інтервалом оновлення. */
    fun snapshots(intervalMs: Long = 1000): Flow<ResourceSnapshot> {
        val am = app.getSystemService(ActivityManager::class.java)
        val cores = Runtime.getRuntime().availableProcessors()
        var lastCpu = Process.getElapsedCpuTime()
        var lastWall = SystemClock.elapsedRealtime()
        return combine(ticker(intervalMs), batteryFlow(), networkFlow()) { wall, bat, net ->
            // CPU: приріст процесорного часу процесу за інтервал (глобальний /proc/stat недоступний з Android 8).
            val cpu = Process.getElapsedCpuTime()
            val cpuPct = ResourceLogic.cpuPercent(cpu - lastCpu, wall - lastWall, cores)
            lastCpu = cpu; lastWall = wall
            val mem = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
            val rt = Runtime.getRuntime()
            val st = StatFs(Environment.getDataDirectory().path)
            ResourceSnapshot(
                batteryPercent = bat.percent, charging = bat.charging, batteryTempC = bat.tempC,
                ramUsedBytes = mem.totalMem - mem.availMem, ramTotalBytes = mem.totalMem,
                heapUsedBytes = rt.totalMemory() - rt.freeMemory(), heapMaxBytes = rt.maxMemory(),
                storageUsedBytes = st.totalBytes - st.availableBytes, storageTotalBytes = st.totalBytes,
                network = net.label, networkValidated = net.validated, cpuPercent = cpuPct, timeMillis = System.currentTimeMillis(),
            )
        }.conflate().flowOn(Dispatchers.Default)
    }
}
