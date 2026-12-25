package app.tandemforactual.ui.design.sheets

import androidx.compose.material.Text
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class EscapeClosesDialogTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun escapeAsksADialogToCloseLikeBack() {
        var closes = 0
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TandemChoiceDialog(visible = true, onDismissRequest = { closes++ }) { Text("Delete this payee?") }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Delete this payee?").performKeyInput { pressKey(Key.Escape) }
        composeTestRule.waitForIdle()

        assertEquals(1, closes)
    }
}
