package app.tandemforactual.ui.feature.sharedbills

import app.tandemforactual.data.planning.PaymentCandidate
import app.tandemforactual.data.planning.SharedBill
import app.tandemforactual.data.planning.SharedBillMember
import app.tandemforactual.data.planning.SharedBills
import app.tandemforactual.data.planning.TaggedPayment
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.INCOME
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.parseAmountMinorUnits
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.transactions.createTransaction
import app.tandemforactual.ui.core.session.transactions.updateTransaction
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.PendingBillTags

/** Rewrites an incoming payment's notes, then syncs so the budget file has the tags too. */
internal suspend fun TandemMobileSession.retagPayment(
    state: AppState,
    paymentId: String,
    amountMinor: Long,
    notes: String,
    onSaved: () -> Unit = {},
): Boolean {
    val saved =
        transactions.updateTransaction(
            budgetId = state.selectedBudgetId,
            transactionId = paymentId,
            amountText = formatAmount(amountMinor, state.budgetDisplaySettings),
            notes = notes,
            originalAmountMinor = amountMinor,
            transactionType = INCOME,
            displaySettings = state.budgetDisplaySettings,
        )
    if (saved) onSaved()
    if (saved) synchronize(state.selectedBudgetId, state.encryptedPassword.takeIf { it.isNotBlank() })
    return saved
}

internal suspend fun TandemMobileSession.tagPayment(
    state: AppState,
    bill: SharedBill,
    member: SharedBillMember,
    payment: PaymentCandidate,
): Boolean {
    val notes = SharedBills.tagNotes(payment.notes, bill, member)
    return retagPayment(state, payment.id, payment.amountMinor, notes) {
        PendingBillTags.tagged(state.selectedBudgetId, bill.tag, TaggedPayment(payment.id, payment.date, payment.amountMinor, notes))
    }
}

/** Takes [bill]'s tags off a payment read from the budget file; [localId] is the device's id for it. */
internal suspend fun TandemMobileSession.untagPayment(
    state: AppState,
    bill: SharedBill,
    payment: TaggedPayment,
    localId: String,
): Boolean =
    retagPayment(state, localId, payment.amountMinor, SharedBills.untagNotes(payment.notes, bill)) {
        PendingBillTags.untagged(state.selectedBudgetId, bill.tag, payment.id, localId)
    }

/** What a member paid in cash or by check, from what was typed: only an amount above zero counts as their payment. */
internal fun cashPaymentMinor(
    text: String,
    settings: BudgetDisplaySettings?,
): Long? = parseAmountMinorUnits(text, settings)?.takeIf { it > 0 }

/** Adds money in that never reached a bank, like cash, with the bill's and the person's tags. */
internal suspend fun TandemMobileSession.recordPayment(
    state: AppState,
    bill: SharedBill,
    member: SharedBillMember,
    accountId: String,
    amountMinor: Long,
    date: String,
    note: String,
): Boolean {
    if (amountMinor <= 0) return false
    val notes = SharedBills.tagNotes(note, bill, member)
    val saved =
        transactions.createTransaction(
            budgetId = state.selectedBudgetId,
            accountId = accountId,
            payeeId = null,
            categoryId = null,
            amountText = formatAmount(amountMinor, state.budgetDisplaySettings),
            dateText = date,
            notes = notes,
            encryptionPassword = state.encryptedPassword.takeIf { it.isNotBlank() },
            displaySettings = state.budgetDisplaySettings,
        )
    if (saved) PendingBillTags.tagged(state.selectedBudgetId, bill.tag, TaggedPayment("new:$date:$amountMinor", date, amountMinor, notes))
    return saved
}
