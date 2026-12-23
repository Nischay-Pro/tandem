package app.tandemforactual.ui.feature.transactions.components

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.ui.WithNumberKeypad
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.SplitLine
import app.tandemforactual.ui.core.state.TransactionSplitDraft
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class TransactionSplitRemovalTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val state =
        AppState().apply {
            transactionSplit =
                TransactionSplitDraft(listOf(SplitLine(1, "6.00", "food", "Food"), SplitLine(2, "4.00", "home", "Home")))
        }

    @Test
    fun removingOneOfTwoPartsKeepsTheSplitAndTheLastOneEndsItWithoutACategory() {
        show(totalMinor = 1_100)

        composeTestRule.onNodeWithContentDescription("Remove Home").performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf("food"), state.transactionSplit?.lines?.map { it.categoryId })
        assertEquals("", state.newTransactionCategoryId)
        composeTestRule.onNodeWithText("${state.formatCurrency(500)} left to assign").assertExists()

        composeTestRule.onNodeWithContentDescription("Remove Food").performClick()
        composeTestRule.waitForIdle()

        assertNull(state.transactionSplit)
        assertEquals("", state.newTransactionCategoryId)
        assertEquals("", state.transactionCategory)
    }

    @Test
    fun onlyTheRemoveSplitButtonEndsTheSplit() {
        show(totalMinor = 1_100)

        composeTestRule.onNodeWithText("Left to split").performClick()
        composeTestRule.waitForIdle()
        assertEquals(2, state.transactionSplit?.lines?.size)

        composeTestRule.onNodeWithText("Remove split").performClick()
        composeTestRule.waitForIdle()

        assertNull(state.transactionSplit)
        assertEquals("", state.newTransactionCategoryId, "money of other parts must not move into the first part's category")
    }

    @Test
    fun removingASplitNothingWasMovedIntoKeepsItsCategory() {
        state.transactionSplit = TransactionSplitDraft.start("11.00", "food", "Food")
        show(totalMinor = 1_100)

        composeTestRule.onNodeWithText("Remove split").performClick()
        composeTestRule.waitForIdle()

        assertEquals("food", state.newTransactionCategoryId)
        assertEquals("Food", state.transactionCategory)
    }

    @Test
    fun aTransferPartReadsAsTheAccountItMovesMoneyTo() {
        state.transactionSplit =
            TransactionSplitDraft(
                listOf(SplitLine(1, "6.00", "food", "Food"), SplitLine(2, "5.00", categoryName = "Savings", budgetTransfer = true)),
            )
        show(totalMinor = 1_100)

        composeTestRule.onNodeWithText("Savings").assertExists()
        composeTestRule.onNodeWithText("Transfer").assertExists()
        composeTestRule.onNodeWithText("Choose category").assertDoesNotExist()
        composeTestRule.onNodeWithText("Every part is assigned").assertExists()
    }

    private fun show(totalMinor: Long) {
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                WithNumberKeypad(state.budgetDisplaySettings) { TransactionSplitCard(state, navigation, totalMinor, onDismissKeypad = {}) }
            }
        }
    }
}
