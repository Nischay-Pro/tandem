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
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.session.planning.savePlanningWithUndo
import app.tandemforactual.ui.core.session.transactions.createTransaction
import app.tandemforactual.ui.core.session.transactions.updateTransaction
import app.tandemforactual.ui.core.ui.PendingBillTags
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.shared_bills_marked_not_a_share
import app.tandemforactual.ui.generated.resources.shared_bills_tagged_share
import kotlinx.coroutines.flow.first

/** Rewrites an incoming payment's notes, then syncs so the budget file has the tags too. */
internal suspend fun TandemMobileSession.retagPayment(
    target: ShareTarget,
    paymentId: String,
    amountMinor: Long,
    notes: String,
    onSaved: () -> Unit = {},
): Boolean {
    val saved =
        transactions.updateTransaction(
            budgetId = target.budgetId,
            transactionId = paymentId,
            amountText = formatAmount(amountMinor, target.settings),
            notes = notes,
            originalAmountMinor = amountMinor,
            transactionType = INCOME,
            displaySettings = target.settings,
        )
    if (saved) onSaved()
    if (saved) synchronize(target.budgetId, target.password)
    return saved
}

internal suspend fun TandemMobileSession.tagPayment(
    target: ShareTarget,
    bill: SharedBill,
    member: SharedBillMember,
    payment: PaymentCandidate,
): Boolean {
    val notes = SharedBills.tagNotes(payment.notes, bill, member)
    return retagPayment(target, payment.id, payment.amountMinor, notes) {
        PendingBillTags.tagged(target.budgetId, bill.tag, TaggedPayment(payment.id, payment.date, payment.amountMinor, notes))
    }
}

/** Tags a suggested [payment] as [member]'s share, offering Undo; a failure is shown as a notice. */
internal suspend fun TandemMobileSession.confirmShare(
    target: ShareTarget,
    bill: SharedBill,
    member: SharedBillMember,
    payment: PaymentCandidate,
): Boolean {
    val budgetId = target.budgetId
    if (!tagPayment(target, bill, member, payment)) {
        transactionWriteMessage?.let { transactions.showNotice(it, budgetId, InlineMessageKind.ERROR) }
        return false
    }
    transactions.showUndoNotice(uiText(Res.string.shared_bills_tagged_share, member.name), budgetId) {
        retagPayment(target, payment.id, payment.amountMinor, payment.notes) {
            PendingBillTags.untagged(budgetId, bill.tag, payment.id, payment.id)
        }
    }
    return true
}

/** Remembers that [paymentId] isn't a share of [bill], so it isn't suggested again, offering Undo. */
internal suspend fun TandemMobileSession.dismissShare(
    budgetId: String,
    bill: SharedBill,
    paymentId: String,
): Boolean =
    savePlanningWithUndo(budgetId, uiText(Res.string.shared_bills_marked_not_a_share)) {
        val saved = planning.planningStore(budgetId)?.sharedBills()?.first()
        val current = saved?.firstOrNull { it.id == bill.id } ?: bill
        planning.saveSharedBill(budgetId, current.copy(notShares = (current.notShares + paymentId).distinct()))
    }

/** Takes [bill]'s tags off a payment read from the budget file; [localId] is the device's id for it. */
internal suspend fun TandemMobileSession.untagPayment(
    target: ShareTarget,
    bill: SharedBill,
    payment: TaggedPayment,
    localId: String,
): Boolean =
    retagPayment(target, localId, payment.amountMinor, SharedBills.untagNotes(payment.notes, bill)) {
        PendingBillTags.untagged(target.budgetId, bill.tag, payment.id, localId)
    }

/** What a member paid in cash or by check, from what was typed: only an amount above zero counts as their payment. */
internal fun cashPaymentMinor(
    text: String,
    settings: BudgetDisplaySettings?,
): Long? = parseAmountMinorUnits(text, settings)?.takeIf { it > 0 }

/** Adds money in that never reached a bank, like cash, with the bill's and the person's tags. */
internal suspend fun TandemMobileSession.recordPayment(
    target: ShareTarget,
    bill: SharedBill,
    member: SharedBillMember,
    accountId: String,
    amountMinor: Long,
    date: String,
    note: String,
): Boolean {
    if (amountMinor <= 0) return false
    val budgetId = target.budgetId
    val notes = SharedBills.tagNotes(note, bill, member)
    val saved =
        transactions.createTransaction(
            budgetId = budgetId,
            accountId = accountId,
            payeeId = null,
            categoryId = null,
            amountText = formatAmount(amountMinor, target.settings),
            dateText = date,
            notes = notes,
            encryptionPassword = target.password,
            displaySettings = target.settings,
            waitsForSend = true,
        )
    if (saved) PendingBillTags.tagged(budgetId, bill.tag, TaggedPayment("new:$date:$amountMinor", date, amountMinor, notes))
    return saved
}

/** Takes a payment off the bill, finishing though the page is left. */
internal suspend fun TandemMobileSession.removeFromBill(
    target: ShareTarget,
    bill: SharedBill,
    payment: TaggedPayment,
    localId: String,
): Boolean = finishing(target.budgetId) { untagPayment(target, bill, payment, localId) }
