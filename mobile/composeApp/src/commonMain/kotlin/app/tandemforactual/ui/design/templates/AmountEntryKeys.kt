package app.tandemforactual.ui.design.templates

import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.design.inputs.AmountExpression
import app.tandemforactual.ui.design.inputs.AmountOperand
import app.tandemforactual.ui.design.inputs.decimalScale
import app.tandemforactual.ui.design.inputs.typedText
import app.tandemforactual.ui.design.inputs.withAmountDigit
import app.tandemforactual.ui.design.inputs.withDecimalPoint
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.transactions_divide_by_zero
import kotlin.math.abs

/**
 * The number pad for a whole number, percentage or decimal [target] that takes no sums: no sum keys, and no decimal
 * key when [target] has no decimals.
 */
internal fun AmountEntryState.numberKeypadActions(
    target: AmountTarget,
    onDone: () -> Unit,
): AmountKeypadActions {
    require(!target.kind.calculates) { "A number pad is for a kind that takes no sums" }
    val keys = keypadActions(target, onDone).asNumberPad()
    return if (target.fractionDigits > 0) keys else keys.withoutDecimal()
}

/** The keypad's keys for [target], with no sum keys unless its kind has them; Done finishes any waiting sum first. */
internal fun AmountEntryState.keypadActions(
    target: AmountTarget,
    onDone: () -> Unit,
): AmountKeypadActions =
    AmountKeypadActions(
        calculates = target.kind.calculates,
        onDigit = { digit -> typeIntoAmount(target) { it.withAmountDigit(digit, target.fractionDigits) } },
        onDelete = { deleteAmountDigit(target) },
        onOperator = { chooseAmountOperator(target, it) },
        onEquals = { finishAmountSum(target) },
        onDone = { if (finishAmountSum(target)) onDone() },
        onDecimal = { typeIntoAmount(target) { it.withDecimalPoint(target.fractionDigits) } },
        onClear = { clearAmount(target) },
    )

private fun AmountEntryState.showCalculatorError(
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

private fun AmountEntryState.currentOperand(target: AmountTarget): AmountOperand =
    if (expression.awaitingOperand) {
        AmountOperand.Typed("")
    } else {
        expression.operands.lastOrNull() ?: AmountOperand.Set(target.read())
    }

private fun AmountTarget.total(sum: AmountExpression): Long? =
    sum.evaluate(fractionDigits, readsAsDecimal(sum))?.takeIf { it in -largestAmount..largestAmount }

/** The digits to keep typing onto: a plain decimal reads back as typed, such as 525 at two decimals as "5.25". */
private fun AmountOperand.typedTextFor(target: AmountTarget): String {
    if (!target.kind.literal || this !is AmountOperand.Set) return typedText()
    val scale = decimalScale(target.fractionDigits)
    val value = abs(minorUnits)
    val fraction = (value % scale).toString().padStart(target.fractionDigits, '0').trimEnd('0')
    return when {
        value == 0L -> ""
        fraction.isEmpty() || target.fractionDigits == 0 -> (value / scale).toString()
        else -> "${value / scale}.$fraction"
    }
}

/** Edits the number being typed; a "." anywhere switches the whole sum to decimal mode, which [AmountExpression] reads. */
private fun AmountEntryState.typeIntoAmount(
    target: AmountTarget,
    edit: (String) -> String?,
) {
    val text = if (enterNewOperand || amountSelected) "" else currentOperand(target).typedTextFor(target)
    val typed = edit(text) ?: return
    val next = expression.withLastOperand(AmountOperand.Typed(typed))
    val amount = next.amounts(target.fractionDigits, target.readsAsDecimal(next))?.last()?.takeIf { it <= target.largestAmount }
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

private fun AmountEntryState.chooseAmountOperator(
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
internal fun AmountEntryState.finishAmountSum(target: AmountTarget): Boolean {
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

private fun AmountEntryState.deleteAmountDigit(target: AmountTarget) {
    amountSelected = false
    amountEntryMessage = null
    enterNewOperand = false
    val sum = expression
    val emptyAfterOperator = !sum.awaitingOperand && sum.operands.size > 1 && sum.operands.last() == AmountOperand.Typed("")
    if (sum.awaitingOperand || emptyAfterOperator) {
        val operands = if (emptyAfterOperator) sum.operands.dropLast(1) else sum.operands
        val shorter = AmountExpression(operands, sum.operators.dropLast(1))
        expression = shorter
        shorter.amounts(target.fractionDigits, target.readsAsDecimal(shorter))?.lastOrNull()?.let(target.write)
        return
    }
    typeIntoAmount(target) { it.dropLast(1) }
}

/** Long-pressing delete starts the amount again from zero, dropping any half-finished sum. */
private fun AmountEntryState.clearAmount(target: AmountTarget) {
    resetCalculator()
    target.write(0L)
}
