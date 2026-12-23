package app.tandemforactual.ui.feature.transactions.components

import app.tandemforactual.ui.core.MAX_TRANSACTION_AMOUNT_MINOR_UNITS
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.storedHundredths
import app.tandemforactual.ui.core.format.typedUnits
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.amountFractionDigits
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.design.inputs.transactionAmountInputMagnitude
import app.tandemforactual.ui.design.templates.AmountTarget
import app.tandemforactual.ui.design.templates.NumberKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.transactions_largest_amount

internal fun AppState.amountTarget(editing: Boolean): AmountTarget {
    val digits = amountFractionDigits
    return AmountTarget(
        NumberKind.MONEY,
        digits,
        read = { typedUnits(currentAmountMagnitude(editing), digits) },
        write = { transactionAmount = formatAmount(transactionAmountInputMagnitude(storedHundredths(it, digits))) },
        largestAmount = typedUnits(MAX_TRANSACTION_AMOUNT_MINOR_UNITS, digits),
        largestAmountMessage = { largestAmountMessage() },
    )
}

private fun AppState.largestAmountMessage(): UiText =
    uiText(Res.string.transactions_largest_amount, formatCurrency(MAX_TRANSACTION_AMOUNT_MINOR_UNITS))

private fun AppState.currentAmountMagnitude(editing: Boolean): Long =
    transactionAmountInputMagnitude(
        if (editing) {
            parseAmountMinorUnits(transactionAmount) ?: selectedTransactionAmountMinor
        } else {
            parseAmountMinorUnits(transactionAmount)
        },
    )
