package app.tandemforactual.ui.design.sheets

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FigureConfirmationDialogTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var confirmed = 0
    private var dismissed = 0

    private fun show(
        privacyMode: Boolean = false,
        result: ConfirmationFigure? = ConfirmationFigure("Adjustment", "+$10.00", Color.Green),
    ) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                FigureConfirmationDialog(
                    visible = true,
                    title = "Add an adjustment?",
                    figures = listOf(ConfirmationFigure("Statement balance", "$110.00"), ConfirmationFigure("Cleared balance", "$100.00")),
                    result = result,
                    note = "Added today as a cleared transaction.",
                    confirmLabel = "Add",
                    dismissLabel = "Cancel",
                    privacyMode = privacyMode,
                    onDismissRequest = { dismissed++ },
                    onConfirm = { confirmed++ },
                )
            }
        }
    }

    @Test
    fun everyFigureIsReadAsItsLabelAndAmount() {
        show()

        composeTestRule.onNode(hasText("Statement balance") and hasText("$110.00")).assertIsDisplayed()
        composeTestRule.onNode(hasText("Cleared balance") and hasText("$100.00")).assertIsDisplayed()
        composeTestRule.onNode(hasText("Adjustment") and hasText("+$10.00")).assertIsDisplayed()
        composeTestRule.onNodeWithText("Added today as a cleared transaction.").assertIsDisplayed()
    }

    @Test
    fun theResultRowIsOptional() {
        show(result = null)

        composeTestRule.onNodeWithText("Adjustment").assertDoesNotExist()
    }

    @Test
    fun hiddenAmountsStayHidden() {
        show(privacyMode = true)

        composeTestRule.onNodeWithText("$110.00").assertDoesNotExist()
    }

    @Test
    fun theButtonsConfirmAndDismiss() {
        show()

        composeTestRule.onNodeWithText("Add").performClick()
        composeTestRule.onNodeWithText("Cancel").performClick()

        assertEquals(1, confirmed)
        assertEquals(1, dismissed)
    }
}
