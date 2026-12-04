package ua.kpi.substation.pw03.data.remote

import com.google.gson.annotations.SerializedName
import ua.kpi.substation.pw03.domain.*

/**
 * DTO (Data Transfer Object) — точне відображення JSON. Усі поля nullable, бо Gson не вміє
 * перевіряти обов'язковість: відсутнє в JSON поле стане null. Валідацію виконує toDomain().
 */
data class SubstationDto(
    val id: Int?,
    val name: String?,
    @SerializedName("voltage_kv") val voltageKv: Int?,
    @SerializedName("load_mw") val loadMw: Double?,
    @SerializedName("capacity_mw") val capacityMw: Double?,
    @SerializedName("transformer_temp_c") val transformerTempC: Double?,
    @SerializedName("breaker_closed") val breakerClosed: Boolean?
) {
    /** DTO → доменна модель з перевіркою даних; некоректні дані дають AppError.Parse. */
    fun toDomain(): Substation {
        fun bad(msg: String): Nothing = throw AppException(AppError.Parse(msg))
        val id = id ?: bad("відсутнє поле id")
        val name = name?.takeIf { it.isNotBlank() } ?: bad("відсутня назва (id=$id)")
        val kv = voltageKv?.takeIf { it > 0 } ?: bad("некоректна напруга (id=$id)")
        val cap = capacityMw?.takeIf { it > 0 } ?: bad("некоректна потужність (id=$id)")
        val load = loadMw?.takeIf { it >= 0 } ?: bad("некоректне навантаження (id=$id)")
        return Substation(id, name, kv, load, cap, transformerTempC ?: 0.0, breakerClosed ?: true, Origin.REMOTE)
    }
}

/** Обгортка списку: {"items":[...],"total":N}. */
data class SubstationListResponse(val items: List<SubstationDto>?, val total: Int?)

data class TelemetryDto(
    @SerializedName("substation_id") val substationId: Int?,
    @SerializedName("voltage_kv") val voltageKv: Double?,
    @SerializedName("current_a") val currentA: Double?,
    @SerializedName("transformer_temp_c") val transformerTempC: Double?,
    @SerializedName("frequency_hz") val frequencyHz: Double?,
    val timestamp: String?
) {
    fun toDomain(): Telemetry {
        val id = substationId ?: throw AppException(AppError.Parse("телеметрія без substation_id"))
        return Telemetry(id, voltageKv ?: 0.0, currentA ?: 0.0, transformerTempC ?: 0.0, frequencyHz ?: 0.0, timestamp ?: "—")
    }
}

data class LoginRequest(val username: String, val password: String)
data class LoginResponse(val token: String?, @SerializedName("expires_in") val expiresIn: Long?)
data class BreakerCommand(val closed: Boolean)
data class BreakerResponse(@SerializedName("substation_id") val substationId: Int?, val closed: Boolean?)
