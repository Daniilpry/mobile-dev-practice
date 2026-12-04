package ua.kpi.substation.pw06.data

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ua.kpi.substation.pw06.logic.Status
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** Стан живої візуалізації (ПЗ 21): поточні значення, історія температури та потужності, пауза. */
data class LiveState(
    val voltageKv: Double = 110.0,
    val currentA: Double = 250.0,
    val tempC: Double = 60.0,
    val loadMw: Double = 12.0,
    val tempHistory: List<Float> = emptyList(),
    val loadHistory: List<Float> = emptyList(),
    val paused: Boolean = false,
    val tick: Int = 0,
) {
    val status: Status get() = Status.of(tempC, voltageKv, 110)
}

/**
 * Імітує потік телеметрії трансформатора 110 кВ: значення — синусоїда з шумом, кожні 1,2 с.
 * UI підписується на StateFlow і анімує зміни (animate*AsState). Ручні кнопки «Піковий режим»/«Охолодити»
 * дозволяють перевірити перехід між станами Норма/Попередження/Аварія.
 */
class AnimationViewModel : ViewModel() {
    private val _state = MutableStateFlow(LiveState())
    val state: StateFlow<LiveState> = _state
    private var bias = 0.0           // ручне зміщення температури
    private val rnd = Random(21)

    init {
        viewModelScope.launch {
            while (true) {
                delay(1200)
                if (!_state.value.paused) step()
            }
        }
        repeat(8) { step() }   // початкова історія, щоб графік не був порожнім
    }

    private fun step() = _state.update { s ->
        val t = s.tick + 1
        val phase = sin(t * 2 * PI / 24)
        val temp = (62 + 14 * phase + bias + rnd.nextDouble(-1.5, 1.5)).coerceIn(30.0, 120.0)
        val load = (14 + 6 * phase + bias / 6 + rnd.nextDouble(-0.8, 0.8)).coerceAtLeast(1.0)
        val u = 110 + rnd.nextDouble(-4.0, 4.0)
        val i = load * 1000 / (Math.sqrt(3.0) * u * 0.95)
        s.copy(voltageKv = u, currentA = i, tempC = temp, loadMw = load, tick = t,
            tempHistory = (s.tempHistory + temp.toFloat()).takeLast(30),
            loadHistory = (s.loadHistory + load.toFloat()).takeLast(30))
    }

    fun togglePause() = _state.update { it.copy(paused = !it.paused) }
    fun peak() { bias += 12; step() }
    fun cool() { bias = (bias - 12).coerceAtLeast(-10.0); step() }
}
