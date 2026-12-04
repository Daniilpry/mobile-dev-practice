package ua.kpi.substation.pw04

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.kpi.substation.pw04.data.SampleData
import ua.kpi.substation.pw04.data.SubState
import ua.kpi.substation.pw04.logic.FilterCriteria
import ua.kpi.substation.pw04.logic.SortField
import ua.kpi.substation.pw04.logic.SubstationFilter

/** Тести фільтрації, сортування, пошуку та групування (ПЗ 14–15). */
class SubstationFilterTest {
    private val all = SampleData.substations

    @Test fun emptyCriteriaReturnsAllSortedByName() {
        val r = SubstationFilter.apply(all, FilterCriteria())
        assertEquals(all.size, r.size)
        assertEquals(r.map { it.name }.sorted(), r.map { it.name })
    }

    @Test fun searchIsCaseInsensitiveAndTrimmed() {
        val r = SubstationFilter.apply(all, FilterCriteria(query = "  дарниця "))
        assertEquals(listOf("ПС «Дарниця»"), r.map { it.name })
    }

    @Test fun searchMatchesKindAndDescription() {
        assertTrue(SubstationFilter.apply(all, FilterCriteria(query = "магістральна")).all { it.voltageKv >= 330 })
        assertEquals(1, SubstationFilter.apply(all, FilterCriteria(query = "заміна силового")).size)
    }

    @Test fun searchWithNoMatchGivesEmptyList() {
        assertTrue(SubstationFilter.apply(all, FilterCriteria(query = "xyz-немає")).isEmpty())
    }

    @Test fun filterByStateMultiSelect() {
        val r = SubstationFilter.apply(all, FilterCriteria(states = setOf(SubState.ALARM, SubState.OFFLINE)))
        assertEquals(2, r.size)
        assertTrue(r.all { it.state == SubState.ALARM || it.state == SubState.OFFLINE })
    }

    @Test fun filterByVoltageAndMinPowerCombine() {
        val r = SubstationFilter.apply(all, FilterCriteria(voltages = setOf(110), minPowerMva = 80))
        assertTrue(r.isNotEmpty())
        assertTrue(r.all { it.voltageKv == 110 && it.powerMva >= 80 })
    }

    @Test fun sortByLoadDescending() {
        val r = SubstationFilter.apply(all, FilterCriteria(sortField = SortField.LOAD, ascending = false))
        assertEquals(r.map { it.loadPercent }.sortedDescending(), r.map { it.loadPercent })
        assertEquals("ПС «Печерська»", r.first().name) // 97 % — найвище навантаження
    }

    @Test fun sortByVoltageAscendingIsStableByName() {
        val r = SubstationFilter.apply(all, FilterCriteria(sortField = SortField.VOLTAGE))
        assertEquals(35, r.first().voltageKv)
        val g35 = r.filter { it.voltageKv == 35 }.map { it.name }
        assertEquals(g35.sorted(), g35)
    }

    @Test fun filterAndSortTogether() {
        val c = FilterCriteria(states = setOf(SubState.NORMAL), sortField = SortField.POWER, ascending = false)
        val r = SubstationFilter.apply(all, c)
        assertTrue(r.all { it.state == SubState.NORMAL })
        assertEquals("ПС «Північна»", r.first().name)
    }

    @Test fun isActiveReflectsFilters() {
        assertTrue(!FilterCriteria().isActive)
        assertTrue(FilterCriteria(query = "а").isActive)
        assertTrue(!FilterCriteria(sortField = SortField.LOAD).isActive)
    }

    @Test fun groupByVoltageUsesDescendingKeys() {
        val g = SubstationFilter.groupByVoltage(all)
        assertEquals(listOf(330, 110, 35), g.keys.toList())
        assertEquals(all.size, g.values.sumOf { it.size })
    }

    @Test fun indexByIdGivesMap() {
        val m = SubstationFilter.indexById(all)
        assertEquals("ПС «Північна»", m[1]?.name)
        assertEquals(null, m[999])
    }
}
