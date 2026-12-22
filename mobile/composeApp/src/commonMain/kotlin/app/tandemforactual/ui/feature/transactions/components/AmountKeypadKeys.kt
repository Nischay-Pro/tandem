package app.tandemforactual.ui.feature.transactions.components

import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.inputs.AmountExpression
import app.tandemforactual.ui.design.inputs.AmountOperand
import app.tandemforactual.ui.design.inputs.typedText
import app.tandemforactual.ui.design.inputs.withAmountDigit
import app.tandemforactual.ui.design.inputs.withDecimalPoint
import app.tandemforactual.ui.design.templates.AmountKeypadActions
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.transactions_divide_by_zero

/** The keypad's keys for a new or an edited transaction's amount. */
internal fun TransactionAmountEntryState.keypadActions(
    state: AppState,
    editing: Boolean,
    onDone: () -> Unit,
): AmountKeypadActions = keypadActions(state.amountTarget(editing), onDone)

/** The keypad's keys for [target]; Done finishes any waiting sum first. */
internal fun TransactionAmountEntryState.keypadActions(
    target: AmountTarget,
    onDone: () -> Unit,
): AmountKeypadActions =
    AmountKeypadActions(
        onDigit = { digit -> typeIntoAmount(target) { it.withAmountDigit(digit, target.fractionDigits) } },
        onDelete = { deleteAmountDigit(target) },
        onOperator = { chooseAmountOperator(target, it) },
        onEquals = { finishAmountSum(target) },
        onDone = { if (finishAmountSum(target)) onDone() },
        onDecimal = { typeIntoAmount(target) { it.withDecimalPoint(target.fractionDigits) } },
        onClear = { clearAmount(target) },
    )

private fun TransactionAmountEntryState.showCalculatorError(
    target: AmountTarget,
    sum: AmountExpression,
) {
    amountEntryMessage =
        if (sum.dividesByZero(target.fractionDigits)) {
            uiText(Res.string.transactions_divide_by_zero)
        } else {
            target.largestAmountMessage()
        }
}

private fun TransactionAmountEntryState.currentOperand(target: AmountTarget): AmountOperand =
    if (expression.awaitingOperand) {
        AmountOperand.Typed("")
    } else {
        expression.operands.lastOrNull() ?: AmountOperand.Set(target.read())
    }

private fun AmountTarget.total(sum: AmountExpression): Long? = sum.evaluate(fractionDigits)?.takeIf { it in -largestAmount..largestAmount }

/** Edits the number being typed; a "." anywhere switches the whole sum to decimal mode, which [AmountExpression] reads. */
private fun TransactionAmountEntryState.typeIntoAmount(
    target: AmountTarget,
    edit: (String) -> String?,
) {
    val text = if (enterNewOperand || amountSelected) "" else currentOperand(target).typedText()
    val typed = edit(text) ?: return
    val next = expression.withLastOperand(AmountOperand.Typed(typed))
    val amount = next.amounts(target.fractionDigits)?.last()?.takeIf { it <= target.largestAmount }
    if (amount == null) {
        amountEntryMessage = target.largestAmountMessage()
        return
    }
    expression = next
    amountSelected = false
    enterNewOperand = false
    amountEntryMessage = null
    target.write(amount)
}

private fun TransactionAmountEntryState.chooseAmountOperator(
    target: AmountTarget,
    operator: String,
) {
    amountSelected = false
    enterNewOperand = false
    val current = expression
    if (current.awaitingOperand) {
        expression = current.copy(operators = current.operators.dropLast(1) + operator)
        return
    }
    val started = if (current.operands.isEmpty()) AmountExpression(listOf(AmountOperand.Set(target.read()))) else current
    val total = target.total(started)
    if (total == null) {
        showCalculatorError(target, started)
        return
    }
    expression = started.copy(operators = started.operators + operator)
    amountEntryMessage = null
    target.write(total)
}

/** Works out the waiting sum into the amount; false when it can't, such as dividing by zero, with the reason shown. */
internal fun TransactionAmountEntryState.finishAmountSum(target: AmountTarget): Boolean {
    amountSelected = false
    val sum = expression
    if (sum.operands.isNotEmpty()) {
        val total = target.total(sum)
        if (total == null) {
            showCalculatorError(target, sum)
            return false
        }
        target.write(total)
    }
    expression = AmountExpression()
    amountEntryMessage = null
    enterNewOperand = true
    return true
}

private fun TransactionAmountEntryState.deleteAmountDigit(target: AmountTarget) {
    if (amountSelected) {
        clearAmount(target)
        return
    }
    amountEntryMessage = null
    enterNewOperand = false
    val sum = expression
    val emptyAfterOperator = !sum.awaitingOperand && sum.operands.size > 1 && sum.operands.last() == AmountOperand.Typed("")
    if (sum.awaitingOperand || emptyAfterOperator) {
        val operands = if (emptyAfterOperator) sum.operands.dropLast(1) else sum.operands
        val shorter = AmountExpression(operands, sum.operators.dropLast(1))
        expression = shorter
        shorter.amounts(target.fractionDigits)?.lastOrNull()?.let(target.write)
        return
    }
    typeIntoAmount(target) { it.dropLast(1) }
}

/** Long-pressing delete starts the amount again from zero, dropping any half-finished sum. */
private fun TransactionAmountEntryState.clearAmount(target: AmountTarget) {
    resetCalculator()
    target.write(0L)
}
