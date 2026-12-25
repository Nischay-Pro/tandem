package app.tandemforactual.ui.feature.transactions.components

import app.tandemforactual.ui.core.INCOME
import app.tandemforactual.ui.core.MAX_TRANSACTION_AMOUNT_MINOR_UNITS
import app.tandemforactual.ui.core.SPENDING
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
import app.tandemforactual.ui.feature.transactions.selectTransactionType
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.transactions_amount_now_income
import app.tandemforactual.ui.generated.resources.transactions_amount_now_spending
import app.tandemforactual.ui.generated.resources.transactions_largest_amount

internal fun AppState.amountTarget(editing: Boolean): AmountTarget {
    val digits = amountFractionDigits
    return AmountTarget(
        digits,
        read = { typedUnits(currentAmountMagnitude(editing), digits) },
        write = { transactionAmount = formatAmount(transactionAmountInputMagnitude(storedHundredths(it, digits))) },
        largestAmount = typedUnits(MAX_TRANSACTION_AMOUNT_MINOR_UNITS, digits),
        largestAmountMessage = { largestAmountMessage() },
        onNegative = { total -> takeNegativeAmount(total, digits) },
    )
}

/** A sum below zero turns spending into income and the other way round, so the amount shown is what was typed, not its opposite. */
private fun AppState.takeNegativeAmount(
    total: Long,
    digits: Int,
): UiText? {
    val flipped =
        when {
            transactionSplit != null || selectedTransactionSplit != null -> return null
            transactionType == SPENDING -> INCOME
            transactionType == INCOME -> SPENDING
            else -> return null
        }
    selectTransactionType(this, flipped)
    transactionAmount = formatAmount(transactionAmountInputMagnitude(storedHundredths(-total, digits)))
    return uiText(if (flipped == INCOME) Res.string.transactions_amount_now_income else Res.string.transactions_amount_now_spending)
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
