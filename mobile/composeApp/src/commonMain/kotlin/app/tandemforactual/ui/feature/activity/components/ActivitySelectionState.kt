package app.tandemforactual.ui.feature.activity.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.data.store.BulkTransactionEdit
import app.tandemforactual.ui.core.session.activity.SelectAllRows
import app.tandemforactual.ui.core.state.TransactionItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Multi-select on the activity list: which transactions are picked and whether a bulk action is running. The mode and
 * the ids change only here: with the mode off no id is held, and every way out of the mode goes through [clear], which
 * also drops what a read that began earlier would still add.
 */
internal class ActivitySelectionState {
    var selectionMode by mutableStateOf(false)
        private set
    var selectedTransactionIds by mutableStateOf<Set<String>>(emptySet())
        private set
    var askingToDelete by mutableStateOf(false)
        private set
    var confirmBulkDelete by mutableStateOf(false)
        private set
    var warnedReconciled by mutableStateOf(0)
    val deleteClaim = OnceClaim()
    val actionClaim = OnceClaim()
    var isDeletingSelection by mutableStateOf(false)
        private set
    var isSelectingAll by mutableStateOf(false)
        private set
    var bulkMenuOpen by mutableStateOf(false)
    var bulkPicker by mutableStateOf<ActivityBulkPicker?>(null)
    var confirmingBulkAction by mutableStateOf<ActivityBulkAction?>(null)
    var runningBulkAction by mutableStateOf<ActivityBulkAction?>(null)

    /** The floating selection bar's height as laid out, which grows with the text size, so a list leaves room for all of it. */
    var barHeightPx by mutableIntStateOf(0)

    /** The single-row delete that asks about a reconciled row first. */
    val row = ActivityRowDeleteState()

    /** Every row of the list while all of it is selected, which the window of loaded rows can't tell. */
    var everyId by mutableStateOf<Set<String>>(emptySet())
        private set

    /** How many rows the list has when Select all picked fewer than that. */
    var everyTotal by mutableStateOf(0L)
        private set

    /** Raised whenever the selection is cleared, so a read that began before can tell its result is no longer wanted. */
    var generation = 0
        private set
    private var selectingAll: Job? = null

    fun toggle(transactionId: String) {
        val picked = selectedTransactionIds
        setIds(if (transactionId in picked) picked - transactionId else picked + transactionId)
    }

    fun startSelecting(transactionId: String) {
        selectionMode = true
        selectedTransactionIds = selectedTransactionIds + transactionId
    }

    /** Picks all of [ids], or ends the selection when there are none. */
    fun selectAll(ids: Set<String>) = setIds(ids)

    /** Picks every row [read] returns, unless the selection was cleared or its list changed while it was reading. */
    fun selectEvery(
        scope: CoroutineScope,
        read: suspend () -> SelectAllRows?,
    ) {
        val started = generation
        isSelectingAll = true
        selectingAll =
            scope.launch {
                try {
                    val rows = read()
                    if (rows != null && generation == started && selectionMode) {
                        everyId = rows.ids
                        everyTotal = rows.total
                        setIds(rows.ids)
                    }
                } finally {
                    if (generation == started) isSelectingAll = false
                }
            }
    }

    /** Drops the ids not in [existing] from what a read of generation [started] found, ending the selection if none is left. */
    fun keepOnly(
        existing: Set<String>,
        started: Int,
    ) {
        if (generation != started) return
        everyId = everyId.filterTo(linkedSetOf()) { it in existing }
        setIds(selectedTransactionIds.filterTo(linkedSetOf()) { it in existing })
    }

    /** Opens the delete question for generation [started], unless the selection was cleared since. */
    fun askToDelete(started: Int = generation) {
        if (generation == started && selectionMode && selectedTransactionIds.isNotEmpty()) askingToDelete = true
    }

