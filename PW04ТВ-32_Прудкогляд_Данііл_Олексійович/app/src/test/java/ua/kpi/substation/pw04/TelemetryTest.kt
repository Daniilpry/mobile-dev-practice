package ua.kpi.substation.pw04

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.kpi.substation.pw04.logic.AlarmLevel
import ua.kpi.substation.pw04.logic.SensorFailure
import ua.kpi.substation.pw04.logic.Snapshot
import ua.kpi.substation.pw04.logic.Telemetry
import ua.kpi.substation.pw04.logic.Telemetry.withRecovery
import ua.kpi.substation.pw04.logic.TelemetryPipeline

/** Тести обробки Flow: холодний потік, помилки catch/retry, combine, гарячий потік (ПЗ 13). */
@OptIn(ExperimentalCoroutinesApi::class)
class TelemetryTest {

    @Test fun sensorFlowEmitsOnVirtualTimeSchedule() = runTest {
        val values = Telemetry.sensorFlow("U", 100) { it.toDouble() }.take(3).toList()
        assertEquals(listOf(0.0, 1.0, 2.0), values)
        assertEquals(300, currentTime) // три такти по 100 мс
    }

    @Test fun sensorFailureIsCaughtByCatchOperator() = runTest {
        var caught: Throwable? = null
        val out = Telemetry.sensorFlow("T", 10, shouldFail = { true }) { 1.0 }
            .catch { caught = it }.toList()
        assertTrue(out.isEmpty())
        assertTrue(caught is SensorFailure)
        assertEquals("Збій датчика «T»", caught?.message)
    }

    @Test fun withRecoveryRetriesAfterFailureAndContinues() = runTest {
        var calls = 0
        val failures = mutableListOf<Long>()
        // Перший такт — збій, потім потік має відновитись і видати значення
        val v = Telemetry.sensorFlow("U", 10, shouldFail = { calls++ == 0 }) { 42.0 }
            .withRecovery(100) { _, attempt -> failures += attempt }
            .first()
        assertEquals(42.0, v, 0.0)
        assertEquals(listOf(1L), failures)
        assertEquals(10 + 100 + 10, currentTime) // такт → збій → пауза → такт
    }

    @Test fun classifyLevels() {
        assertEquals(AlarmLevel.NORMAL, Telemetry.classify(110.0, 60.0))
        assertEquals(AlarmLevel.WARNING, Telemetry.classify(110.0, 80.0))
        assertEquals(AlarmLevel.WARNING, Telemetry.classify(116.0, 60.0)) // +5,5 %
        assertEquals(AlarmLevel.ALARM, Telemetry.classify(110.0, 95.0))
        assertEquals(AlarmLevel.ALARM, Telemetry.classify(98.0, 60.0)) // -10,9 %
    }

    @Test fun snapshotApparentPower() {
        val s = Snapshot(110.0, 100.0, 60.0)
        assertEquals(19.05, s.apparentMva, 0.01) // √3·110·100/1000
    }

    @Test fun pipelineCombinesThreeSensorsAndRecoversFromFailure() = runTest {
        val events = mutableListOf<String>()
        val p = TelemetryPipeline(periodMs = 100, retryDelayMs = 200, onEvent = { events += it })
        val got = mutableListOf<Snapshot>()
        backgroundScope.launch { p.snapshots(backgroundScope).collect { got += it } }

        advanceTimeBy(1050)
        val before = got.size
        assertTrue("очікували >=5 знімків, є $before", before >= 5)
        assertTrue(got.all { it.voltageKv in 100.0..120.0 && it.tempC in 30.0..100.0 })

        p.injectTemperatureFailure()
        advanceTimeBy(1500)
        assertTrue("має бути повідомлення про збій", events.any { it.contains("Збій датчика «T»") })
        assertTrue("після збою потік продовжив роботу", got.size > before + 5)
    }

    @Test fun hotVoltageFlowKeepsGeneratingWithoutNewCollectorRestart() = runTest {
        val p = TelemetryPipeline(periodMs = 100)
        val a = mutableListOf<Snapshot>()
        val job = backgroundScope.launch { p.snapshots(backgroundScope).collect { a += it } }
        advanceTimeBy(500)
        job.cancel() // скасування збору
        val n = a.size
        advanceTimeBy(500)
        assertEquals(n, a.size) // після cancel нових знімків не надходить
        assertTrue(n >= 3)
    }
}
