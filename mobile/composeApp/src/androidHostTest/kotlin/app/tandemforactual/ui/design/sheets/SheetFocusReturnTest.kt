package app.tandemforactual.ui.design.sheets

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SheetFocusReturnTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun closingASheetPutsFocusBackOnWhatOpenedIt() {
        val opener = FocusRequester()
        val other = FocusRequester()
        var inputModes: InputModeManager? = null
        composeTestRule.setContent {
            inputModes = LocalInputModeManager.current
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                var open by remember { mutableStateOf(false) }
                Column {
                    Row {
                        Text("Before", Modifier.focusRequester(other).clickable {})
                        Text("Open it", Modifier.focusRequester(opener).clickable { open = true })
                    }
                    TandemTaskSheet(visible = open, onDismissRequest = { open = false }, onDismissed = {}) {
                        SheetCard(header = { TandemModalHeader("Pick one", onClose = { open = false }) }) { Text("Choices") }
                    }
                }
            }
        }
        composeTestRule.runOnIdle {
            assertTrue(checkNotNull(inputModes).requestInputMode(InputMode.Keyboard))
            opener.requestFocus()
        }
        composeTestRule
            .onNodeWithText("Open it")
            .assertIsFocused()
            .performKeyInput { pressKey(Key.Enter) }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Choices").assertExists()

        composeTestRule.onNodeWithContentDescription("Close").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Open it").assertIsFocused()
    }
}
