package app.tandemforactual.ui.feature.accounts

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HoldingsAdjustmentDialogTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun show(
        onDismiss: () -> Unit = {},
        onConfirm: () -> Unit = {},
    ) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                HoldingsAdjustmentDialog(
                    visible = true,
                    state = AppState(),
                    currency = "USD",
                    balanceMinor = 100_00,
                    adjustmentMinor = 25_00,
                    onDismissRequest = onDismiss,
                    onConfirm = onConfirm,
                )
            }
        }
    }

    @Test
    fun theQuestionShowsTheBalanceTheHoldingsValueAndTheDifferenceAsRows() {
        show()
        composeTestRule.onNodeWithText("Update balance?").assertExists()
        composeTestRule.onNodeWithText("Balance").assertExists()
        composeTestRule.onNodeWithText("Holdings value").assertExists()
        composeTestRule.onNodeWithText("$125.00").assertExists()
    }

    @Test
    fun nothingIsAddedUntilTheBalanceUpdateIsConfirmed() {
        var confirmed = 0
        var dismissed = 0
        show(onDismiss = { dismissed++ }, onConfirm = { confirmed++ })
        composeTestRule.onNodeWithText("Cancel").performClick()
        assertEquals(0, confirmed)
        assertEquals(1, dismissed)
        composeTestRule.onNodeWithText("Update balance").performClick()
        assertEquals(1, confirmed)
    }
}
