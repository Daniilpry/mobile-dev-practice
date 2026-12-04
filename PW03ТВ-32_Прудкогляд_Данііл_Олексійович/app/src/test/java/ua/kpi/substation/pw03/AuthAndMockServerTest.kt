package ua.kpi.substation.pw03

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.*
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import ua.kpi.substation.pw03.data.local.InMemoryTokenStorage
import ua.kpi.substation.pw03.data.mock.*
import ua.kpi.substation.pw03.data.remote.*
import ua.kpi.substation.pw03.data.repo.*
import ua.kpi.substation.pw03.domain.*
import retrofit2.HttpException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class AuthAndMockServerTest {
    // ---------- AuthRepository з FakeRemote ----------
    @Test fun login_validation_success_and_logout() = runTest {
        val remote = FakeRemote(); val storage = InMemoryTokenStorage()
        val auth = AuthRepository(remote, storage, newCaller(), clock = { remote.now })
        val e = runCatching { auth.login(" ", "") }.exceptionOrNull() as AppException
        assertTrue(e.error is AppError.Validation)
        val bad = runCatching { auth.login("op", "wrong") }.exceptionOrNull() as AppException
        assertEquals(AppError.InvalidCredentials, bad.error)
        val s = auth.login("op", "pw")
        assertEquals(Role.OPERATOR, s.role); assertNotNull(storage.getToken()); assertEquals(s, auth.session.value)
        auth.logout(); assertNull(storage.getToken()); assertNull(auth.session.value)
    }

    @Test fun requireSession_expiredOrMissing_isUnauthorized() = runTest {
        val remote = FakeRemote(); var now = remote.now
        val auth = AuthRepository(remote, InMemoryTokenStorage(), newCaller(), clock = { now })
        assertEquals(AppError.Unauthorized, (runCatching { auth.requireSession() }.exceptionOrNull() as AppException).error)
        auth.login("op", "pw"); assertEquals(Role.OPERATOR, auth.requireSession().role)
        now += 61_000 // токен на 60 с вже прострочений
        assertEquals(AppError.Unauthorized, (runCatching { auth.requireSession() }.exceptionOrNull() as AppException).error)
        assertNull(auth.session.value)
    }

    // ---------- Повний стек Retrofit + Gson + MockServerInterceptor ----------
    private fun stack(state: MockServerState = MockServerState().also { it.latencyMs = 0 }): Triple<SubstationApi, MockServerState, InMemoryTokenStorage> {
        val storage = InMemoryTokenStorage()
        val client = OkHttpClient.Builder().addInterceptor(AuthInterceptor(storage))
            .addInterceptor(MockServerInterceptor(state, sleep = {})).build()
        val api = Retrofit.Builder().baseUrl("http://mock.local/api/").client(client)
            .addConverterFactory(GsonConverterFactory.create()).build().create(SubstationApi::class.java)
        return Triple(api, state, storage)
    }

    @Test fun mock_listIsParsedByGson() = runBlocking {
        val (api, _, _) = stack()
        val resp = api.getSubstations()
        assertEquals(6, resp.items!!.size)
        assertTrue(resp.items!!.map { it.toDomain() }.any { it.status == LoadStatus.OVERLOAD })
    }

    @Test fun mock_protectedResource_requiresValidToken() = runBlocking {
        val (api, _, storage) = stack()
        fun code(block: suspend () -> Unit) = (runCatching { runBlocking { block() } }.exceptionOrNull() as HttpException).code()
        assertEquals(401, code { api.getTelemetry(1) })           // без токена
        storage.saveToken("a.b.c"); assertEquals(401, code { api.getTelemetry(1) }) // сміттєвий токен
        val token = api.login(LoginRequest("viewer", "viewer123")).token!!
        storage.saveToken(token)
        assertEquals(1, api.getTelemetry(1).toDomain().substationId)
        assertEquals(403, code { api.setBreaker(1, BreakerCommand(false)) }) // роль VIEWER
    }

    @Test fun mock_operator_canSwitchBreaker_andLoadDrops() = runBlocking {
        val (api, _, storage) = stack()
        storage.saveToken(api.login(LoginRequest("operator", "operator123")).token!!)
        assertEquals(false, api.setBreaker(1, BreakerCommand(false)).closed)
        val s = api.getSubstations().items!!.first { it.id == 1 }
        assertEquals(false, s.breakerClosed); assertEquals(0.0, s.loadMw!!, 0.0)
    }

    @Test fun mock_wrongPassword_is401() = runBlocking {
        val (api, _, _) = stack()
        val e = runCatching { api.login(LoginRequest("operator", "bad")) }.exceptionOrNull() as HttpException
        assertEquals(401, e.code())
    }

    @Test fun mock_failureModes() = runBlocking {
        val (api, state, _) = stack()
        state.setMode(FailureMode.NO_NETWORK); assertTrue(runCatching { api.getSubstations() }.exceptionOrNull() is UnknownHostException)
        state.setMode(FailureMode.TIMEOUT); assertTrue(runCatching { api.getSubstations() }.exceptionOrNull() is SocketTimeoutException)
        state.setMode(FailureMode.SERVER_500); assertEquals(500, (runCatching { api.getSubstations() }.exceptionOrNull() as HttpException).code())
        state.setMode(FailureMode.UNAUTHORIZED); assertEquals(401, (runCatching { api.getSubstations() }.exceptionOrNull() as HttpException).code())
        state.setMode(FailureMode.MALFORMED)
        assertTrue(ErrorMapper.map(runCatching { api.getSubstations() }.exceptionOrNull()!!) is AppError.Parse)
        state.setMode(FailureMode.FLAKY)
        assertEquals(503, (runCatching { api.getSubstations() }.exceptionOrNull() as HttpException).code())
        assertEquals(503, (runCatching { api.getSubstations() }.exceptionOrNull() as HttpException).code())
        assertEquals(6, api.getSubstations().items!!.size) // третя спроба успішна
    }

    @Test fun telemetry_withoutSession_failsLocallyWithoutRequest() = runTest {
        val remote = FakeRemote()
        val auth = AuthRepository(remote, InMemoryTokenStorage(), newCaller())
        val tel = TelemetryRepository(remote, auth, newCaller())
        val e = runCatching { tel.telemetry(1) }.exceptionOrNull() as AppException
        assertEquals(AppError.Unauthorized, e.error)
    }
}
