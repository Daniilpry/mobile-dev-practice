package ua.kpi.substation.pw03.data.remote

import ua.kpi.substation.pw03.data.mock.FailureMode
import ua.kpi.substation.pw03.data.mock.MockServerState

/** Перевірка наявності мережі перед виконанням запиту (ПЗ 12). */
fun interface ConnectivityChecker { fun isOnline(): Boolean }

/**
 * Перевірка підключення для навчального застосунку. Сервер локальний (мок), тому реальна мережа
 * не потрібна; режим «Без мережі» мок-сервера моделює відсутність підключення. У бойовому
 * застосунку тут використовується ConnectivityManager.getNetworkCapabilities(...)
 * з перевіркою NET_CAPABILITY_INTERNET (потрібен дозвіл ACCESS_NETWORK_STATE).
 */
class SimulatedConnectivity(private val state: MockServerState) : ConnectivityChecker {
    override fun isOnline() = state.mode.value != FailureMode.NO_NETWORK
}
