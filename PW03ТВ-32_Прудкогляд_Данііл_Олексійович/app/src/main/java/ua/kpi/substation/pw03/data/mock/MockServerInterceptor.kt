package ua.kpi.substation.pw03.data.mock

import com.google.gson.Gson
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import ua.kpi.substation.pw03.data.remote.*
import ua.kpi.substation.pw03.domain.Role
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Локальний МОК REST-сервера у вигляді OkHttp Interceptor. Він розташований у кінці ланцюга
 * і НЕ викликає chain.proceed(), тому жодних реальних мережевих запитів не відбувається:
 * відповідь (JSON, HTTP-код) формується тут. Retrofit/Gson «думають», що говорять із сервером.
 *
 * Маршрути: POST auth/login, GET substations, GET substations/{id}/telemetry (потрібен токен),
 * POST substations/{id}/breaker (токен + роль OPERATOR).
 */
class MockServerInterceptor(
    private val state: MockServerState,
    private val clock: () -> Long = System::currentTimeMillis,
    private val sleep: (Long) -> Unit = { Thread.sleep(it) }
) : Interceptor {
    private val gson = Gson()
    private val json = "application/json; charset=utf-8".toMediaType()

    /** Користувачі мока: логін → (пароль, роль). Лише тестові значення. */
    private val users = mapOf("operator" to ("operator123" to Role.OPERATOR), "viewer" to ("viewer123" to Role.VIEWER))

    /** Сталі «серверні» дані підстанцій. */
    private val base = listOf(
        SubstationDto(1, "ПС Північна 330 кВ", 330, 212.5, 250.0, 68.4, true),
        SubstationDto(2, "ПС Центральна 150 кВ", 150, 96.0, 100.0, 79.2, true),
        SubstationDto(3, "ПС Промислова 110 кВ", 110, 118.0, 100.0, 88.7, true),
        SubstationDto(4, "ПС Східна 110 кВ", 110, 41.5, 80.0, 52.0, true),
        SubstationDto(5, "ПС Міська 35 кВ", 35, 14.2, 25.0, 47.5, true),
        SubstationDto(6, "ПС Західна 150 кВ", 150, 63.0, 125.0, 61.3, true)
    )

    override fun intercept(chain: Interceptor.Chain): Response {
        val req = chain.request()
        val path = req.url.encodedPath.removePrefix("/api/")
        state.log("${req.method} /$path")
        state.requestCounter.incrementAndGet()
        sleep(state.latencyMs)

        // 1. Збої транспортного рівня (виняток, а не HTTP-відповідь), як у справжньому OkHttp.
        when (state.mode.value) {
            FailureMode.NO_NETWORK -> throw UnknownHostException("mock: мережа недоступна")
            FailureMode.TIMEOUT -> { sleep(1500); throw SocketTimeoutException("mock: таймаут очікування") }
            FailureMode.SERVER_500 -> return reply(req, 500, """{"error":"internal_error"}""")
            FailureMode.UNAUTHORIZED -> if (path != "auth/login") return reply(req, 401, """{"error":"token_revoked"}""")
            FailureMode.FLAKY -> if (state.flakyLeft.getAndUpdate { if (it > 0) it - 1 else 0 } > 0)
                return reply(req, 503, """{"error":"service_unavailable"}""")
            else -> {}
        }

        // 2. Маршрутизація.
        return when {
            req.method == "POST" && path == "auth/login" -> login(req)
            req.method == "GET" && path == "substations" -> substations(req)
            req.method == "GET" && Regex("substations/\\d+/telemetry").matches(path) -> telemetry(req, path)
            req.method == "POST" && Regex("substations/\\d+/breaker").matches(path) -> breaker(req, path)
            else -> reply(req, 404, """{"error":"not_found"}""")
        }
    }

    private fun login(req: Request): Response {
        val body = Buffer().also { req.body?.writeTo(it) }.readUtf8()
        val login = runCatching { gson.fromJson(body, LoginRequest::class.java) }.getOrNull()
        val user = users[login?.username]
        if (login == null || user == null || user.first != login.password)
            return reply(req, 401, """{"error":"invalid_credentials"}""")
        val token = JwtCodec.issue(login.username, user.second, clock(), state.tokenTtlSec)
        return reply(req, 200, gson.toJson(LoginResponse(token, state.tokenTtlSec)))
    }

    private fun substations(req: Request): Response {
        // Режим MALFORMED повертає обірваний JSON — перевірка обробки помилки парсингу.
        if (state.mode.value == FailureMode.MALFORMED) return reply(req, 200, """{"items":[{"id":1,"name":"ПС Пів""")
        val items = base.map { dto ->
            // Вимикач, відкритий оператором, знімає навантаження.
            val closed = state.breakers[dto.id] ?: true
            dto.copy(breakerClosed = closed, loadMw = if (closed) dto.loadMw else 0.0)
        }
        return reply(req, 200, gson.toJson(SubstationListResponse(items, items.size)))
    }

    /** Перевірка токена «сервером»: повертає сесію або готову відповідь 401. */
    private fun authorize(req: Request): Pair<ua.kpi.substation.pw03.domain.Session?, Response?> {
        val header = req.header("Authorization")
        val token = header?.removePrefix("Bearer ")?.takeIf { header.startsWith("Bearer ") }
            ?: return null to reply(req, 401, """{"error":"missing_token"}""")
        return when (val v = JwtCodec.verify(token, clock())) {
            is JwtCodec.Verdict.Ok -> v.session to null
            JwtCodec.Verdict.Expired -> null to reply(req, 401, """{"error":"token_expired"}""")
            JwtCodec.Verdict.Invalid -> null to reply(req, 401, """{"error":"invalid_token"}""")
        }
    }

    private fun idOf(path: String) = path.split("/")[1].toInt()

    private fun telemetry(req: Request, path: String): Response {
        val (_, denied) = authorize(req); if (denied != null) return denied
        val id = idOf(path)
        val s = base.firstOrNull { it.id == id } ?: return reply(req, 404, """{"error":"no_substation"}""")
        // Невелике детерміноване «коливання» показників залежно від номера запиту.
        val k = state.requestCounter.get() % 7 - 3
        val closed = state.breakers[id] ?: true
        val dto = TelemetryDto(id, s.voltageKv!! * (1 + k * 0.002), if (closed) s.loadMw!! * 1000 / (1.732 * s.voltageKv) + k * 3 else 0.0,
            s.transformerTempC!! + k * 0.4, 50.0 + k * 0.01, java.time.Instant.ofEpochMilli(clock()).toString())
        return reply(req, 200, gson.toJson(dto))
    }

    private fun breaker(req: Request, path: String): Response {
        val (session, denied) = authorize(req); if (denied != null) return denied
        if (session!!.role != Role.OPERATOR) return reply(req, 403, """{"error":"forbidden_role"}""")
        val cmd = gson.fromJson(Buffer().also { req.body?.writeTo(it) }.readUtf8(), BreakerCommand::class.java)
        val id = idOf(path)
        state.breakers[id] = cmd.closed
        return reply(req, 200, gson.toJson(BreakerResponse(id, cmd.closed)))
    }

    /** Формує HTTP-відповідь і зберігає її тіло для відображення «сирого» JSON в UI. */
    private fun reply(req: Request, code: Int, body: String): Response {
        state.publish("HTTP $code\n$body")
        return Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(code)
            .message(if (code in 200..299) "OK" else "Error").body(body.toResponseBody(json)).build()
    }
}
