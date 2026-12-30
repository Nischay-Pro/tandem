@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts.crypto

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.CryptoHolding
import app.tandemforactual.data.planning.CryptoMath
import app.tandemforactual.ui.core.HIDDEN_AMOUNT
import app.tandemforactual.ui.core.format.budgetCurrencyCode
import app.tandemforactual.ui.core.format.maskedAccountMoney
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.transactions.createTransaction
import app.tandemforactual.ui.core.session.transactions.deleteTransaction
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.feature.accounts.HoldingsAdjustmentDialog
import app.tandemforactual.ui.feature.accounts.rememberBalanceToday
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_balance_adjustment_note
import app.tandemforactual.ui.generated.resources.accounts_holdings_in_sync
import app.tandemforactual.ui.generated.resources.accounts_holdings_reconcile
import app.tandemforactual.ui.generated.resources.accounts_holdings_reconcile_detail
import app.tandemforactual.ui.generated.resources.crypto_account_balance
import app.tandemforactual.ui.generated.resources.crypto_account_detail
import app.tandemforactual.ui.generated.resources.crypto_account_no_value
import app.tandemforactual.ui.generated.resources.crypto_account_value
import app.tandemforactual.ui.generated.resources.crypto_balance_updated
import com.composables.icons.lucide.Bitcoin
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Scale
import com.composables.icons.lucide.WalletCards
import kotlin.uuid.Uuid
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** A linked account's coins against its balance in Actual, with one tap to bring the balance to their value. */
@Composable
internal fun CryptoAccountSection(
    state: AppState,
    mobileSession: TandemMobileSession,
    account: LiveAccountSummary,
    holdings: List<CryptoHolding>,
) {
    val planning = mobileSession.planning
    val accountCurrency = planning.accountCurrencies[account.id] ?: state.budgetCurrencyCode
    val target =
        remember(holdings, state.cryptoPricesEnabled, accountCurrency, state.budgetCurrencyCode, planning.exchangeRates) {
            CryptoMath.accountValueMinor(
                holdings,
                state.cryptoPricesEnabled,
                accountCurrency,
                state.budgetCurrencyCode,
                planning.exchangeRates,
            )
        }
    val balance = rememberBalanceToday(state, mobileSession, account)
    val money = { minor: Long -> state.maskedAccountMoney(minor, accountCurrency) }
    SectionCard(maskedName(account.name), detail = stringResource(Res.string.crypto_account_detail)) {
        ListRow(
            stringResource(Res.string.crypto_account_value),
            trailing = target?.let(money) ?: stringResource(Res.string.crypto_account_no_value),
            leading = RowLeading.Icon(Lucide.Bitcoin),
            options = ListRowOptions(showChevron = false, muted = target == null),
        )
        DividerLine()
        ListRow(
            stringResource(Res.string.crypto_account_balance),
            trailing = money(balance),
            options = ListRowOptions(showChevron = false),
            leading = RowLeading.Icon(Lucide.WalletCards),
        )
        if (target != null && !state.readOnlyMode) {
            DividerLine()
            val figures = ReconcileFigures(accountCurrency, balance, (target - balance).takeIf { it != 0L })
            CryptoReconcileRow(state, mobileSession, account, figures, money)
        }
    }
}

private data class ReconcileFigures(
    val currency: String,
    val balance: Long,
    val adjustment: Long?,
)

@Composable
private fun CryptoReconcileRow(
    state: AppState,
    mobileSession: TandemMobileSession,
    account: LiveAccountSummary,
    figures: ReconcileFigures,
    money: (Long) -> String,
) {
    val (currency, balance, adjustment) = figures
    val scope = rememberCoroutineScope()
    var saving by remember(account.id) { mutableStateOf(false) }
    var asking by remember(account.id) { mutableStateOf(false) }
    if (adjustment == null) {
        ListRow(
            stringResource(Res.string.accounts_holdings_in_sync),
            leading = RowLeading.Icon(Lucide.Scale),
            options = ListRowOptions(showChevron = false, muted = true),
        )
        return
    }
    val signed = money(adjustment).let { if (adjustment > 0 && it != HIDDEN_AMOUNT) "+$it" else it }
    HoldingsAdjustmentDialog(asking, state, currency, balance, adjustment, onDismissRequest = { asking = false }) {
        asking = false
        saving = true
        scope.launch {
            try {
                mobileSession.adjustBalanceWithUndo(state, account.id, adjustment)
            } finally {
                saving = false
            }
        }
    }
    ListRow(
        stringResource(Res.string.accounts_holdings_reconcile),
        stringResource(Res.string.accounts_holdings_reconcile_detail, signed),
        leading = RowLeading.Icon(Lucide.Scale),
        options = ListRowOptions(muted = saving),
        onClick = { asking = true }.takeUnless { saving || account.closed || mobileSession.isPerformingBudgetAction },
    )
}

/** Adds the balance adjustment through the pending changes, with an undo that takes it back out. */
private suspend fun TandemMobileSession.adjustBalanceWithUndo(
    state: AppState,
    accountId: String,
    adjustmentMinor: Long,
) {
    val budgetId = state.selectedBudgetId
    val transactionId = Uuid.random().toString()
    val saved =
        transactions.createTransaction(
            budgetId = budgetId,
            accountId = accountId,
            payeeId = null,
            categoryId = null,
            amountText = state.formatAmount(adjustmentMinor),
            dateText = platformTodayIsoDate(),
            notes = getString(Res.string.accounts_balance_adjustment_note),
            encryptionPassword = state.encryptedPassword.takeIf { it.isNotBlank() },
            displaySettings = state.budgetDisplaySettings,
            transactionId = transactionId,
            waitsForSend = true,
        )
    if (saved) {
        transactions.showUndoNotice(uiText(Res.string.crypto_balance_updated), budgetId) {
            transactions.deleteTransaction(budgetId, transactionId)
        }
    }
}
