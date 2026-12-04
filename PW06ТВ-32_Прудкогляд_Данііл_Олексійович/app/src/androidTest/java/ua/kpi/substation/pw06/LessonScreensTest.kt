package ua.kpi.substation.pw06

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.semantics.getOrNull
import org.junit.Rule
import org.junit.Test

/** Допоміжна функція: відкриває розділ меню за тегом. */
private fun ComposeTestRule.open(route: String) {
    onNodeWithTag("menu_$route").performScrollTo().performClick()
}

/** UI-тести окремих розділів із перевіркою взаємодії користувача (кліки, введення тексту, асинхронні оновлення). */
class LessonScreensTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun lesson21_pauseButtonTogglesLabel() {
        rule.open("l21")
        rule.onNodeWithTag("pauseBtn").performScrollTo().assertTextContains("Пауза")
        rule.onNodeWithTag("pauseBtn").performClick()
        rule.onNodeWithTag("pauseBtn").assertTextContains("Продовжити")
    }

    @Test fun lesson21_peakModeShowsAlarmBanner() {
        rule.open("l21")
        repeat(4) { rule.onNodeWithTag("peakBtn").performScrollTo().performClick() }
        // Аварійний банер з'являється асинхронно (анімований AnimatedVisibility) — чекаємо на нього.
        rule.waitUntil(5_000) { rule.onAllNodesWithTagCount("alarmBanner") > 0 }
        rule.onNodeWithTag("statusText").performScrollTo().assertExists()
    }

    @Test fun lesson22_addFormRejectsImpossibleTemperature() {
        rule.open("l22")
        rule.onNodeWithTag("btnForm").performClick()
        rule.onNodeWithTag("fU").performTextInput("110")
        rule.onNodeWithTag("fI").performTextInput("200")
        rule.onNodeWithTag("fT").performTextInput("500")     // неможлива температура
        rule.onNodeWithTag("fP").performTextInput("10")
        rule.onNodeWithTag("btnAdd").performScrollTo().performClick()
        rule.onNodeWithTag("formError").assertTextContains("температура поза діапазоном", substring = true)
    }

    @Test fun lesson22_addValidRecordSavesToFile() {
        rule.open("l22")
        rule.waitUntil(5_000) { rule.onAllNodesWithTagCount("count") > 0 }
        rule.onNodeWithTag("btnForm").performClick()
        rule.onNodeWithTag("fU").performTextInput("110.5")
        rule.onNodeWithTag("fI").performTextInput("210")
        rule.onNodeWithTag("fT").performTextInput("66.5")
        rule.onNodeWithTag("fP").performTextInput("12.5")
        rule.onNodeWithTag("btnAdd").performScrollTo().performClick()
        rule.waitUntil(5_000) { rule.onNodeTextContains("message", "збережено у measurements.csv") }
    }

    @Test fun lesson22_formatSwitchAndFilterWork() {
        rule.open("l22")
        rule.onNodeWithTag("fmt_JSON").performClick()
        rule.onNodeWithTag("cls_110").performScrollTo().performClick()
        rule.onNodeWithTag("count").performScrollTo().assertExists()
        rule.onNodeWithTag("cls_110").performClick()   // зняти фільтр
    }

    @Test fun lesson24_generatesPdf() {
        rule.open("l24")
        rule.onNodeWithTag("btnGenerate").performClick()
        rule.waitUntil(15_000) { rule.onAllNodesWithTagCount("pdfName") > 0 }
        rule.onNodeWithTag("pdfInfo").performScrollTo().assertTextContains("сторінок", substring = true)
    }

    @Test fun lesson25_selfCheckAllPassed() {
        rule.open("l25")
        rule.onNodeWithTag("btnSelfCheck").performScrollTo().performClick()
        rule.onNodeWithTag("selfCheckSummary").performScrollTo().assertTextEquals("Пройдено: 8 із 8")
    }

    @Test fun lesson26_resourceMetersAppear() {
        rule.open("l26")
        rule.waitUntil(8_000) { rule.onAllNodesWithTagCount("meterBattery") > 0 }
        listOf("meterRam", "meterStorage", "meterNetwork").forEach { rule.onNodeWithTag(it).performScrollTo().assertExists() }
    }

    @Test fun lesson27_showsBuildInfoAndSlides() {
        rule.open("l27")
        rule.onNodeWithTag("bi_Версія").performScrollTo().assertTextContains("1.2.0", substring = true)
        rule.onNodeWithTag("slides").performScrollTo().assertIsDisplayed()
    }
}

// --- невеликі допоміжні розширення, щоб не залежати від експериментальних API ---
private fun ComposeTestRule.onAllNodesWithTagCount(tag: String): Int =
    onAllNodes(androidx.compose.ui.test.hasTestTag(tag)).fetchSemanticsNodes().size

private fun ComposeTestRule.onNodeTextContains(tag: String, part: String): Boolean =
    onAllNodes(androidx.compose.ui.test.hasTestTag(tag)).fetchSemanticsNodes().any { n ->
        n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.any { it.text.contains(part) } == true
    }
