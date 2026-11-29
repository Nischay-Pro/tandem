package app.tandemforactual.ui.core.ui

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NoteEditActionAccessibilityTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun editActionHasAFullSizeTouchTarget() {
        var clicked = false
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                NoteEditAction { clicked = true }
            }
        }

        composeTestRule
            .onNodeWithText("Edit")
            .assertHeightIsAtLeast(MIN_TOUCH_TARGET)
            .assertWidthIsAtLeast(MIN_TOUCH_TARGET)
            .performClick()
        assertTrue(clicked)
    }
}
