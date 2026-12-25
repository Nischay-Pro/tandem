package app.tandemforactual.ui.feature.transactions

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.app.routes.CategoryPickerModel
import app.tandemforactual.ui.core.AMOUNT_KEYPAD_TAG
import app.tandemforactual.ui.core.INCOME
import app.tandemforactual.ui.core.SPENDING
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.SplitLine
import app.tandemforactual.ui.core.state.TransactionSplitDraft
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.design.templates.AmountEntryState
import app.tandemforactual.ui.design.templates.dismissKeypadAction
import app.tandemforactual.ui.design.templates.finishAmountSum
import app.tandemforactual.ui.design.templates.keypadActions
import app.tandemforactual.ui.design.templates.pendingExpression
import app.tandemforactual.ui.design.templates.showKeypad
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.transactions.components.EditTransactionForm
import app.tandemforactual.ui.feature.transactions.components.ForeignAmountEntry
import app.tandemforactual.ui.feature.transactions.components.ForeignAmountForm
import app.tandemforactual.ui.feature.transactions.components.NewTransactionForm
import app.tandemforactual.ui.feature.transactions.components.TransactionCurrency
import app.tandemforactual.ui.feature.transactions.components.TransactionFormPickerState
import app.tandemforactual.ui.feature.transactions.components.amountTarget
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.transactions_amount_now_income
import app.tandemforactual.ui.generated.resources.transactions_divide_by_zero
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class PendingSumSaveTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun readyToSave() =
        AppState().apply {
            newTransactionAccountId = "checking"
            transactionAccount = "Checking"
            transactionPayee = "Corner Market"
            transactionCategory = "Groceries"
            newTransactionCategoryId = "groceries"
            transactionAmount = formatAmount(0)
        }

    private fun showNewTransaction(
        state: AppState,
        onCreateTransaction: (String?, Boolean) -> Unit,
    ) {
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                NewTransactionForm(
                    state,
                    navigation,
                    TandemMobileSession(TandemApiClient(), null, { 0L }),
                    emptyList(),
                    TransactionFormPickerState(),
                    receiptCategories = { CategoryPickerModel(emptyList(), emptyList(), emptyList(), emptyList()) },
                    onCreateTransaction = onCreateTransaction,
                )
            }
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun saveWorksOutTheWaitingSumAndSavesItInOneTap() {
        val state = readyToSave()
        val saved = mutableListOf<String>()
        showNewTransaction(state) { _, _ -> saved += state.transactionAmount }

        composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).performKeyInput {
            pressKey(Key.Three)
            pressKey(Key.NumPadAdd)
            pressKey(Key.Period)
            pressKey(Key.Two)
            pressKey(Key.One)
        }
        composeTestRule.waitForIdle()
        assertEquals("0.21", state.transactionAmount)

        composeTestRule.onNodeWithContentDescription("Save transaction").performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf("3.21"), saved)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun aSumPastTheLargestAmountBlocksSaving() {
        val state = readyToSave()
        val saved = mutableListOf<String>()
        showNewTransaction(state) { _, _ -> saved += state.transactionAmount }

        composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).performKeyInput {
            pressKey(Key.One)
            repeat(9) { pressKey(Key.Zero) }
            pressKey(Key.NumPadAdd)
            pressKey(Key.One)
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription("Save transaction").performClick()
        composeTestRule.waitForIdle()

        assertTrue(saved.isEmpty())
        composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).assertExists()
    }

    @Test
    fun dismissingTheKeypadWorksOutTheSumOrStaysOpenWhenItCant() {
        val state = AppState().apply { transactionAmount = formatAmount(0) }
        val entry = AmountEntryState(keypadVisible = true)
        val target = state.amountTarget(editing = false)
        val actions = entry.keypadActions(target) {}
        var dismiss: () -> Unit = {}
        composeTestRule.setContent { dismiss = dismissKeypadAction(entry) { entry.finishAmountSum(target) } }

        actions.onDigit(5)
        actions.onOperator("÷")
        actions.onDigit(0)
        composeTestRule.runOnIdle { dismiss() }
        assertTrue(entry.keypadVisible)
        assertEquals(uiText(Res.string.transactions_divide_by_zero), entry.amountEntryMessage)

        actions.onDelete()
        actions.onOperator("+")
        actions.onDecimal?.invoke()
        actions.onDigit(2)
        composeTestRule.runOnIdle { dismiss() }
        assertFalse(entry.keypadVisible)
        assertEquals("5.20", state.transactionAmount)
        assertNull(entry.pendingExpression(2) { state.formatAmount(it) })
    }

    @Test
    fun saveAfterSumFinishesTheSumBeforeSavingOrBlocksIt() {
        val state = AppState().apply { transactionAmount = formatAmount(0) }
        val form = ForeignAmountForm(ForeignAmountEntry(), TransactionCurrency("USD", 2), AmountEntryState(keypadVisible = true))
        val actions = form.amountEntry.keypadActions(form.amountTarget(state, editing = false)) {}
        val saved = mutableListOf<String>()
        var dismissed = false

        actions.onDigit(5)
        actions.onOperator("÷")
        actions.onDigit(0)
        form.saveAfterSum(state, editing = false, { dismissed = true }, { true }) { saved += state.transactionAmount }
        assertTrue(saved.isEmpty())
        assertFalse(dismissed)

        actions.onDelete()
        actions.onDigit(2)
        form.saveAfterSum(state, editing = false, { dismissed = true }, { true }) { saved += state.transactionAmount }
        assertEquals(listOf("0.52"), saved)
        assertTrue(dismissed)
    }

    @Test
    fun aSumBelowZeroShowsTheNewTypeFirstAndSavesOnTheNextTap() {
        val state =
            AppState().apply {
                transactionType = SPENDING
                transactionAmount = formatAmount(0)
            }
        val form = ForeignAmountForm(ForeignAmountEntry(), TransactionCurrency("USD", 2), AmountEntryState(keypadVisible = true))
        val actions = form.amountEntry.keypadActions(form.amountTarget(state, editing = false)) {}
        val saved = mutableListOf<String>()

        actions.onDigit(5)
        actions.onOperator("−")
        actions.onDigit(8)
        form.saveAfterSum(state, editing = false, {}, { true }) { saved += state.transactionAmount }

        assertTrue(saved.isEmpty())
        assertEquals(INCOME, state.transactionType)
        assertEquals(uiText(Res.string.transactions_amount_now_income), form.amountEntry.amountEntryMessage)

        form.saveAfterSum(state, editing = false, {}, { true }) { saved += state.transactionAmount }
        assertEquals(listOf("0.03"), saved)
    }

    private fun tapKey(name: String) {
        composeTestRule.onNode(hasContentDescription(name) and hasClickAction()).performClick()
    }

    private fun splitOfFive() =
        TransactionSplitDraft(
            listOf(
                SplitLine(key = 1, categoryId = "food", amountText = "2.00"),
                SplitLine(key = 2, categoryId = "home", amountText = "3.00"),
            ),
        )

    private fun aSumOverASplitStopsUntilItAddsUp(
        state: AppState,
        editing: Boolean,
    ) {
        state.transactionSplit = splitOfFive()
        val form =
            ForeignAmountForm(ForeignAmountEntry(), TransactionCurrency("USD", 2), AmountEntryState(keypadVisible = false))
        var rejected = 0
        form.onReject = { rejected++ }
        form.amountEntry.showKeypad(form.amountTarget(state, editing).read())
        val actions = form.amountEntry.keypadActions(form.amountTarget(state, editing)) {}
        val splitAddsUp = {
            checkNotNull(state.transactionSplit).isReady(
                checkNotNull(state.parseAmountMinorUnits(state.transactionAmount)),
                state::parseAmountMinorUnits,
            )
        }
        val saved = mutableListOf<String>()

        actions.onDigit(3)
        actions.onDecimal?.invoke()
        actions.onOperator("+")
        actions.onDigit(5)
        assertEquals("5.00", state.transactionAmount)
        form.saveAfterSum(state, editing, {}, splitAddsUp) { saved += state.transactionAmount }

        assertTrue(saved.isEmpty())
        assertEquals(1, rejected)
        assertEquals("8.00", state.transactionAmount)
        assertEquals(300L, checkNotNull(state.transactionSplit).remaining(800L) { text -> state.parseAmountMinorUnits(text) })

        actions.onOperator("−")
        actions.onDigit(3)
        actions.onDecimal?.invoke()
        form.saveAfterSum(state, editing, {}, splitAddsUp) { saved += state.transactionAmount }
        assertEquals(listOf("5.00"), saved)
        assertEquals(1, rejected)
    }

    @Test
    fun aNewTransactionsSumOverASplitStopsUntilItAddsUp() {
        aSumOverASplitStopsUntilItAddsUp(AppState().apply { transactionAmount = formatAmount(0) }, editing = false)
    }

    @Test
    fun anEditedTransactionsSumOverASplitStopsUntilItAddsUp() {
        val state =
            AppState().apply {
                selectedTransactionAmountMinor = -500L
                transactionAmount = formatAmount(500L)
            }
        aSumOverASplitStopsUntilItAddsUp(state, editing = true)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun aNewSplitThatNoLongerAddsUpStopsTheSave() {
        val state = readyToSave().apply { transactionSplit = splitOfFive() }
        val saved = mutableListOf<String>()
        showNewTransaction(state) { _, _ -> saved += state.transactionAmount }

        composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).performKeyInput {
            pressKey(Key.Three)
            pressKey(Key.Period)
            pressKey(Key.NumPadAdd)
            pressKey(Key.Five)
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription("Save transaction").performClick()
        composeTestRule.waitForIdle()
        assertTrue(saved.isEmpty())
        assertEquals("8.00", state.transactionAmount)

        composeTestRule.onRoot().performKeyInput {
            pressKey(Key.Minus)
            pressKey(Key.Three)
            pressKey(Key.Period)
        }
        composeTestRule.waitForIdle()
        assertEquals("3.00", state.transactionAmount)
        composeTestRule.onNodeWithContentDescription("Save transaction").assertIsEnabled().performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf("5.00"), saved)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun aNewSplitThatNoLongerAddsUpStopsTheSaveOnTheTouchKeypad() {
        val state = readyToSave().apply { transactionSplit = splitOfFive() }
        val saved = mutableListOf<String>()
        showNewTransaction(state) { _, _ -> saved += state.transactionAmount }

        listOf("3", "Decimal separator", "Plus", "5").forEach { key -> tapKey(key) }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription("Save transaction").performClick()
        composeTestRule.waitForIdle()
        assertTrue(saved.isEmpty())
        assertEquals("8.00", state.transactionAmount)

        listOf("Minus", "3", "Decimal separator").forEach { key -> tapKey(key) }
        composeTestRule.waitForIdle()
        assertEquals("3.00", state.transactionAmount)
        composeTestRule.onNodeWithContentDescription("Save transaction").assertIsEnabled().performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf("5.00"), saved)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun anEditedSumSavesInOneTapAndAMismatchedSplitStops() {
        val saves = mutableListOf<String>()
        val state =
            AppState().apply {
                selectedTransactionAmountMinor = -400L
                transactionAmount = formatAmount(400L)
                newTransactionAccountId = "checking"
                transactionAccount = "Checking"
                transactionCategory = "Groceries"
            }
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                EditTransactionForm(
                    state,
                    navigation,
                    TandemMobileSession(TandemApiClient(), null, { 0L }),
                    emptyList(),
                    TransactionFormPickerState(),
                    onSaveTransaction = { _, _ -> saves += state.transactionAmount },
                    onDeleteTransaction = {},
                )
            }
        }
        val enterAmount =
            SemanticsMatcher("opens the amount keypad") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Enter amount" }

        composeTestRule.onNode(enterAmount).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).performKeyInput {
            pressKey(Key.Three)
            pressKey(Key.Period)
            pressKey(Key.NumPadAdd)
            pressKey(Key.Three)
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription("Save transaction").performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf("6.00"), saves)

        composeTestRule.runOnIdle { state.transactionSplit = splitOfFive() }
        composeTestRule.onNode(enterAmount).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).performKeyInput {
            pressKey(Key.NumPadAdd)
            pressKey(Key.Five)
            pressKey(Key.Period)
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription("Save transaction").performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf("6.00"), saves)
        assertEquals("11.00", state.transactionAmount)
    }
}
