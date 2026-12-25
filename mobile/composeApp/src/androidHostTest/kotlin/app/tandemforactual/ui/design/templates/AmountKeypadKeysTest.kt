package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.layout.Column
import androidx.compose.material.Text
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.AMOUNT_KEYPAD_TAG
import app.tandemforactual.ui.core.MAX_TRANSACTION_AMOUNT_MINOR_UNITS
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.transactions.components.keypadActions
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.transactions_divide_by_zero
import app.tandemforactual.ui.generated.resources.transactions_largest_amount
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class AmountKeypadKeysTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun hardwareKeysEnterDigitsTheDecimalSeparatorAndFinish() {
        val state = AppState()
        val entry = AmountEntryState(keypadVisible = true)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column {
                    Text("Amount")
                    AmountKeypad(entry.keypadActions(state, editing = false) { entry.keypadVisible = false })
                }
            }
        }
        val keypad = composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG)

        keypad.performKeyInput {
            pressKey(Key.One)
            pressKey(Key.Two)
            pressKey(Key.Period)
            pressKey(Key.Five)
        }
        composeTestRule.waitForIdle()
        assertEquals("12.50", state.transactionAmount)

        composeTestRule.onRoot().performKeyInput {
            pressKey(Key.Backspace)
            pressKey(Key.Backspace)
            pressKey(Key.NumPad7)
        }
        composeTestRule.waitForIdle()
        assertEquals("1.27", state.transactionAmount)

        composeTestRule.onRoot().performKeyInput { pressKey(Key.Enter) }
        composeTestRule.waitForIdle()
        assertFalse(entry.keypadVisible)
    }

    @Test
    fun longPressingDeleteClearsTheAmountAndAnyPendingSum() {
        val state = AppState()
        val entry = AmountEntryState(keypadVisible = true)
        val actions = entry.keypadActions(state, editing = false) {}
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                AmountKeypad(actions)
            }
        }
        actions.onDigit(4)
        actions.onDigit(2)
        actions.onOperator("+")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithContentDescription("Delete last digit").performTouchInput { longClick() }
        composeTestRule.waitForIdle()

        assertEquals(0L, state.parseAmountMinorUnits(state.transactionAmount))
        assertNull(entry.pendingExpression(2) { state.formatAmount(it) })
    }

    @Test
    fun operatorKeysHaveWordsForScreenReaders() {
        val state = AppState()
        val entry = AmountEntryState(keypadVisible = true)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                AmountKeypad(entry.keypadActions(state, editing = false) {})
            }
        }

        listOf("Divide", "Multiply", "Minus", "Plus").forEach { composeTestRule.onNodeWithContentDescription(it).assertIsDisplayed() }
    }

    @Test
    fun hardwareOperatorKeysRunTheCalculator() {
        val state = AppState()
        val entry = AmountEntryState(keypadVisible = true)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                AmountKeypad(entry.keypadActions(state, editing = false) {})
            }
        }

        composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).performKeyInput {
            pressKey(Key.Two)
            pressKey(Key.NumPadDot)
            pressKey(Key.NumPadAdd)
            pressKey(Key.Three)
            pressKey(Key.Period)
            pressKey(Key.NumPadEquals)
        }
        composeTestRule.waitForIdle()

        assertEquals("5.00", state.transactionAmount)
    }

    @Test
    fun decimalSeparatorTurnsTypedDigitsIntoWholeUnitsAndBackspaceUndoesIt() {
        val state = AppState()
        val entry = AmountEntryState(keypadVisible = true)
        val actions = entry.keypadActions(state, editing = false) {}

        actions.onDigit(4)
        actions.onDecimal?.invoke()
        actions.onDigit(0)
        actions.onDigit(5)
        actions.onDigit(9)
        assertEquals("4.05", state.transactionAmount)

        repeat(3) { actions.onDelete() }
        assertEquals("0.04", state.transactionAmount)
    }

    @Test
    fun threeDecimalCurrencyUsesHundredthsScaleOnKeypad() {
        val threeDecimal =
            BudgetDisplaySettings(
                currencyCode = "KWD",
                currencySymbol = "KD",
                currencyFractionDigits = 3,
                numberFormat = "comma-dot",
                hideFraction = false,
                currencySymbolPosition = "before",
                currencySpaceBetweenAmountAndSymbol = false,
            )
        val state = AppState().apply { budgetDisplaySettings = threeDecimal }
        state.transactionAmount = state.formatAmount(0)
        val entry = AmountEntryState(keypadVisible = true)
        val actions = entry.keypadActions(state, editing = false) {}

        actions.onDigit(4)
        actions.onDecimal?.invoke()
        actions.onDigit(5)
        assertEquals("4.50", state.transactionAmount)

        actions.onOperator("×")
        actions.onDigit(2)
        actions.onDecimal?.invoke()
        actions.onEquals()
        assertEquals("9.00", state.transactionAmount)

        val editState =
            AppState().apply {
                budgetDisplaySettings = threeDecimal
                selectedTransactionAmountMinor = -450L
                transactionAmount = formatAmount(450L)
            }
        val editEntry = AmountEntryState(keypadVisible = true)
        val editActions = editEntry.keypadActions(editState, editing = true) {}

        editActions.onOperator("÷")
        editActions.onDigit(2)
        editActions.onDecimal?.invoke()
        editActions.onEquals()
        assertEquals("2.25", editState.transactionAmount)
    }

    @Test
    fun editModeReportsLimitAndCalculatorErrors() {
        val usd =
            BudgetDisplaySettings(
                currencyCode = "USD",
                currencySymbol = "$",
                currencyFractionDigits = 2,
                numberFormat = "comma-dot",
                hideFraction = false,
                currencySymbolPosition = "before",
                currencySpaceBetweenAmountAndSymbol = false,
            )
        val state =
            AppState().apply {
                budgetDisplaySettings = usd
                selectedTransactionAmountMinor = -MAX_TRANSACTION_AMOUNT_MINOR_UNITS
                transactionAmount = formatAmount(MAX_TRANSACTION_AMOUNT_MINOR_UNITS)
            }
        val entry = AmountEntryState(keypadVisible = true)
        val actions = entry.keypadActions(state, editing = true) {}

        actions.onDigit(1)
        assertEquals(uiText(Res.string.transactions_largest_amount, "$10,000,000.00"), entry.amountEntryMessage)

        actions.onDelete()
        assertNull(entry.amountEntryMessage)

        val calcState =
            AppState().apply {
                budgetDisplaySettings = usd
                selectedTransactionAmountMinor = -500L
                transactionAmount = formatAmount(500L)
            }
        val calcEntry = AmountEntryState(keypadVisible = true)
        val calcActions = calcEntry.keypadActions(calcState, editing = true) {}

        calcActions.onOperator("÷")
        calcActions.onDigit(0)
        calcActions.onOperator("+")
        assertEquals(uiText(Res.string.transactions_divide_by_zero), calcEntry.amountEntryMessage)
        assertEquals("5.00 ÷", calcEntry.pendingExpression(2) { calcState.formatAmount(it) })

        calcActions.onEquals()
        assertEquals(uiText(Res.string.transactions_divide_by_zero), calcEntry.amountEntryMessage)
        assertEquals("5.00 ÷", calcEntry.pendingExpression(2) { calcState.formatAmount(it) })

        calcActions.onDigit(2)
        calcActions.onDecimal?.invoke()
        calcActions.onEquals()
        assertNull(calcEntry.amountEntryMessage)
        assertEquals("2.50", calcState.transactionAmount)

        calcState.transactionAmount = calcState.formatAmount(MAX_TRANSACTION_AMOUNT_MINOR_UNITS)
        calcActions.onOperator("+")
        calcActions.onDigit(1)
        calcActions.onOperator("−")
        assertEquals(uiText(Res.string.transactions_largest_amount, "$10,000,000.00"), calcEntry.amountEntryMessage)
        assertEquals("+", calcEntry.expression.operators.last())
        calcActions.onEquals()
        assertEquals(uiText(Res.string.transactions_largest_amount, "$10,000,000.00"), calcEntry.amountEntryMessage)
    }

    @Test
    fun aKeypadInATallSheetBodyDoesNotScrollTheBodyAwayFromItsTop() {
        val state = AppState()
        val entry = AmountEntryState(keypadVisible = true)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                SheetCard {
                    Text("First row")
                    repeat(16) { Text("Row $it") }
                    AmountKeypad(entry.keypadActions(state, editing = false) { entry.keypadVisible = false })
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("First row").assertIsDisplayed()
    }

    private fun recordingActions(
        hasNext: Boolean,
        log: MutableList<String>,
        onDecimal: (() -> Unit)? = null,
    ) = AmountKeypadActions(
        onDigit = { log += "digit $it" },
        onDelete = { log += "delete" },
        onOperator = { log += "operator $it" },
        onEquals = { log += "equals" },
        onDone = { log += "done" },
        onDecimal = onDecimal,
        onClear = null,
        calculates = false,
        onSign = null,
        hasNext = hasNext,
    )

    private fun tab() = KeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_TAB))

    @Test
    fun tabMovesOnToTheNextFieldButLeavesTheKeyToTheFormAfterTheLastOne() {
        val log = mutableListOf<String>()

        assertEquals(true, handleAmountKeypadKey(tab(), recordingActions(hasNext = true, log)))
        assertEquals(false, handleAmountKeypadKey(tab(), recordingActions(hasNext = false, log)))

        assertEquals(listOf("done", "done"), log)
    }

    @Test
    fun digitsOfAnyScriptAreDigits() {
        val log = mutableListOf<String>()
        val actions = recordingActions(hasNext = false, log)

        "٣٤۵".forEach { assertEquals(true, handleAmountKeypadCharacter(it, actions)) }

        assertEquals(listOf("digit 3", "digit 4", "digit 5"), log)
    }

    @Test
    fun theArabicDecimalMarkIsADecimalKey() {
        var decimals = 0
        val actions = recordingActions(hasNext = false, mutableListOf()) { decimals++ }

        assertEquals(true, handleAmountKeypadCharacter('٫', actions))

        assertEquals(1, decimals)
    }
}
