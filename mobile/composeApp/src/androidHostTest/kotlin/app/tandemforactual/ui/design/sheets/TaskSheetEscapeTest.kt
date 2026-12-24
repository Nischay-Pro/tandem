package app.tandemforactual.ui.design.sheets

import androidx.compose.material.Text
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class TaskSheetEscapeTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun showSheet(
        inWindow: Boolean,
        dismissOnBackPress: Boolean = true,
        onDismissRequest: () -> Unit,
    ) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TandemTaskSheet(
                    visible = true,
                    onDismissRequest = onDismissRequest,
                    onDismissed = {},
                    fullScreen = true,
                    dismissOnBackPress = dismissOnBackPress,
                    inWindow = inWindow,
                ) { Text("Form") }
            }
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun escapeClosesASheetDrawnInTheAppWindow() {
        var closed = 0
        showSheet(inWindow = true) { closed++ }

        composeTestRule.onRoot().performKeyInput { pressKey(Key.Escape) }

        assertEquals(1, closed)
    }

    @Test
    fun escapeLeavesASheetThatCannotBeDismissed() {
        var closed = 0
        showSheet(inWindow = true, dismissOnBackPress = false) { closed++ }

        composeTestRule.onRoot().performKeyInput { pressKey(Key.Escape) }

        assertEquals(0, closed)
    }
}
