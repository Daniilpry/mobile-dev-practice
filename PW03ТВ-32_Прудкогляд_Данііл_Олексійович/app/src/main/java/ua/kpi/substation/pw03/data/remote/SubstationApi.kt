package ua.kpi.substation.pw03.data.remote

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

/**
 * Retrofit-інтерфейс REST API. Анотації описують HTTP-метод і шлях відносно базового URL,
 * а suspend-функції дозволяють викликати запити з корутин без колбеків. Gson-конвертер
 * автоматично перетворює JSON у DTO та назад. Реалізацію генерує Retrofit.
 */
interface SubstationApi {
    @GET("substations") suspend fun getSubstations(): SubstationListResponse

    /** Захищений ресурс: потрібен заголовок Authorization (його додає AuthInterceptor). */
    @GET("substations/{id}/telemetry") suspend fun getTelemetry(@Path("id") id: Int): TelemetryDto

    @POST("auth/login") suspend fun login(@Body body: LoginRequest): LoginResponse

    /** Захищена команда: лише роль OPERATOR. */
    @POST("substations/{id}/breaker") suspend fun setBreaker(@Path("id") id: Int, @Body body: BreakerCommand): BreakerResponse
}
