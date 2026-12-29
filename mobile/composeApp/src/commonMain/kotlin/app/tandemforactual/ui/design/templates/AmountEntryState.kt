package app.tandemforactual.ui.design.templates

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
internal class AmountEntryState(
    keypadVisible: Boolean,
    expression: AmountExpression = AmountExpression(),
    enterNewOperand: Boolean = false,
    amountEntryMessage: UiText? = null,
    amountSelected: Boolean = false,
    amountEntryNote: UiText? = null,
) {
    var keypadVisible by mutableStateOf(keypadVisible)
    var expression by mutableStateOf(expression)
    var enterNewOperand by mutableStateOf(enterNewOperand)
    var amountEntryMessage by mutableStateOf(amountEntryMessage)
    var amountSelected by mutableStateOf(amountSelected)

    /** What the person should know about the amount, such as a sum below zero turning spending into income; not an error. */
    var amountEntryNote by mutableStateOf(amountEntryNote)

    /** A sum waits on the keypad: Save works it out first and checks the result, so Save stays on for it. */
    val sumWaiting: Boolean get() = expression.operators.isNotEmpty()

    companion object {
        val Saver: Saver<AmountEntryState, Any> =
            listSaver(
                save = {
                    listOf(
                        it.keypadVisible,
                        it.expression.encoded(),
                        it.enterNewOperand,
                        with(UiTextSaver) { save(it.amountEntryMessage) },
                        it.amountSelected,
                        with(UiTextSaver) { save(it.amountEntryNote) },
                    )
                },
                restore = {
                    AmountEntryState(
                        keypadVisible = it[0] as Boolean,
                        expression = decodeAmountExpression(it[1] as String),
                        enterNewOperand = it[2] as Boolean,
                        amountEntryMessage = it[3]?.let(UiTextSaver::restore),
                        amountSelected = it[4] as Boolean,
                        amountEntryNote = it[5]?.let(UiTextSaver::restore),
                    )
                },
            )
    }
}

@Composable
internal fun rememberAmountEntryState(
    vararg keys: Any?,
    keypadVisible: Boolean,
): AmountEntryState =
    rememberSaveable(*keys, saver = AmountEntryState.Saver) {
        AmountEntryState(keypadVisible)
    }

/** Works out any waiting sum with [finishSum], then hides the keypad, the focused field and the software keyboard; a sum that can't be worked out keeps the keypad open. */
@Composable
internal fun dismissKeypadAction(
    entry: AmountEntryState,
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
internal fun AmountEntryState.resetCalculator() {
    expression = AmountExpression()
    amountEntryMessage = null
    amountEntryNote = null
    enterNewOperand = false
    amountSelected = false
}

/** Opens the keypad with an entered amount selected, so the next key replaces it as in Actual's amount fields; a waiting sum carries on. */
internal fun AmountEntryState.showKeypad(amountMinor: Long) {
    if (keypadVisible) return
    if (expression.operators.isEmpty()) {
        resetCalculator()
        amountSelected = amountMinor != 0L
    }
    keypadVisible = true
}

/** The sum waiting for its next number, such as "12.00 +", or null with none. */
internal fun AmountEntryState.pendingExpression(
    fractionDigits: Int,
    format: (Long) -> String,
): String? {
    val (left, operator) = expression.pending(fractionDigits) ?: return null
    return "${format(left)} $operator"
}
