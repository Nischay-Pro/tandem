package app.tandemforactual.ui.design.templates

import app.tandemforactual.ui.core.MAX_TRANSACTION_AMOUNT_MINOR_UNITS
import app.tandemforactual.ui.core.format.UiText

/**
 * What the money keypad types into: how many decimals it has, how to read and write it in units of its last decimal,
 * and its largest value with the message shown past it. [onNegative] takes a sum that came out below zero, such as
 * by switching Spending and Income, and returns what to tell the person; a target that returns null refuses it.
 */
internal class AmountTarget(
    val fractionDigits: Int,
    val read: () -> Long,
    val write: (Long) -> Unit,
    val largestAmount: Long = MAX_TRANSACTION_AMOUNT_MINOR_UNITS,
    val largestAmountMessage: () -> UiText,
    val onNegative: (Long) -> UiText? = { null },
)
