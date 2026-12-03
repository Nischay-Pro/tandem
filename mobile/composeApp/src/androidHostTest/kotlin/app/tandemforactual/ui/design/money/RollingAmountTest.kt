package app.tandemforactual.ui.design.money

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RollingAmountTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun anAmountRollsUpWhenItGrowsAndDownWhenItShrinks() {
        assertEquals(1, amountRollDirection("$1,200.00", "$1,250.50"))
        assertEquals(-1, amountRollDirection("$12.00", "-$3.00"))
        assertEquals(1, amountRollDirection("(5.00 €)", "0,00 €"))
        assertEquals(0, amountRollDirection("$4.00", "$4.00"))
        assertEquals(0, amountRollDirection("Unavailable", "$4.00"))
    }

    @Test
    fun aChangedAmountSettlesOnTheNewFigure() {
        var amount by mutableStateOf("$10.00")
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = false) {
                PrivacyAmountText(amount, privacyModeEnabled = false, animateChanges = true)
            }
        }
        composeTestRule.onNodeWithText("$10.00").assertExists()

        amount = "$25.00"
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("$25.00").assertExists()
        composeTestRule.onNodeWithText("$10.00").assertDoesNotExist()
    }

    @Test
    fun aHiddenAmountNeverRolls() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = false) {
                PrivacyAmountText("$10.00", privacyModeEnabled = true, animateChanges = true)
            }
        }

        composeTestRule.onNodeWithText("$10.00").assertDoesNotExist()
    }
}
