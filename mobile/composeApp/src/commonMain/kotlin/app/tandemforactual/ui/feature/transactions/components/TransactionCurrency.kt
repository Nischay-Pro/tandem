package app.tandemforactual.ui.feature.transactions.components

import app.tandemforactual.data.planning.currencyMinorDigits
import app.tandemforactual.ui.core.format.budgetCurrencyCode
import app.tandemforactual.ui.core.format.typedAmountDigits
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.amountFractionDigits

/**
 * The currency the transaction's account is kept in, and how many decimals its amounts are saved with. It isn't [named]
 * when the budget has no currency and neither does the account, so [code] is only the device's.
 */
internal data class TransactionCurrency(
    val code: String,
    val digits: Int,
    val named: Boolean = true,
)

internal fun TandemMobileSession.transactionCurrency(state: AppState): TransactionCurrency {
    val budget = state.budgetCurrencyCode
    val own = planning.accountCurrencies[state.newTransactionAccountId]
    val account = own ?: budget
    val digits = if (account == budget) state.amountFractionDigits else typedAmountDigits(currencyMinorDigits(account))
    return TransactionCurrency(account, digits, named = own != null || state.budgetDisplaySettings?.currencyCode != "")
}
