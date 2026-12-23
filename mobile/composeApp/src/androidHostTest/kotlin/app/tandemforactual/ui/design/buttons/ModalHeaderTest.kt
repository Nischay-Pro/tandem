package app.tandemforactual.ui.design.buttons

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ModalHeaderTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun titleIsAHeadingAndCloseSitsOnTheRight() {
        var closed = 0
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column { TandemModalHeader("Edit rule", onClose = { closed += 1 }) }
            }
        }

        val title = composeTestRule.onNode(hasText("Edit rule") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        title.assertExists()
        val close = composeTestRule.onNodeWithContentDescription("Close")
        close.assertIsEnabled()
        assertTrue(close.getUnclippedBoundsInRoot().left > title.getUnclippedBoundsInRoot().left)
        assertTrue(close.getUnclippedBoundsInRoot().let { it.right - it.left } >= 40.dp)
        close.performClick()

        assertEquals(1, closed)
    }

    @Test
    fun busyHeaderKeepsTheTitleAndDisablesClose() {
        var closed = 0
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TandemModalHeader("Saving", onClose = { closed += 1 }, enabled = false)
            }
        }

        composeTestRule.onNodeWithContentDescription("Close").assertIsNotEnabled().performClick()
        composeTestRule.onNode(hasText("Saving")).assertExists()

        assertEquals(0, closed)
    }
}
