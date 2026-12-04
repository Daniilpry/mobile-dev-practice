package ua.kpi.substation.pw05.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ua.kpi.substation.pw05.logic.*
import ua.kpi.substation.pw05.notify.AlertCenter
import ua.kpi.substation.pw05.sensors.SensorRepository

/**
 * Спільна ViewModel застосунку: збирає реальні датчики пристрою (через SensorRepository),
 * додає симульовані струм/напругу/температуру масла, перевіряє показання, формує знімки
 * (історію) та запускає сповіщення при перевищенні порогів. Екрани лише підписуються на StateFlow.
 */
class TelemetryViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx = app.applicationContext
    val sensors = SensorRepository(ctx)

    // ---- стан, яким керує користувач ----
    private val _thresholds = MutableStateFlow(Thresholds())
    val thresholds: StateFlow<Thresholds> = _thresholds.asStateFlow()
    private val _overload = MutableStateFlow(false)
    val overload: StateFlow<Boolean> = _overload.asStateFlow()
    private val _selected = MutableStateFlow(SensorKind.values().toSet())
    val selected: StateFlow<Set<SensorKind>> = _selected.asStateFlow()

    // ---- «живі» дані ----
    private val _history = MutableStateFlow<List<Snapshot>>(emptyList())
    val history: StateFlow<List<Snapshot>> = _history.asStateFlow()
    private val _accel = MutableStateFlow(Vec3.ZERO)
    val accel: StateFlow<Vec3> = _accel.asStateFlow()
    private val _gyro = MutableStateFlow(Vec3.ZERO)
    val gyro: StateFlow<Vec3> = _gyro.asStateFlow()
    private val _hourly = MutableStateFlow(EnergyData.hourly())
    val hourly: StateFlow<List<Float>> = _hourly.asStateFlow()
    private val _rejected = MutableStateFlow(0)
    /** Лічильник відкинутих некоректних показань (перевірка на коректність). */
    val rejected: StateFlow<Int> = _rejected.asStateFlow()

    /** Доступність апаратних датчиків: kind → назва датчика (null — немає). */
    val hardwareNames: Map<SensorKind, String?> = SensorKind.values().associateWith { k ->
        k.androidType?.let { sensors.name(it) }
    }
    val hasGyro = sensors.isAvailable(TYPE_GYRO)

    // останні сирі значення апаратних датчиків (оновлюються з потоків)
    @Volatile private var hwAmbient: Float? = null
    @Volatile private var hwLight: Float? = null
    private val vibSmoother = Smoother(0.3f)
    private val ambSmoother = Smoother(0.3f)
    private val sim = Simulator()
    private var tick = 0

    init {
        // Кожен апаратний датчик збирається в окремій корутині; відсутній датчик → потік порожній
        collectHardware()
        viewModelScope.launch { runTicker() }
    }

    private fun collectHardware() {
        viewModelScope.launch {
            sensors.stream(TYPE_ACCEL).collect { _accel.value = Vec3(it[0], it[1], it[2]) }
        }
        viewModelScope.launch {
            sensors.stream(TYPE_GYRO).collect { _gyro.value = Vec3(it[0], it[1], it[2]) }
        }
        viewModelScope.launch {
            sensors.stream(TYPE_TEMP).collect { v ->
                if (isPlausible(SensorKind.AMBIENT_TEMP, v[0])) hwAmbient = v[0] else _rejected.update { it + 1 }
            }
        }
        viewModelScope.launch {
            sensors.stream(TYPE_LIGHT).collect { v ->
                if (isPlausible(SensorKind.LIGHT, v[0])) hwLight = v[0] else _rejected.update { it + 1 }
            }
        }
    }

    /** Головний цикл 1 Гц: формує знімок, оновлює історію, графіки та викликає сповіщення. */
    private suspend fun runTicker() {
        while (true) {
            tick++
            val values = mutableMapOf<SensorKind, Float>()
            val sources = mutableMapOf<SensorKind, Source>()

            // температура середовища: апаратний датчик або запасна симуляція
            val amb = hwAmbient
            val ambient = if (amb != null) ambSmoother.next(amb) else 22f + (kotlin.math.sin(tick / 30.0)).toFloat()
            values[SensorKind.AMBIENT_TEMP] = ambient
            sources[SensorKind.AMBIENT_TEMP] = if (amb != null) Source.HARDWARE else Source.FALLBACK

            val lux = hwLight
            values[SensorKind.LIGHT] = lux ?: (300f + 20f * kotlin.math.sin(tick / 10.0).toFloat())
            sources[SensorKind.LIGHT] = if (lux != null) Source.HARDWARE else Source.FALLBACK

            // вібрація: з акселерометра (|a| − g), інакше симуляція
            if (sensors.isAvailable(TYPE_ACCEL)) {
                values[SensorKind.VIBRATION] = vibSmoother.next(GaugeMath.vibration(_accel.value))
                sources[SensorKind.VIBRATION] = Source.HARDWARE
            } else {
                values[SensorKind.VIBRATION] = 0.3f + 0.1f * kotlin.math.sin(tick / 3.0).toFloat()
                sources[SensorKind.VIBRATION] = Source.FALLBACK
            }

            // струм, напруга, температура масла — завжди симульовані (апаратних датчиків немає)
            val s = sim.step(_overload.value, ambient)
            for ((k, v) in s) { values[k] = v; sources[k] = Source.SIMULATED }

            val snap = Snapshot(System.currentTimeMillis(), values, sources)
            _history.update { (it + snap).takeLast(600) }

            // реактивне оновлення добового графіка живим значенням потужності
            val p = powerMw(values.getValue(SensorKind.CURRENT), values.getValue(SensorKind.VOLTAGE))
            _hourly.update { EnergyData.withLive(it, p) }

            // перевірка порогів → сповіщення
            val th = _thresholds.value
            for (k in SensorKind.values()) {
                val v = values[k] ?: continue
                AlertCenter.onSensorLevel(ctx, k, th.levelOf(k, v), v, th)
            }
            delay(1000)
        }
    }

    // ---- дії користувача ----
    fun setOverload(on: Boolean) { _overload.value = on }
    fun setThresholds(t: Thresholds) { _thresholds.value = t }
    fun toggleSelected(k: SensorKind) = _selected.update { if (k in it) it - k else it + k }

    /** Імітація push: «сервер» надсилає JSON з мережевою затримкою, «служба» обробляє його. */
    fun simulatePush(payload: PushPayload) {
        viewModelScope.launch {
            delay(2000) // імітація мережевої затримки
            AlertCenter.handlePush(ctx, payload.toJson())
        }
    }

    companion object {
        const val TYPE_ACCEL = 1
        const val TYPE_GYRO = 4
        const val TYPE_LIGHT = 5
        const val TYPE_TEMP = 13
    }
}
