package ua.kpi.substation.pw03

import com.google.gson.JsonSyntaxException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import ua.kpi.substation.pw03.data.repo.*
import ua.kpi.substation.pw03.domain.*
import java.net.SocketTimeoutException
import java.net.UnknownHostException

@OptIn(ExperimentalCoroutinesApi::class)
class ErrorHandlingTest {
    @Test fun mapper_categorisesExceptions() {
        assertEquals(AppError.Unauthorized, ErrorMapper.map(httpError(401)))
        assertEquals(AppError.Forbidden, ErrorMapper.map(httpError(403)))
        assertEquals(AppError.NotFound, ErrorMapper.map(httpError(404)))
        assertEquals(500, (ErrorMapper.map(httpError(500)) as AppError.Server).code)
        assertEquals(418, (ErrorMapper.map(httpError(418)) as AppError.Http).code)
        assertEquals(AppError.Timeout, ErrorMapper.map(SocketTimeoutException()))
        assertEquals(AppError.NoNetwork, ErrorMapper.map(UnknownHostException()))
        assertTrue(ErrorMapper.map(JsonSyntaxException("x")) is AppError.Parse)
    }

    @Test fun transientFlag_onlyForTemporaryFailures() {
        assertTrue(AppError.Timeout.isTransient); assertTrue(AppError.NoNetwork.isTransient)
        assertTrue(AppError.Server(503).isTransient)
        assertFalse(AppError.Server(500).isTransient); assertFalse(AppError.Unauthorized.isTransient)
    }

    @Test fun userMessages_differPerHttpCode() {
        val texts = listOf(AppError.Unauthorized, AppError.Forbidden, AppError.NotFound, AppError.Server(500), AppError.Timeout, AppError.NoNetwork)
            .map { ErrorMessages.text(it) }
        assertEquals(texts.size, texts.toSet().size)
    }

    @Test fun retry_succeedsAfterTransientFailures_withBackoff() = runTest {
        val caller = newCaller(); var n = 0
        val attempts = mutableListOf<Int>()
        val r = caller.call("t", RetryPolicy(3, 100), { a, _ -> attempts += a }) {
            if (++n < 3) throw httpError(503) else "ok"
        }
        assertEquals("ok", r); assertEquals(listOf(1, 2, 3), attempts)
        assertEquals(300, currentTime) // пауза 100·1 + 100·2
        assertEquals(2, caller.errorLog.entries.value.size) // обидві невдалі спроби в журналі
    }

    @Test fun retry_givesUpAfterMaxAttempts() = runTest {
        val caller = newCaller(); var n = 0
        val e = runCatching { caller.call("t", RetryPolicy(3, 10)) { n++; throw SocketTimeoutException() } }.exceptionOrNull() as AppException
        assertEquals(AppError.Timeout, e.error); assertEquals(3, n)
    }

    @Test fun retry_notAppliedToPermanentErrors() = runTest {
        var n = 0
        val e = runCatching { newCaller().call("t", RetryPolicy(3, 10)) { n++; throw httpError(401) } }.exceptionOrNull() as AppException
        assertEquals(AppError.Unauthorized, e.error); assertEquals(1, n)
    }

    @Test fun offline_failsBeforeRequest() = runTest {
        var called = false
        val e = runCatching { newCaller(online = { false }).call("t") { called = true } }.exceptionOrNull() as AppException
        assertEquals(AppError.NoNetwork, e.error); assertFalse(called)
    }
}
