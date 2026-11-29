package app.tandemforactual.ui.core.ui

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ActivitySearchInputSemanticsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun searchInputUsesItsPlaceholderAsItsAccessibleName() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ActivitySearchInput(value = "", onValueChange = {}, placeholder = "Search icons")
            }
        }

        composeTestRule.onNodeWithContentDescription("Search icons").assertExists()
    }

    @Test
    fun defaultPlaceholderIsLocalizedAndClearButtonHasAnAccessibleName() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ActivitySearchInput(value = "coffee", onValueChange = {})
            }
        }

        composeTestRule.onNodeWithContentDescription("Payee, account, category or amount").assertExists()
        composeTestRule.onNodeWithContentDescription("Clear search").assertExists()
    }
}
