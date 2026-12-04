package ua.kpi.substation.rgr

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import ua.kpi.substation.rgr.data.local.EventEntity
import ua.kpi.substation.rgr.data.repo.EventFilter
import ua.kpi.substation.rgr.domain.DeviceId
import ua.kpi.substation.rgr.domain.EventCategory
import ua.kpi.substation.rgr.domain.InterlockLogic
import ua.kpi.substation.rgr.domain.Severity
import ua.kpi.substation.rgr.domain.SubstationConfig
import ua.kpi.substation.rgr.domain.SubstationSimulator
import ua.kpi.substation.rgr.domain.SwitchgearState
import ua.kpi.substation.rgr.ui.AutomationUiState
import ua.kpi.substation.rgr.ui.ControlUiState
import ua.kpi.substation.rgr.ui.MonitoringUiState
import ua.kpi.substation.rgr.ui.PendingCommand
import ua.kpi.substation.rgr.ui.screens.AutomationScreen
import ua.kpi.substation.rgr.ui.screens.ControlScreen
import ua.kpi.substation.rgr.ui.screens.EventsScreen
import ua.kpi.substation.rgr.ui.screens.MonitoringScreen
import ua.kpi.substation.rgr.ui.theme.SubstationTheme

/** UI-тести екранів Compose зі статичним станом (без репозиторію). */
@RunWith(AndroidJUnit4::class)
class SubstationUiTest {
    @get:Rule val rule = createComposeRule()

    private val sw = SwitchgearState(SubstationConfig.normalPositions)
    private val tel = SubstationSimulator(hourOf = { 12.0 }, noise = false).step(0)

    @Test
    fun monitoringShowsSectionsAndTransformers() {
        rule.setContent { SubstationTheme { MonitoringScreen(MonitoringUiState(tel, listOf(tel))) } }
        rule.onNodeWithText("Секція С1 10 кВ", substring = true).assertIsDisplayed()
        rule.onNodeWithTag("monitoring").performScrollToNode(androidx.compose.ui.test.hasText("Трансформатор Т2", substring = true))
        rule.onNodeWithText("Трансформатор Т2", substring = true).assertIsDisplayed()
    }

    @Test
    fun controlButtonOpensConfirmation() {
        var requested: DeviceId? = null
        var confirmed = false
        rule.setContent {
            SubstationTheme {
                val pending = requested?.let { PendingCommand(it, false, InterlockLogic.check(sw, it, false)) }
                ControlScreen(ControlUiState(sw, tel, InterlockLogic.allowedActions(sw), pending), { requested = it }, { confirmed = true }, {})
            }
        }
        rule.onNodeWithTag("control").performScrollToNode(hasTestTag("btn_QF1"))
        rule.onNodeWithTag("btn_QF1").performClick()
        assertEquals(DeviceId.QF1, requested)
    }

    @Test
    fun confirmationDialogSendsCommand() {
        var confirmed = false
        val pending = PendingCommand(DeviceId.QF1, false, InterlockLogic.check(sw, DeviceId.QF1, false))
        rule.setContent {
            SubstationTheme { ControlScreen(ControlUiState(sw, tel, InterlockLogic.allowedActions(sw), pending), {}, { confirmed = true }, {}) }
        }
        rule.onNodeWithTag("confirm").assertIsEnabled().performClick()
        assertTrue(confirmed)
    }

    @Test
    fun forbiddenCommandCannotBeConfirmed() {
        val pending = PendingCommand(DeviceId.QS1, false, InterlockLogic.check(sw, DeviceId.QS1, false))
        rule.setContent {
            SubstationTheme { ControlScreen(ControlUiState(sw, tel, InterlockLogic.allowedActions(sw), pending), {}, {}, {}) }
        }
        rule.onNodeWithTag("confirm").assertIsNotEnabled()
    }

    @Test
    fun saveButtonEnabledOnlyForChangedSettings() {
        rule.setContent { SubstationTheme { AutomationScreen(AutomationUiState(), {}, {}, {}, {}, { _, _ -> }) } }
        rule.onNodeWithTag("automation").performScrollToNode(hasTestTag("saveSettings"))
        rule.onNodeWithTag("saveSettings").assertIsNotEnabled()
    }

    @Test
    fun eventsSearchAndAcknowledge() {
        var query = ""
        var acked = -1L
        val events = listOf(EventEntity(7, 0, Severity.ALARM, EventCategory.ALARM, "W1_LOST", "Зникнення напруги на лінії W1 110 кВ"))
        rule.setContent {
            SubstationTheme { EventsScreen(events, EventFilter(), { query = it }, {}, {}, {}, {}, { acked = it }, {}) }
        }
        rule.onNodeWithText("Зникнення напруги", substring = true).assertIsDisplayed()
        rule.onNodeWithTag("search").performTextInput("W1")
        assertEquals("W1", query)
        rule.onNodeWithText("Квитувати").performClick()
        assertEquals(7L, acked)
    }
}
