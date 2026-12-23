package app.tandemforactual.ui.design.buttons

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HeaderEditButtonTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun editsWhatItIsNamedFor() {
        var clicks = 0
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                HeaderEditButton("Edit Groceries") { clicks += 1 }
            }
        }

        val button = composeTestRule.onNodeWithContentDescription("Edit Groceries")
        button
            .assertIsEnabled()
            .assertWidthIsAtLeast(44.dp)
            .assertHeightIsAtLeast(44.dp)
            .performClick()

        assertEquals(1, clicks)
    }

    @Test
    fun disabledButtonIgnoresTaps() {
        var clicks = 0
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                HeaderEditButton("Edit Groceries", enabled = false) { clicks += 1 }
            }
        }

        composeTestRule.onNodeWithContentDescription("Edit Groceries").assertIsNotEnabled().performClick()

        assertEquals(0, clicks)
    }
}
