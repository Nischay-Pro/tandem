package app.tandemforactual.ui.feature.transactions.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import app.tandemforactual.data.planning.exchangeRate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.useRecentCurrency
import app.tandemforactual.ui.core.state.AppState
import kotlinx.coroutines.launch

/**
 * The amount's currency and what it's converted with: everything the editor needs to show and change it. Picking a
 * currency tells [onCurrencyUsed]; [splitsFee] lets this transaction record a foreign transaction fee as its own line.
 */
internal class ForeignAmountForm(
    val entry: ForeignAmountEntry,
    val account: TransactionCurrency,
    val amountEntry: TransactionAmountEntryState,
    val recentCurrencies: List<String> = emptyList(),
    val onCurrencyUsed: (String) -> Unit = {},
    val splitsFee: Boolean = false,
) {
    val foreign: String? get() = entry.foreignTo(account)

    /** True while the amount is in another currency and there's no rate to convert it with. */
    val needsRate: Boolean get() = foreign != null && exchangeRate(entry.rateText) == null

    /** Runs [save], or asks for the rate first when there's none. */
    fun unlessRateMissing(save: () -> Unit) {
        if (!needsRate) return save()
        entry.saveBlocked = true
        entry.rateRequested = true
    }

    /** The amount keypad, typing into the foreign amount while there is one. */
    fun keypad(
        state: AppState,
        layout: TransactionFormLayout,
        editing: Boolean,
        onDone: () -> Unit,
    ): @Composable (Modifier) -> Unit =
        { modifier ->
            val typingForeign = foreign != null
            val actions =
                if (typingForeign) {
                    amountEntry.keypadActions(entry.amountTarget(state, account), onDone)
                } else {
                    amountEntry.keypadActions(state, editing, onDone)
                }
            TransactionFormKeypad(state, layout, actions, modifier, if (typingForeign) entry.digits else state.amountFractionDigits)
        }
}

/** The editor's foreign amount for the transaction being added or edited under [key], looking its rate up as needed. */
@Composable
internal fun rememberForeignAmountForm(
    state: AppState,
    mobileSession: TandemMobileSession,
    amountEntry: TransactionAmountEntryState,
    key: Any?,
    splitsFee: Boolean = false,
): ForeignAmountForm {
    val account = mobileSession.transactionCurrency(state)
    val entry = rememberForeignAmountEntry(state, key)
    val card = mobileSession.planning.foreignTransactionFees[state.newTransactionAccountId]
    entry.cardFee = card
    entry.defaultFeeLabel = defaultForeignFeeLabel(state, card, account.code)
    val scope = rememberCoroutineScope()
    val form =
        ForeignAmountForm(
            entry,
            account,
            amountEntry,
            mobileSession.planning.recentCurrencies,
            onCurrencyUsed = { code -> scope.launch { mobileSession.planning.useRecentCurrency(state.selectedBudgetId, code) } },
            splitsFee = splitsFee,
        )
    ForeignRateLookupEffect(state, mobileSession, form.entry, form.account)
    ForeignFeeEffect(state, form)
    return form
}
