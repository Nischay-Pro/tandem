package app.tandemforactual.ui.feature.sharedbills

import app.tandemforactual.data.planning.PaymentCandidate
import app.tandemforactual.data.planning.SharedBill
import app.tandemforactual.data.planning.SharedBillMember
import app.tandemforactual.data.planning.SharedBills
import app.tandemforactual.data.planning.TaggedPayment
import app.tandemforactual.data.planning.sharedBills
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.INCOME
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.parseAmountMinorUnits
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.savePlanningWithUndo
import app.tandemforactual.ui.core.session.transactions.createTransaction
import app.tandemforactual.ui.core.session.transactions.updateTransaction
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.PendingBillTags
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.shared_bills_marked_not_a_share
import app.tandemforactual.ui.generated.resources.shared_bills_tagged_share
import kotlinx.coroutines.flow.first

/** Rewrites an incoming payment's notes, then syncs so the budget file has the tags too. */
internal suspend fun TandemMobileSession.retagPayment(
    state: AppState,
    paymentId: String,
    amountMinor: Long,
    notes: String,
    onSaved: () -> Unit = {},
): Boolean {
    val budgetId = state.selectedBudgetId
    val password = state.encryptedPassword.takeIf { it.isNotBlank() }
    val saved =
        transactions.updateTransaction(
            budgetId = budgetId,
            transactionId = paymentId,
            amountText = formatAmount(amountMinor, state.budgetDisplaySettings),
            notes = notes,
            originalAmountMinor = amountMinor,
            transactionType = INCOME,
            displaySettings = state.budgetDisplaySettings,
        )
    if (saved) onSaved()
    if (saved) synchronize(budgetId, password)
    return saved
}

internal suspend fun TandemMobileSession.tagPayment(
    state: AppState,
    bill: SharedBill,
    member: SharedBillMember,
    payment: PaymentCandidate,
): Boolean {
    val budgetId = state.selectedBudgetId
    val notes = SharedBills.tagNotes(payment.notes, bill, member)
    return retagPayment(state, payment.id, payment.amountMinor, notes) {
        PendingBillTags.tagged(budgetId, bill.tag, TaggedPayment(payment.id, payment.date, payment.amountMinor, notes))
    }
}

/** Tags a suggested [payment] as [member]'s share, offering Undo; a failure is shown as a notice. */
internal suspend fun TandemMobileSession.confirmShare(
    state: AppState,
    bill: SharedBill,
    member: SharedBillMember,
    payment: PaymentCandidate,
): Boolean {
    val budgetId = state.selectedBudgetId
    if (!tagPayment(state, bill, member, payment)) {
        transactionWriteMessage?.let { transactions.showNotice(it, budgetId, InlineMessageKind.ERROR) }
        return false
    }
    transactions.showUndoNotice(uiText(Res.string.shared_bills_tagged_share, member.name), budgetId) {
        retagPayment(state, payment.id, payment.amountMinor, payment.notes) {
            PendingBillTags.untagged(budgetId, bill.tag, payment.id, payment.id)
        }
    }
    return true
}

/** Remembers that [paymentId] isn't a share of [bill], so it isn't suggested again, offering Undo. */
internal suspend fun TandemMobileSession.dismissShare(
    state: AppState,
    bill: SharedBill,
    paymentId: String,
): Boolean {
    val budgetId = state.selectedBudgetId
    return savePlanningWithUndo(budgetId, uiText(Res.string.shared_bills_marked_not_a_share)) {
        val saved = planning.planningStore(budgetId)?.sharedBills()?.first()
        val current = saved?.firstOrNull { it.id == bill.id } ?: bill
        planning.saveSharedBill(budgetId, current.copy(notShares = (current.notShares + paymentId).distinct()))
    }
}

/** Takes [bill]'s tags off a payment read from the budget file; [localId] is the device's id for it. */
internal suspend fun TandemMobileSession.untagPayment(
    state: AppState,
    bill: SharedBill,
    payment: TaggedPayment,
    localId: String,
): Boolean {
    val budgetId = state.selectedBudgetId
    return retagPayment(state, localId, payment.amountMinor, SharedBills.untagNotes(payment.notes, bill)) {
        PendingBillTags.untagged(budgetId, bill.tag, payment.id, localId)
    }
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
    val budgetId = state.selectedBudgetId
    val notes = SharedBills.tagNotes(note, bill, member)
    val saved =
        transactions.createTransaction(
            budgetId = budgetId,
            accountId = accountId,
            payeeId = null,
            categoryId = null,
            amountText = formatAmount(amountMinor, state.budgetDisplaySettings),
            dateText = date,
            notes = notes,
            encryptionPassword = state.encryptedPassword.takeIf { it.isNotBlank() },
            displaySettings = state.budgetDisplaySettings,
            waitsForSend = true,
        )
    if (saved) PendingBillTags.tagged(budgetId, bill.tag, TaggedPayment("new:$date:$amountMinor", date, amountMinor, notes))
    return saved
}
