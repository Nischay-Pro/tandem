package app.tandemforactual.ui.feature.transactions.components

import app.tandemforactual.ui.core.MAX_TRANSACTION_AMOUNT_MINOR_UNITS
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.typedAmountDigits
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.design.inputs.transactionAmountInputMagnitude
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.transactions_largest_amount

/** What the keypad types into: how many decimals it has, how to read and write it, and the message past its largest amount. */
internal class AmountTarget(
    val fractionDigits: Int,
    val read: () -> Long,
    val write: (Long) -> Unit,
    val largestAmountMessage: () -> UiText,
)

internal fun AppState.amountTarget(editing: Boolean): AmountTarget =
    AmountTarget(
        amountFractionDigits,
        read = { currentAmountMagnitude(editing) },
        write = { transactionAmount = formatAmount(transactionAmountInputMagnitude(it)) },
        largestAmountMessage = { largestAmountMessage() },
    )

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

internal val AppState.amountFractionDigits: Int get() = typedAmountDigits(budgetDisplaySettings?.currencyFractionDigits ?: 2)
