package ua.kpi.substation.pw03

import ua.kpi.substation.pw03.data.local.InMemoryLocalDataSource
import ua.kpi.substation.pw03.data.mock.JwtCodec
import ua.kpi.substation.pw03.data.remote.*
import ua.kpi.substation.pw03.data.repo.ApiCaller
import ua.kpi.substation.pw03.data.repo.ErrorLog
import ua.kpi.substation.pw03.domain.Role

/** Fake віддаленого джерела: відповіді та збої задаються в тесті, мережі й Android немає. */
class FakeRemote : RemoteDataSource {
    var list: List<SubstationDto> = listOf(
        SubstationDto(1, "ПС-1", 110, 50.0, 100.0, 60.0, true),
        SubstationDto(2, "ПС-2", 330, 120.0, 100.0, 90.0, true)
    )
    /** Черга винятків: кожен виклик fetchSubstations спершу «з'їдає» один елемент. */
    val failures = ArrayDeque<Throwable>()
    var calls = 0
    var now = 1_000_000L

    override suspend fun fetchSubstations(): SubstationListResponse {
        calls++
        failures.removeFirstOrNull()?.let { throw it }
        return SubstationListResponse(list, list.size)
    }
    override suspend fun login(request: LoginRequest): LoginResponse {
        val role = if (request.username == "op" && request.password == "pw") Role.OPERATOR else throw httpError(401)
        return LoginResponse(JwtCodec.issue(request.username, role, now, 60), 60)
    }
    override suspend fun fetchTelemetry(id: Int) = TelemetryDto(id, 110.0, 100.0, 60.0, 50.0, "t")
    override suspend fun sendBreakerCommand(id: Int, closed: Boolean) = BreakerResponse(id, closed)
}

fun httpError(code: Int) = retrofit2.HttpException(
    retrofit2.Response.error<Any>(code, okhttp3.ResponseBody.create(null, ""))
)

fun newCaller(online: () -> Boolean = { true }) = ApiCaller({ online() }, ErrorLog())
fun newLocal() = InMemoryLocalDataSource()
