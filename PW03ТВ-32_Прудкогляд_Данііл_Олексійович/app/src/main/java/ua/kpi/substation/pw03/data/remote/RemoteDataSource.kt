package ua.kpi.substation.pw03.data.remote

/**
 * Абстракція ВІДДАЛЕНОГО джерела даних (ПЗ 9). Repository залежить лише від цього інтерфейсу,
 * тому в продакшні сюди підставляється Retrofit-реалізація, а в unit-тестах — fake без мережі.
 */
interface RemoteDataSource {
    suspend fun fetchSubstations(): SubstationListResponse
    suspend fun login(request: LoginRequest): LoginResponse
    suspend fun fetchTelemetry(id: Int): TelemetryDto
    suspend fun sendBreakerCommand(id: Int, closed: Boolean): BreakerResponse
}

/** Реалізація поверх Retrofit: просто делегує виклики до SubstationApi. */
class RetrofitRemoteDataSource(private val api: SubstationApi) : RemoteDataSource {
    override suspend fun fetchSubstations() = api.getSubstations()
    override suspend fun login(request: LoginRequest) = api.login(request)
    override suspend fun fetchTelemetry(id: Int) = api.getTelemetry(id)
    override suspend fun sendBreakerCommand(id: Int, closed: Boolean) = api.setBreaker(id, BreakerCommand(closed))
}
