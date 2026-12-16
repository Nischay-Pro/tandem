package app.tandemforactual.ui.core.ui

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TransactionSelectionFloatingBarTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun theBarSaysHowManyAreSelectedAndCanStopSelecting() {
        var closed = false
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TransactionSelectionFloatingBar(
                    selectedCount = 2,
                    allSelected = false,
                    canDelete = true,
                    onToggleAll = {},
                    onDelete = {},
                    onClose = { closed = true },
                )
            }
        }

        composeTestRule.onNodeWithText("2 selected").assertExists()
        composeTestRule.onNodeWithContentDescription("Cancel selection").performClick()

        assertTrue(closed)
    }
}
