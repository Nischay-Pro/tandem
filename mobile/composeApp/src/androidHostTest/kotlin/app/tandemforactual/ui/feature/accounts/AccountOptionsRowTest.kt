package app.tandemforactual.ui.feature.accounts

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AccountOptionsRowTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var opened = 0

    private fun show(closed: Boolean) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                AccountOptionsRow(closed) { opened++ }
            }
        }
    }

    @Test
    fun anOpenAccountOffersToCloseIt() {
        show(closed = false)

        composeTestRule.onNodeWithText("Close account", substring = true).assertExists()
        composeTestRule.onNodeWithText("Reopen account", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("Account options", substring = true).performClick()
        assertEquals(1, opened)
    }

    @Test
    fun aClosedAccountOffersToReopenIt() {
        show(closed = true)

        composeTestRule.onNodeWithText("Reopen account", substring = true).assertExists()
        composeTestRule.onNodeWithText("Close account", substring = true).assertDoesNotExist()
    }
}
