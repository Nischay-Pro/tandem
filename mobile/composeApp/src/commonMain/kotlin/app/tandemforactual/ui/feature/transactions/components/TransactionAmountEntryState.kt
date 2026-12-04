package app.tandemforactual.ui.feature.transactions.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.UiTextSaver
import app.tandemforactual.ui.core.format.typedAmountDigits
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.design.inputs.MAX_TRANSACTION_AMOUNT_MINOR_UNITS
import app.tandemforactual.ui.design.inputs.amountDigitExceedsLimit
import app.tandemforactual.ui.design.inputs.appendAmountDigit
import app.tandemforactual.ui.design.inputs.appendAmountFractionDigit
import app.tandemforactual.ui.design.inputs.calculateAmountMinorUnits
import app.tandemforactual.ui.design.inputs.removeAmountDigit
import app.tandemforactual.ui.design.inputs.removeAmountFractionDigit
import app.tandemforactual.ui.design.inputs.startAmountFraction
import app.tandemforactual.ui.design.inputs.transactionAmountInputMagnitude
import app.tandemforactual.ui.design.templates.AmountKeypadActions
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.transactions_divide_by_zero
import app.tandemforactual.ui.generated.resources.transactions_largest_amount

/** The amount keypad and its calculator, kept across recreation. */
internal class TransactionAmountEntryState(
    keypadVisible: Boolean,
    calculatorAccumulator: Long? = null,
    calculatorOperator: String? = null,
    enterNewOperand: Boolean = false,
    amountEntryMessage: UiText? = null,
    fractionDigitsTyped: Int? = null,
) {
    var keypadVisible by mutableStateOf(keypadVisible)
    var calculatorAccumulator by mutableStateOf(calculatorAccumulator)
    var calculatorOperator by mutableStateOf(calculatorOperator)
    var enterNewOperand by mutableStateOf(enterNewOperand)
    var amountEntryMessage by mutableStateOf(amountEntryMessage)
    var fractionDigitsTyped by mutableStateOf(fractionDigitsTyped)

    companion object {
        val Saver: Saver<TransactionAmountEntryState, Any> =
            listSaver(
                save = {
                    listOf(
                        it.keypadVisible,
                        it.calculatorAccumulator,
                        it.calculatorOperator,
                        it.enterNewOperand,
                        it.fractionDigitsTyped,
                        with(UiTextSaver) { save(it.amountEntryMessage) },
                    )
                },
                restore = {
                    TransactionAmountEntryState(
                        keypadVisible = it[0] as Boolean,
                        calculatorAccumulator = it[1] as Long?,
                        calculatorOperator = it[2] as String?,
                        enterNewOperand = it[3] as Boolean,
                        fractionDigitsTyped = it[4] as Int?,
                        amountEntryMessage = it[5]?.let(UiTextSaver::restore),
                    )
                },
            )
    }
}

@Composable
internal fun rememberTransactionAmountEntryState(
    vararg keys: Any?,
    keypadVisible: Boolean,
): TransactionAmountEntryState =
    rememberSaveable(*keys, saver = TransactionAmountEntryState.Saver) {
        TransactionAmountEntryState(keypadVisible)
    }

/** Hides the keypad, the focused field and the software keyboard. */
@Composable
internal fun dismissKeypadAction(entry: TransactionAmountEntryState): () -> Unit {
    val focusManager = LocalFocusManager.current
    val softwareKeyboard = LocalSoftwareKeyboardController.current
    return {
        entry.keypadVisible = false
        entry.fractionDigitsTyped = null
        focusManager.clearFocus()
        softwareKeyboard?.hide()
    }
}

private fun setAmount(
    state: AppState,
    minorUnits: Long,
) {
    val magnitude = transactionAmountInputMagnitude(minorUnits)
    state.transactionAmount = state.formatAmount(magnitude)
}

private fun AppState.calculatorErrorMessage(
    operator: String,
    currentAmount: Long,
): UiText =
    if (operator == "÷" && currentAmount == 0L) {
        uiText(Res.string.transactions_divide_by_zero)
    } else {
        largestAmountMessage()
    }

private fun AppState.largestAmountMessage(): UiText =
    uiText(Res.string.transactions_largest_amount, formatCurrency(MAX_TRANSACTION_AMOUNT_MINOR_UNITS))

private fun AppState.currentAmountMagnitude(editing: Boolean): Long =
    transactionAmountInputMagnitude(
        if (editing) {
            parseAmountMinorUnits(transactionAmount) ?: selectedTransactionAmountMinor
        } else {
            parseAmountMinorUnits(transactionAmount)
        },
    )

internal fun TransactionAmountEntryState.enterDigit(
    state: AppState,
    digit: Int,
) = enterAmountDigit(state, digit, editing = false)

internal fun TransactionAmountEntryState.chooseOperator(
    state: AppState,
    operator: String,
) = chooseAmountOperator(state, operator, editing = false)

internal fun TransactionAmountEntryState.calculate(state: AppState) = calculateAmount(state, editing = false)

internal fun TransactionAmountEntryState.deleteDigit(state: AppState) = deleteAmountDigit(state, editing = false)

internal fun TransactionAmountEntryState.enterEditDigit(
    state: AppState,
    digit: Int,
) = enterAmountDigit(state, digit, editing = true)

internal fun TransactionAmountEntryState.chooseEditOperator(
    state: AppState,
    operator: String,
) = chooseAmountOperator(state, operator, editing = true)

