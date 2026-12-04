package ua.kpi.substation.pw06

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test
import ua.kpi.substation.pw06.ui.sections

/** UI-тести навігації: стартове меню з 7 розділами, перехід у розділ і повернення кнопкою «Назад». */
class MenuAndNavigationTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun menuShowsTitle() {
        rule.onNodeWithText("Substation PW6").assertIsDisplayed()
        rule.onNodeWithTag("menuList").assertIsDisplayed()
    }

    @Test fun menuContainsAllSevenSections() {
        // Кількість елементів меню збігається з кількістю занять (21–27).
        assert(sections.size == 7)
        sections.forEach { s -> rule.onNodeWithTag("menu_${s.route}").performScrollTo().assertExists() }
    }

    @Test fun everySectionOpensAndReturnsToMenu() {
        sections.forEach { s ->
            rule.onNodeWithTag("menu_${s.route}").performScrollTo().performClick()
            rule.onNodeWithTag("back").assertIsDisplayed()      // у розділі є кнопка «Назад»
            rule.onNodeWithTag("back").performClick()
            rule.onNodeWithTag("menuList").assertIsDisplayed()   // повернулись у меню
        }
    }
}
