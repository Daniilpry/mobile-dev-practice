package ua.kpi.substation.pw03

import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import ua.kpi.substation.pw03.data.repo.*
import ua.kpi.substation.pw03.domain.*
import java.net.SocketTimeoutException

class RepositoryTest {
    private fun repo(remote: FakeRemote = FakeRemote()) = SubstationRepository(remote, newLocal(), newCaller())

    @Test fun refresh_loadsRemoteAndKeepsLocalRecords() = runTest {
        val r = repo()
        assertNull(r.add("Локальна", "110", "10", "50"))
        assertEquals(2, r.refresh().size)
        val all = r.items.let { (it as kotlinx.coroutines.flow.StateFlow).value }
        assertEquals(3, all.size)
        assertEquals(1, all.count { it.origin == Origin.LOCAL })
    }

    @Test fun refresh_failure_keepsCache() = runTest {
        val remote = FakeRemote(); val r = repo(remote)
        r.refresh()
        remote.failures += SocketTimeoutException()
        val e = runCatching { r.refresh() }.exceptionOrNull() as AppException
        assertEquals(AppError.Timeout, e.error)
        assertTrue(r.hasCache()); assertEquals(2, r.cachedRemote().size)
    }

    @Test fun refresh_withRetry_recoversFrom503() = runTest {
        val remote = FakeRemote(); remote.failures += httpError(503); remote.failures += httpError(503)
        assertEquals(2, repo(remote).refresh(RetryPolicy(3, 10)).size); assertEquals(3, remote.calls)
    }

    @Test fun refresh_badJsonData_isParseError() = runTest {
        val remote = FakeRemote(); remote.list = listOf(SubstationDtoBad)
        val e = runCatching { repo(remote).refresh() }.exceptionOrNull() as AppException
        assertTrue(e.error is AppError.Parse)
    }

    @Test fun add_validation() {
        val r = repo()
        assertNotNull(r.add("", "110", "1", "2")); assertNotNull(r.add("x", "abc", "1", "2"))
        assertNotNull(r.add("x", "110", "-1", "2")); assertNotNull(r.add("x", "110", "1", "0"))
        assertNull(r.add("x", "110", "1,5", "2,5"))
    }

    @Test fun crud_updateDeleteRules() = runTest {
        val r = repo(); r.refresh(); r.add("Л", "35", "5", "10")
        assertNull(r.updateLoad(1, "77")); assertNotNull(r.updateLoad(1, "-3"))
        assertNotNull(r.delete(1))        // запис сервера видаляти не можна
        assertNull(r.delete(1000)); assertNotNull(r.delete(1000))
    }

    @Test fun stats_and_search() {
        val list = listOf(
            Substation(1, "Північна", 110, 50.0, 100.0, 50.0, true, Origin.REMOTE),
            Substation(2, "Південна", 110, 150.0, 100.0, 50.0, true, Origin.REMOTE))
        val st = SubstationRepository.stats(list)
        assertEquals(200.0, st.totalLoadMw, 0.001); assertEquals(100.0, st.avgLoadPercent, 0.001); assertEquals(1, st.overloaded)
        assertEquals(1, SubstationRepository.search(list, "північ").size)
        assertEquals(2, SubstationRepository.search(list, " ").size)
    }
}

private val SubstationDtoBad = ua.kpi.substation.pw03.data.remote.SubstationDto(1, "x", 110, 1.0, -1.0, 1.0, true)
