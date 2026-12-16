package app.tandemforactual.ui.feature.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Wallet
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class ChoiceCardBadgeTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun show(
        width: Dp,
        title: String,
    ) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Box(Modifier.width(width)) {
                    ChoiceCard(title, "Detail", selected = true, multiSelect = false, icon = Lucide.Wallet, badge = BADGE) {}
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun layoutOf(text: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        composeTestRule
            .onNodeWithText(text, useUnmergedTree = true)
            .fetchSemanticsNode()
            .config
            .getOrNull(SemanticsActions.GetTextLayoutResult)
            ?.action
            ?.invoke(layouts)
        return layouts.single()
    }

    private fun assertBadgeOnOneLine(width: Dp) {
        show(width, LONG_TITLE)

        val badge = layoutOf(BADGE)
        assertEquals(1, badge.lineCount, "badge wraps at $width")
        assertFalse(badge.hasVisualOverflow, "badge is cut off at $width")
    }

    @Test
    fun theBadgeStaysOnOneLineOnANarrowCard() = assertBadgeOnOneLine(280.dp)

    @Test
    fun theBadgeStaysOnOneLineOnAPhoneWidthCard() = assertBadgeOnOneLine(360.dp)

    @Test
    fun aShortTitleKeepsTheBadgeBesideIt() {
        show(360.dp, "Save")

        val title = composeTestRule.onNodeWithText("Save", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val badge = composeTestRule.onNodeWithText(BADGE, useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(badge.left >= title.right, "badge sits beside the title")
        assertTrue(badge.top < title.bottom, "badge shares the title line")
    }

    private companion object {
        const val BADGE = "Recommended"
        const val LONG_TITLE = "Get control of my spending"
    }
}
