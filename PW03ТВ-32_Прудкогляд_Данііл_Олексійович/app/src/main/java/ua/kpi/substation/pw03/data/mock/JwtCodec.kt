package ua.kpi.substation.pw03.data.mock

import com.google.gson.JsonParser
import ua.kpi.substation.pw03.domain.Role
import ua.kpi.substation.pw03.domain.Session
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Кодек тестового JWT: header.payload.signature (кожна частина — Base64URL).
 *  - issue()  — використовує «сервер» (мок), підписує токен HMAC-SHA256 тестовим секретом;
 *  - verify() — перевірка підпису та терміну дії на «сервері»;
 *  - decode() — клієнт лише ЧИТАЄ payload (роль, термін дії), підпис клієнт не перевіряє.
 * Секрет — навчальний, реальних ключів у проєкті немає.
 */
object JwtCodec {
    private const val TEST_SECRET = "pw03-test-secret-not-real"
    private val enc = Base64.getUrlEncoder().withoutPadding()
    private val dec = Base64.getUrlDecoder()

    private fun b64(s: String) = enc.encodeToString(s.toByteArray(Charsets.UTF_8))
    private fun sign(data: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(TEST_SECRET.toByteArray(), "HmacSHA256"))
        return enc.encodeToString(mac.doFinal(data.toByteArray()))
    }

    /** Створює токен із claim-ами sub, role, iat, exp (час у секундах Unix). */
    fun issue(username: String, role: Role, nowMs: Long, ttlSec: Long): String {
        val header = b64("""{"alg":"HS256","typ":"JWT"}""")
        val iat = nowMs / 1000
        val payload = b64("""{"sub":"$username","role":"${role.name}","iat":$iat,"exp":${iat + ttlSec}}""")
        return "$header.$payload.${sign("$header.$payload")}"
    }

    /** Розбирає payload у Session; для некоректного токена повертає null. */
    fun decode(token: String): Session? {
        return try {
        val parts = token.split(".")
        require(parts.size == 3)
        val json = JsonParser.parseString(String(dec.decode(parts[1]), Charsets.UTF_8)).asJsonObject
        Session(
            username = json["sub"].asString,
            role = Role.from(json["role"].asString) ?: return null,
            expiresAtMs = json["exp"].asLong * 1000,
            token = token
        )
        } catch (e: Exception) { null }
    }

    /** Результат перевірки токена «сервером». */
    sealed interface Verdict { data class Ok(val session: Session) : Verdict; data object Invalid : Verdict; data object Expired : Verdict }

    fun verify(token: String, nowMs: Long): Verdict {
        val parts = token.split(".")
        if (parts.size != 3 || sign("${parts[0]}.${parts[1]}") != parts[2]) return Verdict.Invalid
        val s = decode(token) ?: return Verdict.Invalid
        return if (s.isExpired(nowMs)) Verdict.Expired else Verdict.Ok(s)
    }
}
