package app.tandemforactual.ui.design.inputs

import app.tandemforactual.ui.core.MAX_CURRENCY_FRACTION_DIGITS
import app.tandemforactual.ui.core.MAX_TRANSACTION_AMOUNT_MINOR_UNITS

private const val DECIMAL_POINT = '.'
private const val TYPED_PREFIX = 't'
private const val SET_PREFIX = 's'
private const val ROUND_UP_DIGIT = '5'
private val MAX_TYPED_WHOLE_DIGITS = MAX_TRANSACTION_AMOUNT_MINOR_UNITS.toString().length

/** One number in a keypad sum: digits as typed, or an amount already in minor units, such as the saved amount or a result. */
internal sealed interface AmountOperand {
    /** Digits as typed, such as "345", ".21" or "12.5". */
    data class Typed(
        val text: String,
    ) : AmountOperand

    data class Set(
        val minorUnits: Long,
    ) : AmountOperand
}

/**
 * A keypad sum worked left to right. [operators] has one entry fewer than [operands], or as many while the next number is awaited.
 * Decimal mode: once any typed number has a ".", every typed number reads as a plain decimal, so "3 + .21" is 3.21.
 * With no "." anywhere, typed digits are minor units, so "345" is 3.45.
 */
internal data class AmountExpression(
    val operands: List<AmountOperand> = emptyList(),
    val operators: List<String> = emptyList(),
) {
    val decimal: Boolean get() = operands.any { it is AmountOperand.Typed && DECIMAL_POINT in it.text }

    val awaitingOperand: Boolean get() = operators.isNotEmpty() && operators.size == operands.size

    /** Each number in minor units, or null when any is malformed or past the largest amount. */
    fun amounts(
        fractionDigits: Int,
        decimal: Boolean = this.decimal,
    ): List<Long>? = operands.map { it.minorUnits(decimal, fractionDigits) ?: return null }

    /** The result in minor units, skipping an operator still awaiting its number; null when malformed, too large or dividing by zero. */
    fun evaluate(
        fractionDigits: Int,
        decimal: Boolean = this.decimal,
    ): Long? {
        val amounts = amounts(fractionDigits, decimal)?.takeIf { it.isNotEmpty() } ?: return null
        return amounts.drop(1).zip(operators).fold<Pair<Long, String>, Long?>(amounts.first()) { total, (amount, operator) ->
            total?.let { calculateAmountMinorUnits(it, amount, operator, fractionDigits) }
        }
    }

    /** The sum so far and the operator waiting for the next number, such as 3.00 and "+", or null with no operator. */
    fun pending(fractionDigits: Int): Pair<Long, String>? {
        val operator = operators.lastOrNull() ?: return null
        val left = if (awaitingOperand) this else AmountExpression(operands.dropLast(1), operators.dropLast(1))
        return left.evaluate(fractionDigits, decimal)?.let { it to operator }
    }

    /** True when the last number is a zero that the operator before it divides by. */
    fun dividesByZero(fractionDigits: Int): Boolean =
        operators.getOrNull(operands.size - 2) == "÷" && amounts(fractionDigits)?.lastOrNull() == 0L

    /** This sum with its last number replaced, or [operand] added when the sum is empty or awaits a number. */
    fun withLastOperand(operand: AmountOperand): AmountExpression =
        if (awaitingOperand || operands.isEmpty()) {
            copy(operands = operands + operand)
        } else {
            copy(operands = operands.dropLast(1) + operand)
        }
}

/** The operand in minor units; typed digits read as a decimal in [decimal] mode and as minor units otherwise. */
internal fun AmountOperand.minorUnits(
    decimal: Boolean,
    fractionDigits: Int,
): Long? =
    when (this) {
        is AmountOperand.Set -> minorUnits.takeIf { it in -MAX_TRANSACTION_AMOUNT_MINOR_UNITS..MAX_TRANSACTION_AMOUNT_MINOR_UNITS }
        is AmountOperand.Typed -> typedMinorUnits(text, decimal, fractionDigits)
    }

