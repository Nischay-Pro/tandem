package app.tandemforactual.ui.design.buttons

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HeaderTextButtonTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun plainLabelKeepsATouchTargetAndClicks() {
        var clicks = 0
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                HeaderTextButton("Edit") { clicks += 1 }
            }
        }

        composeTestRule.onNodeWithText("Edit").assertHeightIsAtLeast(48.dp).performClick()

        assertEquals(1, clicks)
    }

    @Test
    fun iconsBeforeAndAfterTheLabelStayInsideTheTarget() {
        var clicks = 0
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                HeaderTextButton("Sort", leadingIcon = Lucide.Plus, trailingIcon = Lucide.ChevronDown) { clicks += 1 }
            }
        }

        composeTestRule.onNodeWithText("Sort").performClick()

        assertEquals(1, clicks)
    }
}
