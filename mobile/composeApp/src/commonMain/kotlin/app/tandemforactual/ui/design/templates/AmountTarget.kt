package app.tandemforactual.ui.design.templates

import app.tandemforactual.ui.core.MAX_TRANSACTION_AMOUNT_MINOR_UNITS
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.design.inputs.AmountExpression

/**
 * What a number is, chosen for every keypad field and never guessed.
 * - [MONEY]: digits are cents until a "." switches the whole sum to decimals; + - × ÷ work.
 * - [PERCENT]: digits are what they say, so 5 is 5 and 5.25 is 5.25; no sum keys. The field shows the % itself.
 * - [DECIMAL]: a plain decimal such as a rate or a share count; same entry rules as [PERCENT].
 * - [WHOLE]: a count such as days, months or years: no "." and no sum keys.
 */
internal enum class NumberKind(
    val literal: Boolean,
    val calculates: Boolean,
) {
    MONEY(literal = false, calculates = true),
    PERCENT(literal = true, calculates = false),
    DECIMAL(literal = true, calculates = false),
    WHOLE(literal = false, calculates = false),
}

/**
 * What the keypad types into: its [kind], how many decimals it has (0 for a whole number), how to read and write it in
 * units of its last decimal, and its largest value with the message shown past it.
 */
internal class AmountTarget(
    val kind: NumberKind,
    val fractionDigits: Int,
    val read: () -> Long,
    val write: (Long) -> Unit,
    val largestAmount: Long = MAX_TRANSACTION_AMOUNT_MINOR_UNITS,
    val largestAmountMessage: () -> UiText,
) {
    /** Whether typed digits of [sum] read as a plain decimal rather than as minor units. */
    fun readsAsDecimal(sum: AmountExpression): Boolean = kind.literal || sum.decimal
}
