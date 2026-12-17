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
import app.tandemforactual.ui.design.inputs.AmountExpression
import app.tandemforactual.ui.design.inputs.decodeAmountExpression
import app.tandemforactual.ui.design.inputs.encoded

/** The amount keypad and its calculator, kept across recreation. */
internal class TransactionAmountEntryState(
    keypadVisible: Boolean,
    expression: AmountExpression = AmountExpression(),
    enterNewOperand: Boolean = false,
    amountEntryMessage: UiText? = null,
    amountSelected: Boolean = false,
) {
    var keypadVisible by mutableStateOf(keypadVisible)
    var expression by mutableStateOf(expression)
    var enterNewOperand by mutableStateOf(enterNewOperand)
    var amountEntryMessage by mutableStateOf(amountEntryMessage)
    var amountSelected by mutableStateOf(amountSelected)

    /** A sum waits on the keypad: Save works it out first and checks the result, so Save stays on for it. */
    val sumWaiting: Boolean get() = expression.operators.isNotEmpty()

    companion object {
        val Saver: Saver<TransactionAmountEntryState, Any> =
            listSaver(
                save = {
                    listOf(
                        it.keypadVisible,
                        it.expression.encoded(),
                        it.enterNewOperand,
                        with(UiTextSaver) { save(it.amountEntryMessage) },
                        it.amountSelected,
                    )
                },
                restore = {
                    TransactionAmountEntryState(
                        keypadVisible = it[0] as Boolean,
                        expression = decodeAmountExpression(it[1] as String),
                        enterNewOperand = it[2] as Boolean,
                        amountEntryMessage = it[3]?.let(UiTextSaver::restore),
                        amountSelected = it[4] as Boolean,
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

/** Works out any waiting sum with [finishSum], then hides the keypad, the focused field and the software keyboard; a sum that can't be worked out keeps the keypad open. */
@Composable
internal fun dismissKeypadAction(
    entry: TransactionAmountEntryState,
    finishSum: () -> Boolean,
): () -> Unit {
    val focusManager = LocalFocusManager.current
    val softwareKeyboard = LocalSoftwareKeyboardController.current
    return dismiss@{
        if (!finishSum()) {
            entry.keypadVisible = true
            return@dismiss
        }
        entry.keypadVisible = false
        entry.amountSelected = false
        focusManager.clearFocus()
        softwareKeyboard?.hide()
    }
}

/** Drops a half-finished sum and decimal entry, as when the amount's currency changes. */
internal fun TransactionAmountEntryState.resetCalculator() {
    expression = AmountExpression()
    amountEntryMessage = null
    enterNewOperand = false
    amountSelected = false
}

/** Opens the keypad with an entered amount selected, so the next key replaces it as in Actual's amount fields; a waiting sum carries on. */
internal fun TransactionAmountEntryState.showKeypad(amountMinor: Long) {
    if (keypadVisible) return
    if (expression.operators.isEmpty()) {
        resetCalculator()
        amountSelected = amountMinor != 0L
    }
    keypadVisible = true
}

/** The sum waiting for its next number, such as "12.00 +", or null with none. */
internal fun TransactionAmountEntryState.pendingExpression(
    fractionDigits: Int,
    format: (Long) -> String,
): String? {
    val (left, operator) = expression.pending(fractionDigits) ?: return null
    return "${format(left)} $operator"
}
