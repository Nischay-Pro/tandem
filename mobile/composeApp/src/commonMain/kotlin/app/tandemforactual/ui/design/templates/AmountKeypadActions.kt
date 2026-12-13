package app.tandemforactual.ui.design.templates

/** What the keypad does for each key, whether it's tapped or typed on a hardware keyboard. */
internal class AmountKeypadActions(
    val onDigit: (Int) -> Unit,
    val onDelete: () -> Unit,
    val onOperator: (String) -> Unit,
    val onEquals: () -> Unit,
    val onDone: () -> Unit,
    val onDecimal: (() -> Unit)? = null,
    val onClear: (() -> Unit)? = null,
) {
    fun withoutDecimal(): AmountKeypadActions = AmountKeypadActions(onDigit, onDelete, onOperator, onEquals, onDone, onClear = onClear)
}