private fun typedMinorUnits(
    text: String,
    decimal: Boolean,
    fractionDigits: Int,
): Long? {
    val parts = text.split(DECIMAL_POINT)
    val wellFormed =
        parts.size <= (if (decimal) 2 else 1) &&
            parts.all { part -> part.all(Char::isDigit) } &&
            fractionDigits in 0..MAX_CURRENCY_FRACTION_DIGITS
    val whole = parts.first().trimStart('0').takeIf { wellFormed && it.length <= MAX_TYPED_WHOLE_DIGITS } ?: return null
    val wholeValue = whole.toLongOrNull() ?: 0L
    val scale = if (decimal) decimalScale(fractionDigits) else 1L
    val fraction = if (decimal) roundedFraction(parts.getOrElse(1) { "" }, fractionDigits) else 0L
    return (wholeValue * scale + fraction).takeIf {
        wholeValue <= MAX_TRANSACTION_AMOUNT_MINOR_UNITS / scale &&
            it <= MAX_TRANSACTION_AMOUNT_MINOR_UNITS
    }
}

/** The fraction digits in minor units, rounded half up past [fractionDigits] places. */
private fun roundedFraction(
    fraction: String,
    fractionDigits: Int,
): Long {
    val kept = fraction.take(fractionDigits).padEnd(fractionDigits, '0').toLongOrNull() ?: 0L
    val roundsUp = (fraction.getOrNull(fractionDigits) ?: '0') >= ROUND_UP_DIGIT
    return if (roundsUp) kept + 1 else kept
}

/** The digits to keep typing onto: a typed number as it is, or a set amount's minor units, empty for zero. */
internal fun AmountOperand.typedText(): String =
    when (this) {
        is AmountOperand.Typed -> text
        is AmountOperand.Set -> if (minorUnits == 0L) "" else kotlin.math.abs(minorUnits).toString()
    }

/** [this] typed text with [digit] added, or null when its fraction already has [fractionDigits] places. */
internal fun String.withAmountDigit(
    digit: Int,
    fractionDigits: Int,
): String? {
    if (DECIMAL_POINT !in this) return (this + digit).trimStart('0')
    return (this + digit).takeIf { substringAfter(DECIMAL_POINT).length < fractionDigits }
}

/** [this] typed text with a decimal point added, or null when it has one or the currency has no fraction. */
internal fun String.withDecimalPoint(fractionDigits: Int): String? =
    (this + DECIMAL_POINT).takeIf {
        fractionDigits > 0 &&
            DECIMAL_POINT !in this
    }

/** The sum as text that survives recreation, such as "s4000 + t.21". */
internal fun AmountExpression.encoded(): String {
    val operandTokens =
        operands.map { operand ->
            when (operand) {
                is AmountOperand.Typed -> "$TYPED_PREFIX${operand.text}"
                is AmountOperand.Set -> "$SET_PREFIX${operand.minorUnits}"
            }
        }
    val tokens = operandTokens.zip(operators) { operand, operator -> listOf(operand, operator) }.flatten()
    return (tokens + operandTokens.drop(operators.size)).joinToString(" ")
}

/** Reads a sum written by [encoded]. */
internal fun decodeAmountExpression(text: String): AmountExpression {
    if (text.isEmpty()) return AmountExpression()
    val tokens = text.split(' ')
    val operands =
        tokens.filterIndexed { index, _ -> index % 2 == 0 }.map { token ->
            if (token.firstOrNull() ==
                SET_PREFIX
            ) {
                AmountOperand.Set(token.drop(1).toLongOrNull() ?: 0L)
            } else {
                AmountOperand.Typed(token.drop(1))
            }
        }
    return AmountExpression(operands, tokens.filterIndexed { index, _ -> index % 2 == 1 })
}