    /** Closes the delete question, and starts the delete when [confirmed] and the selection is still there. */
    fun answerDelete(confirmed: Boolean) {
        askingToDelete = false
        deleteClaim.reset()
        confirmBulkDelete = confirmed && selectionMode && selectedTransactionIds.isNotEmpty()
        isDeletingSelection = confirmBulkDelete
    }

    /** Ends a delete begun at generation [started], keeping [remaining] selected only if the selection is the same. */
    fun endDelete(
        started: Int,
        remaining: Set<String>?,
    ) {
        confirmBulkDelete = false
        isDeletingSelection = false
        if (remaining != null && generation == started) setIds(remaining)
    }

    fun clear() {
        generation += 1
        selectingAll?.cancel()
        selectingAll = null
        isSelectingAll = false
        selectedTransactionIds = emptySet()
        everyId = emptySet()
        everyTotal = 0L
        selectionMode = false
        askingToDelete = false
        confirmBulkDelete = false
        bulkMenuOpen = false
        bulkPicker = null
        confirmingBulkAction = null
    }

    private fun setIds(ids: Set<String>) {
        if (ids.isEmpty()) {
            clear()
        } else if (selectionMode) {
            selectedTransactionIds = ids
        }
    }
}

/** Lets a confirmed action start once, so a page composed again can't start it twice. */
internal class OnceClaim {
    private var taken = false

    fun take(): Boolean = !taken.also { taken = true }

    fun reset() {
        taken = false
    }
}

/** The row open beside the list, and deleting one row at a time from a swipe or its menu, asking first when it is reconciled. */
internal class ActivityRowDeleteState {
    /** The row last tapped; a split part opens the whole split, which has no row of its own. */
    var openedRowId by mutableStateOf<String?>(null)

    /** Whether [rowId] is the row whose details are shown, as [shownId] or as the tapped part of that split. */
    fun isOpen(
        rowId: String?,
        shownId: String,
        rows: List<TransactionItem>,
    ): Boolean =
        !rowId.isNullOrBlank() && shownId.isNotBlank() &&
            (rowId == shownId || (rowId == openedRowId && rows.none { it.recordId == shownId }))

    var reconciledDeleteId by mutableStateOf<String?>(null)
        private set
    private var confirmedDeleteId by mutableStateOf<String?>(null)

    /** Deletes one row from a swipe or its menu, asking first when it's reconciled. */
    fun deleteOne(
        transactionId: String,
        reconciled: Boolean,
        delete: () -> Unit,
    ) {
        confirmedDeleteId = null
        if (reconciled) reconciledDeleteId = transactionId else delete()
    }

    /** Whether a swiped row should stay off-screen: while its delete is asked about, and after it's confirmed. */
    fun holdsSwipe(transactionId: String): Boolean = transactionId == reconciledDeleteId || transactionId == confirmedDeleteId

    fun keepReconciled() {
        reconciledDeleteId = null
    }

    /** Confirms the asked-about delete; if [delete] fails, the row is let go so it slides back. */
    suspend fun confirmReconciled(delete: suspend (String) -> Boolean) {
        val transactionId = reconciledDeleteId ?: return
        confirmedDeleteId = transactionId
        reconciledDeleteId = null
        if (!delete(transactionId) && confirmedDeleteId == transactionId) confirmedDeleteId = null
    }
}

/** A choice that needs a value picked before it runs. */
internal enum class ActivityBulkPicker { CATEGORY, ADD_TAG, REMOVE_TAG, ACCOUNT, PAYEE, SCHEDULE }

/** What a bulk action does to the selected transactions. */
internal sealed interface ActivityBulkAction {
    data class Edit(
        val edit: BulkTransactionEdit,
    ) : ActivityBulkAction

    data object Duplicate : ActivityBulkAction

    data object Merge : ActivityBulkAction
}

/** What the bulk menu needs to know about one selected transaction. */
internal data class ActivityBulkItem(
    val id: String,
    val amountMinor: Long,
    val cleared: Boolean,
    val reconciled: Boolean,
    val notes: String,
)
