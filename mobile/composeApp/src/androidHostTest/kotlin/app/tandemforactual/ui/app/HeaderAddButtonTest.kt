package app.tandemforactual.ui.app

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HeaderAddButtonTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun show(
        enabled: Boolean,
        onClick: () -> Unit,
        onBlocked: () -> Unit,
    ) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                HeaderAddButton(enabled, onClick, onBlocked)
            }
        }
    }

    @Test
    fun aTapOnTheGreyedButtonSaysWhyInsteadOfDoingNothing() {
        var adds = 0
        var reasons = 0
        show(enabled = false, onClick = { adds += 1 }, onBlocked = { reasons += 1 })

        composeTestRule.onNodeWithContentDescription("Read-only mode is on").performClick()

        assertEquals(0, adds)
        assertEquals(1, reasons)
    }

    @Test
    fun anActiveButtonAddsAndNeverReportsAReason() {
        var adds = 0
        var reasons = 0
        show(enabled = true, onClick = { adds += 1 }, onBlocked = { reasons += 1 })

        composeTestRule.onNodeWithContentDescription("Add transaction").performClick()

        assertEquals(1, adds)
        assertEquals(0, reasons)
    }
}
