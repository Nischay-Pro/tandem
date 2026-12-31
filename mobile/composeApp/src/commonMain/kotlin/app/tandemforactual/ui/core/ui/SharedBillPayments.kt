package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.SharedBill
import app.tandemforactual.data.planning.SpendingInsights
import app.tandemforactual.data.planning.TaggedPayment
import app.tandemforactual.ui.core.format.monthIdOf
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState

internal const val HISTORY_MONTHS = 6

/** The last [HISTORY_MONTHS] months, oldest first, as yyyy-MM. */
internal fun recentMonths(today: String = platformTodayIsoDate()): List<String> =
    (HISTORY_MONTHS - 1 downTo 0).map { back -> SpendingInsights.shiftMonth(monthIdOf(today), -back) }

/** Tags changed on this device that the budget file hasn't caught up with yet, by budget and bill tag. */
internal object PendingBillTags {
    private val added = mutableStateMapOf<Pair<String, String>, List<TaggedPayment>>()
    private val removed = mutableStateMapOf<Pair<String, String>, Set<String>>()

    /** Records tags just written to [payment] for [billTag], replacing any earlier pending tags for the same payment. */
    fun tagged(
        budgetId: String,
        billTag: String,
        payment: TaggedPayment,
    ) {
        val key = budgetId to billTag
        added[key] = added[key].orEmpty().filterNot { it.id == payment.id } + payment
    }

    /** Records [billTag]'s tags just taken off a payment the budget file has as [paymentId] and the device as [localId]. */
    fun untagged(
        budgetId: String,
        billTag: String,
        paymentId: String,
        localId: String,
    ) {
        val key = budgetId to billTag
        removed[key] = removed[key].orEmpty() + paymentId
        added[key] = added[key].orEmpty().filterNot { it.id == localId }
    }

    /** Forgets the pending changes the budget file now has, given the payments it holds for [billTag]. */
    fun reconcile(
        budgetId: String,
        billTag: String,
        loaded: List<TaggedPayment>,
    ) {
        val key = budgetId to billTag
        removed[key]?.let { ids -> removed[key] = ids.filterTo(mutableSetOf()) { id -> loaded.any { it.id == id } } }
        added[key]?.let { pending -> added[key] = pending.filterNot { tag -> loaded.any { it.sameAs(tag) } } }
    }

    /** [loaded], the payments the budget file holds for [billTag], with the changes it hasn't caught up with, newest first. */
    fun shown(
        budgetId: String,
        billTag: String,
        loaded: List<TaggedPayment>,
    ): List<TaggedPayment> {
        val key = budgetId to billTag
        val gone = removed[key].orEmpty()
        val extra = added[key].orEmpty().filter { pending -> loaded.none { it.sameAs(pending) } }
        return (loaded.filterNot { it.id in gone } + extra).sortedByDescending { it.date }
    }
}

private fun TaggedPayment.sameAs(other: TaggedPayment) =
    date == other.date && amountMinor == other.amountMinor && notes.trim() == other.notes.trim()

/**
 * Payments tagged for [bill] from the month before it started, so an early first payment counts; null while loading or
 * when the budget can't be read.
 */
@Composable
internal fun rememberSharedBillPayments(
    state: AppState,
    session: TandemMobileSession,
    bill: SharedBill,
): List<TaggedPayment>? {
    var stored by remember(state.selectedBudgetId, bill.tag) { mutableStateOf<List<TaggedPayment>?>(null) }
    val from = listOf(SpendingInsights.shiftMonth(bill.startMonth, -1), recentMonths().first()).min()
    LaunchedEffect(state.selectedBudgetId, bill.tag, from, session.localSyncState?.lastSyncedAtEpochMs) {
        val loaded =
            session.insights.loadTaggedPayments(
                state.selectedBudgetId,
                bill.tag,
                "$from-01",
                state.encryptedPassword.takeIf { it.isNotBlank() },
            )
        loaded?.let { PendingBillTags.reconcile(state.selectedBudgetId, bill.tag, it) }
        stored = loaded
    }
    val loaded = stored ?: return null
    return PendingBillTags.shown(state.selectedBudgetId, bill.tag, loaded)
}

/** The bills' members' tags, which stay readable while names are hidden. */
internal fun List<SharedBill>.memberTags(): Set<String> = flatMapTo(mutableSetOf()) { bill -> bill.members.map { it.tag } }
