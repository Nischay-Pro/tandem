package app.tandemforactual.ui.feature.accounts

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.numberFieldText
import app.tandemforactual.ui.pressNumber
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h800dp")
class AccountBalanceNumberFieldsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun aNegativeBalanceWithDecimalsIsTypedWithTheSignKey() {
        var adjustment: Long? = null
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                AccountBalanceDialog(true, AppState(), 1_000L, false, onDismiss = {}, onSave = { adjustment = it })
            }
        }

        composeTestRule.pressNumber("New balance", "12000.5")
        composeTestRule.onNode(hasContentDescription("Change sign") and hasClickAction()).performClick()
        assertEquals("New balance: -12,000.50", composeTestRule.numberFieldText("New balance"))
        composeTestRule.onNodeWithText("Save").performClick()

        composeTestRule.runOnIdle { assertEquals(-1_201_050L, adjustment) }
    }
}
