package ua.kpi.substation.pw06

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import ua.kpi.substation.pw06.data.AnimationViewModel
import ua.kpi.substation.pw06.logic.SelfCheck

/** Потік станів ViewModel перевіряється на віртуальному часі (без реальних затримок). */
@OptIn(ExperimentalCoroutinesApi::class)
class AnimationViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun `початкова історія заповнена`() = runTest(dispatcher) {
        val vm = AnimationViewModel()
        assertEquals(8, vm.state.value.tempHistory.size)
        vm.viewModelScope.cancel()
    }

    @Test fun `лічильник зростає кожні 1,2 с та історія обмежена 30 точками`() = runTest(dispatcher) {
        val vm = AnimationViewModel()
        val start = vm.state.value.tick
        advanceTimeBy(1300); assertEquals(start + 1, vm.state.value.tick)
        advanceTimeBy(1200 * 40); assertEquals(30, vm.state.value.tempHistory.size)
        vm.viewModelScope.cancel()
    }

    @Test fun `пауза зупиняє оновлення`() = runTest(dispatcher) {
        val vm = AnimationViewModel()
        vm.togglePause(); val t = vm.state.value.tick
        advanceTimeBy(5000); assertEquals(t, vm.state.value.tick)
        vm.togglePause(); advanceTimeBy(1300); assertTrue(vm.state.value.tick > t)
        vm.viewModelScope.cancel()
    }

    @Test fun `піковий режим піднімає температуру, охолодження знижує`() = runTest(dispatcher) {
        val vm = AnimationViewModel()
        vm.togglePause()
        repeat(4) { vm.peak() }
        val hot = vm.state.value.tempC
        repeat(4) { vm.cool() }
        assertTrue(vm.state.value.tempC < hot)
        vm.viewModelScope.cancel()
    }

    @Test fun `самоперевірка в застосунку проходить повністю`() {
        val r = SelfCheck.run()
        assertTrue(r.filterNot { it.passed }.toString(), r.all { it.passed })
    }
}
