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

/** The amount keypad and its calculator, kept across recreation. */
internal class TransactionAmountEntryState(
    keypadVisible: Boolean,
    calculatorAccumulator: Long? = null,
    calculatorOperator: String? = null,
    enterNewOperand: Boolean = false,
    amountEntryMessage: UiText? = null,
    fractionDigitsTyped: Int? = null,
    amountSelected: Boolean = false,
) {
    var keypadVisible by mutableStateOf(keypadVisible)
    var calculatorAccumulator by mutableStateOf(calculatorAccumulator)
    var calculatorOperator by mutableStateOf(calculatorOperator)
    var enterNewOperand by mutableStateOf(enterNewOperand)
    var amountEntryMessage by mutableStateOf(amountEntryMessage)
    var fractionDigitsTyped by mutableStateOf(fractionDigitsTyped)
    var amountSelected by mutableStateOf(amountSelected)

    companion object {
        val Saver: Saver<TransactionAmountEntryState, Any> =
            listSaver(
                save = {
                    listOf(
                        it.keypadVisible,
                        it.calculatorAccumulator,
                        it.calculatorOperator,
                        it.enterNewOperand,
                        it.fractionDigitsTyped,
                        with(UiTextSaver) { save(it.amountEntryMessage) },
                        it.amountSelected,
                    )
                },
                restore = {
                    TransactionAmountEntryState(
                        keypadVisible = it[0] as Boolean,
                        calculatorAccumulator = it[1] as Long?,
                        calculatorOperator = it[2] as String?,
                        enterNewOperand = it[3] as Boolean,
                        fractionDigitsTyped = it[4] as Int?,
                        amountEntryMessage = it[5]?.let(UiTextSaver::restore),
                        amountSelected = it[6] as Boolean,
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

/** Hides the keypad, the focused field and the software keyboard. */
@Composable
internal fun dismissKeypadAction(entry: TransactionAmountEntryState): () -> Unit {
    val focusManager = LocalFocusManager.current
    val softwareKeyboard = LocalSoftwareKeyboardController.current
    return {
        entry.keypadVisible = false
        entry.fractionDigitsTyped = null
        entry.amountSelected = false
        focusManager.clearFocus()
        softwareKeyboard?.hide()
    }
}

/** Drops a half-finished sum and decimal entry, as when the amount's currency changes. */
internal fun TransactionAmountEntryState.resetCalculator() {
    calculatorAccumulator = null
    calculatorOperator = null
    fractionDigitsTyped = null
    amountEntryMessage = null
    enterNewOperand = false
    amountSelected = false
}

/** Opens the keypad with an entered amount selected, so the next key replaces it as in Actual's amount fields. */
internal fun TransactionAmountEntryState.showKeypad(amountMinor: Long) {
    if (keypadVisible) return
    resetCalculator()
    amountSelected = amountMinor != 0L
    keypadVisible = true
}

/** The sum waiting for its next number, such as "12.00 +", or null with none. */
internal fun TransactionAmountEntryState.pendingExpression(format: (Long) -> String): String? {
    val left = calculatorAccumulator ?: return null
    val operator = calculatorOperator ?: return null
    return "${format(left)} $operator"
}
