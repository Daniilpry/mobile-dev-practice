package ua.kpi.substation.rgr.data.remote

import com.google.gson.Gson
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import ua.kpi.substation.rgr.domain.DeviceId
import ua.kpi.substation.rgr.domain.InterlockLogic
import ua.kpi.substation.rgr.domain.Scenario
import ua.kpi.substation.rgr.domain.SubstationSimulator
import ua.kpi.substation.rgr.domain.SwitchgearState
import ua.kpi.substation.rgr.domain.Telemetry
import java.io.IOException
import java.util.concurrent.TimeUnit

// ---------------- DTO обміну з SCADA-сервером ----------------
data class SwitchgearDto(val positions: Map<String, Boolean>, val taps: List<Int>) {
    fun toDomain() = SwitchgearState(positions.mapNotNull { (k, v) -> DeviceId.fromLabel(k)?.let { it to v } }.toMap(), taps)
}
data class CommandRequest(val close: Boolean)
data class TapRequest(val tap: Int)
data class CommandResponse(val ok: Boolean, val message: String)

/** REST API SCADA-сервера підстанції (Retrofit). */
interface ScadaApi {
    @GET("api/telemetry")
    suspend fun telemetry(): Telemetry

    @GET("api/switchgear")
    suspend fun switchgear(): SwitchgearDto

    @POST("api/switchgear/{device}")
    suspend fun switchDevice(@Path("device") device: String, @Body body: CommandRequest): CommandResponse

    @POST("api/transformers/{id}/tap")
    suspend fun setTap(@Path("id") transformer: Int, @Body body: TapRequest): CommandResponse

    @POST("api/simulation")
    suspend fun setScenario(@Body scenario: Scenario): CommandResponse

    companion object {
        const val BASE_URL = "https://scada.substation.local/"

        fun create(mock: MockScadaInterceptor): ScadaApi {
            val client = OkHttpClient.Builder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(5, TimeUnit.SECONDS)
                .addInterceptor(mock)       // мок стоїть останнім і не виконує реальних запитів
                .build()
            return Retrofit.Builder().baseUrl(BASE_URL).client(client)
                .addConverterFactory(GsonConverterFactory.create()).build()
                .create(ScadaApi::class.java)
        }
    }
}

/**
 * Локальний мок SCADA-сервера у вигляді OkHttp Interceptor: chain.proceed() не викликається,
 * відповідь (JSON, HTTP-код) формує імітаційна модель [SubstationSimulator]. Сервер повторно
 * перевіряє оперативні блокування (409 Conflict), а режим «втрата зв'язку» кидає IOException,
 * як справжній OkHttp при недоступному хості.
 */
class MockScadaInterceptor(
    private val simulator: SubstationSimulator = SubstationSimulator(),
    private val clock: () -> Long = System::currentTimeMillis,
    private val latencyMs: Long = 60
) : Interceptor {
    private val gson = Gson()
    private val json = "application/json; charset=utf-8".toMediaType()

    override fun intercept(chain: Interceptor.Chain): Response = synchronized(this) {
        val req = chain.request()
        val path = req.url.encodedPath.removePrefix("/api/")
        if (latencyMs > 0) Thread.sleep(latencyMs)
        if (simulator.scenario.linkFailure && path != "simulation")
            throw IOException("Немає зв'язку з SCADA-сервером підстанції")

        return when {
            req.method == "GET" && path == "telemetry" -> reply(req, 200, gson.toJson(simulator.step(clock())))
            req.method == "GET" && path == "switchgear" -> reply(req, 200, gson.toJson(dto()))
            req.method == "POST" && path.startsWith("switchgear/") -> switchDevice(req, path.removePrefix("switchgear/"))
            req.method == "POST" && Regex("transformers/[12]/tap").matches(path) -> setTap(req, path.split('/')[1].toInt())
            req.method == "POST" && path == "simulation" -> {
                simulator.setScenario(gson.fromJson(body(req), Scenario::class.java))
                reply(req, 200, gson.toJson(CommandResponse(true, "Сценарій застосовано")))
            }
            else -> reply(req, 404, gson.toJson(CommandResponse(false, "not_found")))
        }
    }

    private fun dto() = SwitchgearDto(simulator.switchgear.positions.mapKeys { it.key.label }, simulator.switchgear.taps)

    private fun switchDevice(req: Request, label: String): Response {
        val device = DeviceId.fromLabel(label) ?: return reply(req, 404, gson.toJson(CommandResponse(false, "Невідомий апарат $label")))
        val cmd = gson.fromJson(body(req), CommandRequest::class.java)
        val check = InterlockLogic.check(simulator.switchgear, device, cmd.close)
        if (!check.allowed) return reply(req, 409, gson.toJson(CommandResponse(false, check.reason)))
        simulator.applySwitch(device, cmd.close)
        return reply(req, 200, gson.toJson(CommandResponse(true, "${device.label} ${if (cmd.close) "увімкнено" else "вимкнено"}")))
    }

    private fun setTap(req: Request, t: Int): Response {
        val tap = gson.fromJson(body(req), TapRequest::class.java).tap
        if (tap !in -9..9) return reply(req, 422, gson.toJson(CommandResponse(false, "Відпайка $tap поза діапазоном ±9")))
        simulator.setTap(t, tap)
        return reply(req, 200, gson.toJson(CommandResponse(true, "РПН Т$t: відпайка $tap")))
    }

    private fun body(req: Request) = Buffer().also { req.body?.writeTo(it) }.readUtf8()

    private fun reply(req: Request, code: Int, body: String) = Response.Builder()
        .request(req).protocol(Protocol.HTTP_1_1).code(code).message(if (code == 200) "OK" else "Error")
        .body(body.toResponseBody(json)).build()
}
