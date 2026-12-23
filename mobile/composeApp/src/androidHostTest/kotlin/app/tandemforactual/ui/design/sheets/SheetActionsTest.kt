package app.tandemforactual.ui.design.sheets

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SheetActionsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun show(content: @Composable () -> Unit) =
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { Box(Modifier.width(300.dp)) { content() } }
        }

    @Test
    fun withoutASecondaryActionThePrimaryOneFillsTheWidth() {
        var saved = 0
        show { SheetActions("Done", { saved += 1 }) }

        val bounds = composeTestRule.onNodeWithText("Done").assertIsEnabled().getUnclippedBoundsInRoot()
        assertTrue(abs((bounds.right - bounds.left - 300.dp).value) < 1f)
        composeTestRule.onNodeWithText("Done").performClick()

        assertEquals(1, saved)
    }

    @Test
    fun secondaryActionSitsLeftOfThePrimaryOne() {
        var cancelled = 0
        var saved = 0
        show { SheetActions("Save", { saved += 1 }, icon = Lucide.Check, secondary = SheetSecondary("Cancel", { cancelled += 1 })) }

        val cancel = composeTestRule.onNodeWithText("Cancel").getUnclippedBoundsInRoot()
        val save = composeTestRule.onNodeWithText("Save").getUnclippedBoundsInRoot()
        assertTrue(cancel.right <= save.left)
        composeTestRule.onNodeWithText("Cancel").performClick()
        composeTestRule.onNodeWithText("Save").performClick()

        assertEquals(1, cancelled)
        assertEquals(1, saved)
    }

    @Test
    fun disabledAndBusyActionsIgnoreTaps() {
        var clicks = 0
        show {
            SheetActions(
                "Saving",
                { clicks += 1 },
                enabled = false,
                loading = true,
                secondary = SheetSecondary("Cancel", { clicks += 1 }, enabled = false),
            )
        }

        composeTestRule.onNodeWithText("Saving").assertIsNotEnabled().performClick()
        composeTestRule.onNodeWithText("Cancel").assertIsNotEnabled().performClick()

        assertEquals(0, clicks)
    }
}
