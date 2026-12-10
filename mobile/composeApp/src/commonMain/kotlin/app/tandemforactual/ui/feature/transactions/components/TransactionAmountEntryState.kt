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

/** What the keypad types into: how many decimals it has, how to read and write it, and the message past its largest amount. */
internal class AmountTarget(
    val fractionDigits: Int,
    val read: () -> Long,
    val write: (Long) -> Unit,
    val largestAmountMessage: () -> UiText,
)

private fun AppState.amountTarget(editing: Boolean): AmountTarget =
    AmountTarget(
        amountFractionDigits,
        read = { currentAmountMagnitude(editing) },
        write = { transactionAmount = formatAmount(transactionAmountInputMagnitude(it)) },
        largestAmountMessage = { largestAmountMessage() },
    )

private fun AmountTarget.calculatorErrorMessage(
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

private fun TransactionAmountEntryState.enterAmountDigit(
    target: AmountTarget,
    digit: Int,
) {
    val current = if (enterNewOperand) 0L else target.read()
    if (enterFractionDigit(target, current, digit)) return
    val exceededLimit = amountDigitExceedsLimit(current, digit)
    target.write(appendAmountDigit(current, digit))
    amountEntryMessage =
        if (exceededLimit) {
            target.largestAmountMessage()
        } else {
            null
        }
    enterNewOperand = false
}

private fun TransactionAmountEntryState.chooseAmountOperator(
    target: AmountTarget,
    operator: String,
) {
    val previous = calculatorAccumulator
    val pending = calculatorOperator
    val currentAmount = target.read()
    if (previous != null && pending != null && !enterNewOperand) {
        val result = calculateAmountMinorUnits(previous, currentAmount, pending, target.fractionDigits)
        if (result == null) {
            amountEntryMessage = target.calculatorErrorMessage(pending, currentAmount)
            return
        }
        target.write(result)
        calculatorAccumulator = kotlin.math.abs(result)
    } else if (previous == null) {
        calculatorAccumulator = currentAmount
    }
    amountEntryMessage = null
    calculatorOperator = operator
    fractionDigitsTyped = null
    enterNewOperand = true
}

private fun TransactionAmountEntryState.calculateAmount(target: AmountTarget) {
    val previous = calculatorAccumulator
    val operator = calculatorOperator
    if (previous != null && operator != null) {
        val currentAmount = target.read()
        val result =
            if (enterNewOperand) {
                previous
            } else {
                calculateAmountMinorUnits(previous, currentAmount, operator, target.fractionDigits)
            }
        if (result == null) {
            amountEntryMessage = target.calculatorErrorMessage(operator, currentAmount)
            return
        }
        target.write(result)
    }
    amountEntryMessage = null
    calculatorAccumulator = null
    calculatorOperator = null
    fractionDigitsTyped = null
    enterNewOperand = true
}

private fun TransactionAmountEntryState.deleteAmountDigit(target: AmountTarget) {
    if (enterNewOperand) {
        calculatorAccumulator = null
        calculatorOperator = null
    }
    target.write(removeDigitOrFraction(target, target.read()))
    amountEntryMessage = null
    enterNewOperand = false
}

internal val AppState.amountFractionDigits: Int get() = typedAmountDigits(budgetDisplaySettings?.currencyFractionDigits ?: 2)

private fun TransactionAmountEntryState.enterFractionDigit(
    target: AmountTarget,
    current: Long,
    digit: Int,
): Boolean {
    val typed = fractionDigitsTyped ?: return false
    if (typed < target.fractionDigits) {
        target.write(appendAmountFractionDigit(current, digit, typed, target.fractionDigits))
        fractionDigitsTyped = typed + 1
    }
    amountEntryMessage = null
    enterNewOperand = false
    return true
}

private fun TransactionAmountEntryState.removeDigitOrFraction(
    target: AmountTarget,
    current: Long,
): Long {
    val typed = fractionDigitsTyped ?: return removeAmountDigit(current)
    fractionDigitsTyped = (typed - 1).takeIf { it >= 0 }
    return removeAmountFractionDigit(current, typed, target.fractionDigits)
}

/** Typed digits become whole units and the next ones fill the fraction, as when typing an amount with a decimal point. */
private fun TransactionAmountEntryState.enterDecimalSeparator(target: AmountTarget) {
    if (target.fractionDigits == 0 || fractionDigitsTyped != null) return
    val current = if (enterNewOperand) 0L else target.read()
    val whole = startAmountFraction(current, target.fractionDigits)
    if (whole == null) {
        amountEntryMessage = target.largestAmountMessage()
        return
    }
    target.write(whole)
    fractionDigitsTyped = 0
    amountEntryMessage = null
    enterNewOperand = false
}

/** The keypad's keys for a new or an edited transaction's amount. */
internal fun TransactionAmountEntryState.keypadActions(
    state: AppState,
    editing: Boolean,
    onDone: () -> Unit,
): AmountKeypadActions = keypadActions(state.amountTarget(editing), onDone)

/** The keypad's keys for [target]. */
internal fun TransactionAmountEntryState.keypadActions(
    target: AmountTarget,
    onDone: () -> Unit,
): AmountKeypadActions =
    AmountKeypadActions(
        onDigit = { enterAmountDigit(target, it) },
        onDelete = { deleteAmountDigit(target) },
        onOperator = { chooseAmountOperator(target, it) },
        onEquals = { calculateAmount(target) },
        onDone = onDone,
        onDecimal = { enterDecimalSeparator(target) },
        onClear = { clearAmount(target) },
    )

/** Drops a half-finished sum and decimal entry, as when the amount's currency changes. */
internal fun TransactionAmountEntryState.resetCalculator() {
    calculatorAccumulator = null
    calculatorOperator = null
    fractionDigitsTyped = null
    amountEntryMessage = null
    enterNewOperand = false
}

/** Long-pressing delete starts the amount again from zero, dropping any half-finished sum. */
private fun TransactionAmountEntryState.clearAmount(target: AmountTarget) {
    resetCalculator()
    target.write(0L)
}
