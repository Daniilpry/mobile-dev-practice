package ua.kpi.substation.rgr.domain

/** Результат перевірки оперативного блокування. */
data class InterlockResult(val allowed: Boolean, val reason: String) {
    companion object {
        val OK = InterlockResult(true, "Блокування відсутні")
        fun deny(reason: String) = InterlockResult(false, reason)
    }
}

/**
 * Оперативні блокування комутаційних апаратів (захист від помилкових дій персоналу).
 * Правила перевіряються і в застосунку (до відправлення команди), і на «сервері» (повторно).
 *
 * 1. Роз'єднувачем не можна оперувати під навантаженням: вимикач кола має бути вимкнений.
 * 2. Заземлювач вмикається лише при вимкнених роз'єднувачі та вимикачі кола трансформатора.
 * 3. Вимикачі кола трансформатора (Q1/Q3, Q2/Q4) не вмикаються при увімкненому заземлювачі.
 * 4. Паралельна робота трансформаторів на стороні 10 кВ заборонена: не можна одночасно мати
 *    увімкненими Q3, Q4 і QB.
 */
object InterlockLogic {

    private fun circuitOf(id: DeviceId): Int? = when (id) {
        DeviceId.QS1, DeviceId.Q1, DeviceId.QE1, DeviceId.Q3 -> 1
        DeviceId.QS2, DeviceId.Q2, DeviceId.QE2, DeviceId.Q4 -> 2
        else -> null
    }

    private fun hvBreaker(c: Int) = if (c == 1) DeviceId.Q1 else DeviceId.Q2
    private fun disconnector(c: Int) = if (c == 1) DeviceId.QS1 else DeviceId.QS2
    private fun earthing(c: Int) = if (c == 1) DeviceId.QE1 else DeviceId.QE2
    private fun lvBreaker(c: Int) = if (c == 1) DeviceId.Q3 else DeviceId.Q4

    fun check(state: SwitchgearState, device: DeviceId, close: Boolean): InterlockResult {
        if (state.isClosed(device) == close)
            return InterlockResult.deny("${device.label} вже ${if (close) "увімкнений" else "вимкнений"}")

        val circuit = circuitOf(device)
        when (device.type) {
            DeviceType.DISCONNECTOR -> {
                val q = hvBreaker(circuit!!)
                if (state.isClosed(q)) return InterlockResult.deny("Оперування ${device.label} під навантаженням заборонене: спочатку вимкніть ${q.label}")
                if (close && state.isClosed(earthing(circuit)))
                    return InterlockResult.deny("Увімкнений заземлювач ${earthing(circuit).label}: вмикання ${device.label} заборонене")
            }
            DeviceType.EARTHING -> if (close) {
                val c = circuit!!
                val closedInCircuit = listOf(disconnector(c), hvBreaker(c), lvBreaker(c)).filter { state.isClosed(it) }
                if (closedInCircuit.isNotEmpty())
                    return InterlockResult.deny("Заземлення неможливе: увімкнені ${closedInCircuit.joinToString { it.label }}")
            }
            DeviceType.BREAKER -> if (close) {
                if (circuit != null && state.isClosed(earthing(circuit)))
                    return InterlockResult.deny("Коло Т$circuit заземлене (${earthing(circuit).label}): вмикання ${device.label} заборонене")
                val wouldBeParallel = when (device) {
                    DeviceId.QB -> state.isClosed(DeviceId.Q3) && state.isClosed(DeviceId.Q4)
                    DeviceId.Q3 -> state.isClosed(DeviceId.QB) && state.isClosed(DeviceId.Q4)
                    DeviceId.Q4 -> state.isClosed(DeviceId.QB) && state.isClosed(DeviceId.Q3)
                    else -> false
                }
                if (wouldBeParallel)
                    return InterlockResult.deny("Паралельна робота Т1 і Т2 на шинах 10 кВ заборонена (Q3, Q4 і QB одночасно)")
            }
        }
        return InterlockResult.OK
    }

    /** Карта дозволів для всіх апаратів у протилежне положення (для підказок в інтерфейсі). */
    fun allowedActions(state: SwitchgearState): Map<DeviceId, InterlockResult> =
        DeviceId.entries.associateWith { check(state, it, !state.isClosed(it)) }
}
