package app.tandemforactual.ui.feature.transactions.components

import app.tandemforactual.data.planning.currencyMinorDigits
import app.tandemforactual.ui.core.format.budgetCurrencyCode
import app.tandemforactual.ui.core.format.typedAmountDigits
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.amountFractionDigits

/** The currency the transaction's account is kept in, and how many decimals its amounts are saved with. */
internal data class TransactionCurrency(
    val code: String,
    val digits: Int,
)

internal fun TandemMobileSession.transactionCurrency(state: AppState): TransactionCurrency {
    val budget = state.budgetCurrencyCode
    val account = planning.accountCurrencies[state.newTransactionAccountId] ?: budget
    val digits = if (account == budget) state.amountFractionDigits else typedAmountDigits(currencyMinorDigits(account))
    return TransactionCurrency(account, digits)
}
