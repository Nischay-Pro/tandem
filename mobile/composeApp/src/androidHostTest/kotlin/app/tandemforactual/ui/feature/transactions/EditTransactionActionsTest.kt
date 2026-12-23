package app.tandemforactual.ui.feature.transactions

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.INCOME
import app.tandemforactual.ui.core.SPENDING
import app.tandemforactual.ui.core.TRANSFER
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.transactions.signedEditAmount
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.SplitLine
import app.tandemforactual.ui.core.state.TransactionSplitDraft
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.transactionTypeForSelection
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.transactions.components.EditTransactionBaseline
import app.tandemforactual.ui.feature.transactions.components.EditTransactionForm
import app.tandemforactual.ui.feature.transactions.components.TransactionFormPickerState
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class EditTransactionActionsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun cancelAndSaveStayInTheBarAndDeleteAsksFirstAtTheEndOfTheForm() {
        var backs = 0
        var deletes = 0
        val state =
            AppState().apply {
                selectedTransactionRecordId = "lunch"
                selectedTransactionAccountId = "checking"
                selectedTransactionAmountMinor = -1_005L
                selectedTransactionNotes = "Lunch"
                newTransactionAccountId = "checking"
                transactionType = SPENDING
                transactionAmount = formatAmount(1_005)
                transactionNotes = "Lunch"
                selectedTransactionDate = transactionDate
            }
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = { backs++ }, backToList = {})
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                EditTransactionForm(
                    state,
                    navigation,
                    TandemMobileSession(TandemApiClient(), null, { 0L }),
                    emptyList(),
                    TransactionFormPickerState(),
                    onSaveTransaction = { _, _ -> },
                    onDeleteTransaction = { deletes++ },
                )
            }
        }

        composeTestRule.onNodeWithText("Cancel").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Save transaction").assertIsDisplayed().assertIsNotEnabled()

        state.transactionNotes = "Lunch with Sam"
        composeTestRule.onNodeWithContentDescription("Save transaction").assertIsEnabled()

        composeTestRule.onNodeWithText("Cancel").performClick()
        assertEquals(1, backs)

        composeTestRule.onNodeWithText("Delete").performScrollTo().performClick()
        assertEquals(0, deletes)
        composeTestRule.onNodeWithText("Are you sure you want to delete the transaction?").assertIsDisplayed()
        composeTestRule.onNode(hasText("Cancel") and hasAnyAncestor(isDialog())).performClick()
        composeTestRule.onNode(isDialog()).assertDoesNotExist()
        assertEquals(0, deletes)
        assertEquals(1, backs)

        composeTestRule.onNodeWithText("Delete").performScrollTo().performClick()
        composeTestRule.onNode(hasText("Delete") and hasAnyAncestor(isDialog())).performClick()
        assertEquals(1, deletes)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun anAmountCanBeChangedToZero() {
        var saves = 0
        val state =
            AppState().apply {
                selectedTransactionRecordId = "lunch"
                selectedTransactionAccountId = "checking"
                selectedTransactionAmountMinor = -1_005L
                newTransactionAccountId = "checking"
                transactionType = SPENDING
                transactionAmount = formatAmount(1_005)
                selectedTransactionDate = transactionDate
            }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                EditTransactionForm(
                    state,
                    AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {}),
                    TandemMobileSession(TandemApiClient(), null, { 0L }),
                    emptyList(),
                    TransactionFormPickerState(),
                    onSaveTransaction = { _, _ -> saves++ },
                    onDeleteTransaction = {},
                )
            }
        }

        composeTestRule.runOnIdle { state.transactionAmount = state.formatAmount(0) }
        composeTestRule.onNodeWithText("Enter an amount greater than zero.").assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("Save transaction").assertIsEnabled().performClick()

        assertEquals(1, saves)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun aTransferCannotBeSavedAtZeroAndSaysWhy() {
        val state =
            AppState().apply {
                selectedTransactionRecordId = "moved"
                selectedTransactionAccountId = "checking"
                selectedTransactionAmountMinor = -4_000L
                selectedTransactionIsTransfer = true
                newTransactionAccountId = "checking"
                transactionType = TRANSFER
                transactionAmount = formatAmount(4_000)
                selectedTransactionDate = transactionDate
            }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                EditTransactionForm(
                    state,
                    AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {}),
                    TandemMobileSession(TandemApiClient(), null, { 0L }),
                    emptyList(),
                    TransactionFormPickerState(),
                    onSaveTransaction = { _, _ -> },
                    onDeleteTransaction = {},
                )
            }
        }

        composeTestRule.runOnIdle { state.transactionAmount = state.formatAmount(0) }

        composeTestRule.onNodeWithContentDescription("Save transaction").assertIsNotEnabled()
        composeTestRule.onNodeWithText("Enter an amount greater than zero.").assertExists()
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun aSplitCannotBeSavedAtZeroAndSaysWhy() {
        val state =
            AppState().apply {
                selectedTransactionRecordId = "shop"
                selectedTransactionAccountId = "checking"
                selectedTransactionAmountMinor = -4_000L
                newTransactionAccountId = "checking"
                transactionType = SPENDING
                transactionAmount = formatAmount(4_000)
                selectedTransactionDate = transactionDate
                selectedTransactionSplit = TransactionSplitDraft(listOf(SplitLine(1, formatAmount(4_000), "food", "Food", "c1")))
                transactionSplit = selectedTransactionSplit
            }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                EditTransactionForm(
                    state,
                    AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {}),
                    TandemMobileSession(TandemApiClient(), null, { 0L }),
                    emptyList(),
                    TransactionFormPickerState(),
                    onSaveTransaction = { _, _ -> },
                    onDeleteTransaction = {},
                )
            }
        }

        composeTestRule.runOnIdle { state.transactionAmount = state.formatAmount(0) }

        composeTestRule.onNodeWithContentDescription("Save transaction").assertIsNotEnabled()
        composeTestRule.onNodeWithText("Enter an amount greater than zero.").assertExists()

        composeTestRule.runOnIdle { state.transactionSplit = null }

        composeTestRule.onNodeWithContentDescription("Save transaction").assertIsNotEnabled()
        composeTestRule.onNodeWithText("Enter an amount greater than zero.").assertExists()
    }

    @Test
    fun aPaymentSetToZeroAndBackStaysAPayment() {
        val type = transactionTypeForSelection(isTransfer = false, amountMinor = 0L)

        assertEquals(SPENDING, type)
        assertEquals(-4_000L, signedEditAmount(type, 4_000L, originalAmountMinor = 0L, wasTransfer = false))
        assertEquals(INCOME, transactionTypeForSelection(isTransfer = false, amountMinor = 1L))
        assertEquals(TRANSFER, transactionTypeForSelection(isTransfer = true, amountMinor = 0L))
        val state = AppState().apply { selectedTransactionAmountMinor = 0L }
        assertEquals(SPENDING, EditTransactionBaseline(state).originalTransactionType)
    }
}
