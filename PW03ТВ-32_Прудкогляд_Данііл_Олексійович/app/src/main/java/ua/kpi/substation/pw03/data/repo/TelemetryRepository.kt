package ua.kpi.substation.pw03.data.repo

import ua.kpi.substation.pw03.data.remote.RemoteDataSource
import ua.kpi.substation.pw03.domain.*

/**
 * Захищені ресурси (ПЗ 11): телеметрія та керування вимикачем. Перед запитом перевіряється
 * сесія (токен є і не прострочений); роль перевіряє і UI (ховає кнопки), і «сервер» (403).
 */
class TelemetryRepository(
    private val remote: RemoteDataSource,
    private val auth: AuthRepository,
    private val caller: ApiCaller
) {
    suspend fun telemetry(id: Int, retry: RetryPolicy = RetryPolicy.NONE): Telemetry {
        auth.requireSession()
        return protectedCall("GET telemetry/$id", retry) { remote.fetchTelemetry(id).toDomain() }
    }

    suspend fun setBreaker(id: Int, closed: Boolean) {
        auth.requireSession()
        protectedCall("POST breaker/$id") { remote.sendBreakerCommand(id, closed) }
    }

    /** Загальна обгортка: якщо сервер відповів 401, сесія вважається недійсною. */
    private suspend fun <T> protectedCall(ctx: String, retry: RetryPolicy = RetryPolicy.NONE, block: suspend () -> T): T =
        try { caller.call(ctx, retry, block = block) }
        catch (e: AppException) { if (e.error is AppError.Unauthorized) auth.onServerRejectedToken(); throw e }
}
