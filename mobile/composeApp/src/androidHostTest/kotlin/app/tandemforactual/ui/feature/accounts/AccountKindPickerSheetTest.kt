package app.tandemforactual.ui.feature.accounts

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class AccountKindPickerSheetTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun theTypeListOpensAsASheetWithItsOwnTitleAndSearch() {
        var chosen = AccountKind.BANK
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                AccountKindPicker(chosen, suggested = false) { chosen = it }
            }
        }

        composeTestRule.onAllNodesWithText("Type").assertCountEquals(1)
        composeTestRule.onNodeWithText("Type").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onAllNodesWithText("Type").assertCountEquals(2)
        composeTestRule.onNodeWithText("Filter the list").assertExists()
        composeTestRule.onNodeWithText("Crypto").performClick()
        composeTestRule.waitForIdle()

        assertEquals(AccountKind.CRYPTO, chosen)
        composeTestRule.onAllNodesWithText("Filter the list").assertCountEquals(0)
    }
}
