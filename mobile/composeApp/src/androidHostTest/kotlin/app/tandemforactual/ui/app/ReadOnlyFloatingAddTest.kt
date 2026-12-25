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
class ReadOnlyFloatingAddTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var opened = 0
    private var refused = 0

    private fun show(enabled: Boolean) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                FloatingTransactionAction(compact = false, enabled = enabled, onClick = { opened += 1 }, onBlocked = { refused += 1 })
            }
        }
    }

    @Test
    fun tappingTheAddButtonWhileEditingIsLockedSaysWhyInsteadOfDoingNothing() {
        show(enabled = false)

        composeTestRule.onNodeWithContentDescription("Add transaction, Read-only mode is on", substring = true).performClick()

        assertEquals(1, refused)
        assertEquals(0, opened)
    }

    @Test
    fun anEnabledAddButtonOpensTheForm() {
        show(enabled = true)

        composeTestRule.onNodeWithContentDescription("Add transaction").performClick()

        assertEquals(1, opened)
        assertEquals(0, refused)
    }
}