internal fun TransactionAmountEntryState.calculateEditAmount(state: AppState) = calculateAmount(state, editing = true)

internal fun TransactionAmountEntryState.deleteEditDigit(state: AppState) = deleteAmountDigit(state, editing = true)

private fun TransactionAmountEntryState.enterAmountDigit(
    state: AppState,
    digit: Int,
    editing: Boolean,
) {
    val current = if (enterNewOperand) 0L else state.currentAmountMagnitude(editing)
    if (enterFractionDigit(state, current, digit)) return
    val exceededLimit = amountDigitExceedsLimit(current, digit)
    setAmount(state, appendAmountDigit(current, digit))
    amountEntryMessage =
        if (exceededLimit) {
            state.largestAmountMessage()
        } else {
            null
        }
    enterNewOperand = false
}

private fun TransactionAmountEntryState.chooseAmountOperator(
    state: AppState,
    operator: String,
    editing: Boolean,
) {
    val previous = calculatorAccumulator
    val pending = calculatorOperator
    val currentAmount = state.currentAmountMagnitude(editing)
    if (previous != null && pending != null && !enterNewOperand) {
        val result =
            calculateAmountMinorUnits(
                previous,
                currentAmount,
                pending,
                state.amountFractionDigits,
            )
        if (result == null) {
            amountEntryMessage = state.calculatorErrorMessage(pending, currentAmount)
            return
        }
        setAmount(state, result)
        calculatorAccumulator = kotlin.math.abs(result)
    } else if (previous == null) {
        calculatorAccumulator = currentAmount
    }
    amountEntryMessage = null
    calculatorOperator = operator
    fractionDigitsTyped = null
    enterNewOperand = true
}

private fun TransactionAmountEntryState.calculateAmount(
    state: AppState,
    editing: Boolean,
) {
    val previous = calculatorAccumulator
    val operator = calculatorOperator
    if (previous != null && operator != null) {
        val currentAmount = state.currentAmountMagnitude(editing)
        val result =
            if (enterNewOperand) {
                previous
            } else {
                calculateAmountMinorUnits(
                    previous,
                    currentAmount,
                    operator,
                    state.amountFractionDigits,
                )
            }
        if (result == null) {
            amountEntryMessage = state.calculatorErrorMessage(operator, currentAmount)
            return
        }
        setAmount(state, result)
    }
    amountEntryMessage = null
    calculatorAccumulator = null
    calculatorOperator = null
    fractionDigitsTyped = null
    enterNewOperand = true
}

private fun TransactionAmountEntryState.deleteAmountDigit(
    state: AppState,
    editing: Boolean,
) {
    if (enterNewOperand) {
        calculatorAccumulator = null
        calculatorOperator = null
    }
    setAmount(state, removeDigitOrFraction(state, state.currentAmountMagnitude(editing)))
    amountEntryMessage = null
    enterNewOperand = false
}

internal val AppState.amountFractionDigits: Int get() = typedAmountDigits(budgetDisplaySettings?.currencyFractionDigits ?: 2)

private fun TransactionAmountEntryState.enterFractionDigit(
    state: AppState,
    current: Long,
    digit: Int,
): Boolean {
    val typed = fractionDigitsTyped ?: return false
    if (typed < state.amountFractionDigits) {
        setAmount(state, appendAmountFractionDigit(current, digit, typed, state.amountFractionDigits))
        fractionDigitsTyped = typed + 1
    }
    amountEntryMessage = null
    enterNewOperand = false
    return true
}

private fun TransactionAmountEntryState.removeDigitOrFraction(
    state: AppState,
    current: Long,
): Long {
    val typed = fractionDigitsTyped ?: return removeAmountDigit(current)
    fractionDigitsTyped = (typed - 1).takeIf { it >= 0 }
    return removeAmountFractionDigit(current, typed, state.amountFractionDigits)
}

/** Typed digits become whole units and the next ones fill the fraction, as when typing an amount with a decimal point. */
internal fun TransactionAmountEntryState.enterDecimalSeparator(
    state: AppState,
    editing: Boolean,
) {
    if (state.amountFractionDigits == 0 || fractionDigitsTyped != null) return
    val current = if (enterNewOperand) 0L else state.currentAmountMagnitude(editing)
    val whole = startAmountFraction(current, state.amountFractionDigits)
    if (whole == null) {
        amountEntryMessage = state.largestAmountMessage()
        return
    }
    setAmount(state, whole)
    fractionDigitsTyped = 0
    amountEntryMessage = null
    enterNewOperand = false
}

/** The keypad's keys for a new or an edited transaction's amount. */
internal fun TransactionAmountEntryState.keypadActions(
    state: AppState,
    editing: Boolean,
    onDone: () -> Unit,
): AmountKeypadActions =
    AmountKeypadActions(
        onDigit = { enterAmountDigit(state, it, editing) },
        onDelete = { deleteAmountDigit(state, editing) },
        onOperator = { chooseAmountOperator(state, it, editing) },
        onEquals = { calculateAmount(state, editing) },
        onDone = onDone,
        onDecimal = { enterDecimalSeparator(state, editing) },
        onClear = { clearAmount(state) },
    )

/** Long-pressing delete starts the amount again from zero, dropping any half-finished sum. */
internal fun TransactionAmountEntryState.clearAmount(state: AppState) {
    calculatorAccumulator = null
    calculatorOperator = null
    fractionDigitsTyped = null
    amountEntryMessage = null
    enterNewOperand = false
    setAmount(state, 0L)
}
