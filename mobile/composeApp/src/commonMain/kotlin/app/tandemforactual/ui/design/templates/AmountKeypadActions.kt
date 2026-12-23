package app.tandemforactual.ui.design.templates

/**
 * What the keypad does for each key, whether it's tapped or typed on a hardware keyboard. With [calculates] off it is
 * a plain number pad with no sum keys; [onSign] adds a key that flips the sign, only for fields that take negatives, and
 * [hasNext] turns the tick into a key that moves on to the next field.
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
    val onSign: (() -> Unit)? = null,
    val hasNext: Boolean = false,
) {
    fun withoutDecimal(): AmountKeypadActions =
        AmountKeypadActions(onDigit, onDelete, onOperator, onEquals, onDone, null, onClear, calculates, onSign, hasNext)
}
