package app.tandemforactual.ui.design.templates

/**
 * What the keypad does for each key, whether it's tapped or typed on a hardware keyboard. With [calculates] off it is
 * a plain number pad for whole numbers, percentages and decimals, with no sum keys.
 */
internal class AmountKeypadActions(
    val onDigit: (Int) -> Unit,
    val onDelete: () -> Unit,
    val onOperator: (String) -> Unit,
    val onEquals: () -> Unit,
    val onDone: () -> Unit,
    val onDecimal: (() -> Unit)? = null,
    val onClear: (() -> Unit)? = null,
    val calculates: Boolean = true,
) {
    fun asNumberPad(): AmountKeypadActions = AmountKeypadActions(onDigit, onDelete, onOperator, onEquals, onDone, onDecimal, onClear, false)

    fun withoutDecimal(): AmountKeypadActions =
        AmountKeypadActions(onDigit, onDelete, onOperator, onEquals, onDone, onClear = onClear, calculates = calculates)
}
