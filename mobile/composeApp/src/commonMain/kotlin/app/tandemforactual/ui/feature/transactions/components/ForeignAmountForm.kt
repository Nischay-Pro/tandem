package app.tandemforactual.ui.feature.transactions.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import app.tandemforactual.data.planning.exchangeRate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.session.planning.useRecentCurrency
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.amountFractionDigits
import app.tandemforactual.ui.design.feedback.HapticEvent
import app.tandemforactual.ui.design.feedback.rememberTandemHaptics
import app.tandemforactual.ui.design.templates.AmountEntryState
import app.tandemforactual.ui.design.templates.AmountTarget
import app.tandemforactual.ui.design.templates.finishAmountSum
import app.tandemforactual.ui.design.templates.keypadActions
import kotlinx.coroutines.launch

/**
 * The amount's currency and what it's converted with: everything the editor needs to show and change it. Picking a
 * currency tells [onCurrencyUsed]; [splitsFee] lets this transaction record a foreign transaction fee as its own line.
 */
internal class ForeignAmountForm(
    val entry: ForeignAmountEntry,
    val account: TransactionCurrency,
    val amountEntry: AmountEntryState,
    val recentCurrencies: List<String> = emptyList(),
    val onCurrencyUsed: (String) -> Unit = {},
    val splitsFee: Boolean = false,
) {
    val foreign: String? get() = entry.foreignTo(account)

    /** The currency to show for the amount; null while a budget without one hasn't had one picked. */
    val shownCurrency: String? get() = foreign ?: account.code.takeIf { account.named || entry.accountCurrencyChosen }

    /** True while the amount is in another currency and there's no rate to convert it with. */
    val needsRate: Boolean get() = foreign != null && exchangeRate(entry.rateText) == null

    /** Runs [save], or asks for the rate first when there's none. */
    fun unlessRateMissing(save: () -> Unit) {
        if (!needsRate) return save()
        entry.saveBlocked = true
        entry.rateRequested = true
    }

    /** What the keypad types into: the foreign amount while there is one, otherwise the transaction's amount. */
    fun amountTarget(
        state: AppState,
        editing: Boolean,
    ): AmountTarget = if (foreign != null) entry.amountTarget(state, account) else state.amountTarget(editing)

    /** Works out a sum still waiting on the keypad; false, with the reason shown, when it can't be. */
    fun finishSum(
        state: AppState,
        editing: Boolean,
    ): Boolean = amountEntry.finishAmountSum(amountTarget(state, editing))

    /** What a save that the form turns down does, such as the reject haptic. */
    var onReject: () -> Unit = {}

    /**
     * Saves once the rate is known. A waiting sum is worked out first, and the form's own checks run again on the new
     * amount: if they fail, such as a split that no longer adds up, nothing is saved and [onReject] runs while the form
     * shows why. A sum that can't be worked out shows the reason, and one that turned spending into income, or income
     * into spending, waits for another tap so the change is seen first.
     */
    fun saveAfterSum(
        state: AppState,
        editing: Boolean,
        dismissKeypad: () -> Unit,
        canSave: () -> Boolean,
        save: () -> Unit,
    ) {
        val sumWaiting = amountEntry.sumWaiting
        val type = state.transactionType
        if (!finishSum(state, editing)) return
        if (state.transactionType != type) return onReject()
        dismissKeypad()
        if (sumWaiting && !canSave()) {
            onReject()
            return
        }
        unlessRateMissing(save)
    }

    /** The amount keypad, typing into the foreign amount while there is one. */
    fun keypad(
        state: AppState,
        layout: TransactionFormLayout,
        editing: Boolean,
        onDone: () -> Unit,
    ): @Composable (Modifier) -> Unit =
        { modifier ->
            val actions = amountEntry.keypadActions(amountTarget(state, editing), onDone)
            TransactionFormKeypad(state, layout, actions, modifier, if (foreign != null) entry.digits else state.amountFractionDigits)
        }
}

/** The editor's foreign amount for the transaction being added or edited under [key], looking its rate up as needed. */
@Composable
internal fun rememberForeignAmountForm(
    state: AppState,
    mobileSession: TandemMobileSession,
    amountEntry: AmountEntryState,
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
            onCurrencyUsed = { code ->
                scope.launch {
                    mobileSession.finishing(
                        state.selectedBudgetId,
                        failed = { false },
                    ) { budget -> mobileSession.planning.useRecentCurrency(budget, code) }
                }
            },
            splitsFee = splitsFee,
        )
    val haptics = rememberTandemHaptics()
    form.onReject = { haptics.perform(HapticEvent.REJECT) }
    ForeignRateLookupEffect(state, mobileSession, form.entry, form.account)
    ForeignFeeEffect(state, form)
    return form
}
