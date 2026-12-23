package app.tandemforactual.ui.feature.budget.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.MAX_TRANSACTION_AMOUNT_MINOR_UNITS
import app.tandemforactual.ui.core.format.storedHundredths
import app.tandemforactual.ui.core.format.typedUnits
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.amountFractionDigits
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.design.inputs.transactionAmountInputMagnitude
import app.tandemforactual.ui.design.templates.AmountEntryState
import app.tandemforactual.ui.design.templates.AmountTarget
import app.tandemforactual.ui.design.templates.NumberKind
import app.tandemforactual.ui.design.templates.rememberAmountEntryState
import app.tandemforactual.ui.design.templates.resetCalculator
import app.tandemforactual.ui.feature.budget.suggestedHoldAmount
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.transactions_largest_amount

/** Visibility and keypad state of the hold-for-next-month sheet. */
@Stable
internal class HoldSheetState(
    showDialog: MutableState<Boolean>,
    mounted: MutableState<Boolean>,
    amountMinor: MutableState<Long>,
    val entry: AmountEntryState,
) {
    var showDialog by showDialog
    var mounted by mounted
    var amountMinor by amountMinor

    fun open(readyToAssignMinor: Long) {
        amountMinor = suggestedHoldAmount(readyToAssignMinor)
        entry.resetCalculator()
        entry.keypadVisible = true
        showDialog = true
        mounted = true
    }

    /** The held amount as the keypad types it, in the budget's own decimals. */
    fun target(state: AppState): AmountTarget {
        val digits = state.amountFractionDigits
        return AmountTarget(
            NumberKind.MONEY,
            digits,
            read = { typedUnits(amountMinor, digits) },
            write = { amountMinor = transactionAmountInputMagnitude(storedHundredths(it, digits)) },
            largestAmount = typedUnits(MAX_TRANSACTION_AMOUNT_MINOR_UNITS, digits),
            largestAmountMessage = {
                uiText(Res.string.transactions_largest_amount, state.formatCurrency(MAX_TRANSACTION_AMOUNT_MINOR_UNITS))
            },
        )
    }
}

@Composable
internal fun rememberHoldSheetState(
    budgetId: String,
    monthId: String,
    readyToAssignMinor: Long,
): HoldSheetState {
    val showDialog = rememberSaveable(budgetId, monthId) { mutableStateOf(false) }
    val mounted = rememberSaveable(budgetId, monthId) { mutableStateOf(false) }
    val amountMinor = rememberSaveable(budgetId, monthId) { mutableStateOf(readyToAssignMinor.coerceAtLeast(0)) }
    val entry = rememberAmountEntryState(budgetId, monthId, keypadVisible = false)
    return remember(showDialog, mounted, amountMinor, entry) { HoldSheetState(showDialog, mounted, amountMinor, entry) }
}
