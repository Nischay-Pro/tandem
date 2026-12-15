package app.tandemforactual.ui.feature.transactions.components

import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.inputs.amountDigitExceedsLimit
import app.tandemforactual.ui.design.inputs.appendAmountDigit
import app.tandemforactual.ui.design.inputs.appendAmountFractionDigit
import app.tandemforactual.ui.design.inputs.calculateAmountMinorUnits
import app.tandemforactual.ui.design.inputs.removeAmountDigit
import app.tandemforactual.ui.design.inputs.removeAmountFractionDigit
import app.tandemforactual.ui.design.inputs.startAmountFraction
import app.tandemforactual.ui.design.templates.AmountKeypadActions
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.transactions_divide_by_zero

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

private fun AmountTarget.calculatorErrorMessage(
    operator: String,
    currentAmount: Long,
): UiText =
    if (operator == "÷" && currentAmount == 0L) {
        uiText(Res.string.transactions_divide_by_zero)
    } else {
        largestAmountMessage()
    }

private fun TransactionAmountEntryState.enterAmountDigit(
    target: AmountTarget,
    digit: Int,
) {
    val current = if (enterNewOperand || amountSelected) 0L else target.read()
    amountSelected = false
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
    amountSelected = false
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
    amountSelected = false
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
    if (amountSelected) {
        clearAmount(target)
        return
    }
    if (enterNewOperand) {
        calculatorAccumulator = null
        calculatorOperator = null
    }
    target.write(removeDigitOrFraction(target, target.read()))
    amountEntryMessage = null
    enterNewOperand = false
}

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
    val current = if (enterNewOperand || amountSelected) 0L else target.read()
    amountSelected = false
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

/** Long-pressing delete starts the amount again from zero, dropping any half-finished sum. */
private fun TransactionAmountEntryState.clearAmount(target: AmountTarget) {
    resetCalculator()
    target.write(0L)
}
