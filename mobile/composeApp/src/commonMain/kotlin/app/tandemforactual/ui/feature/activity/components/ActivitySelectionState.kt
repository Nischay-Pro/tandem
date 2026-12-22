package app.tandemforactual.ui.feature.activity.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.data.store.BulkTransactionEdit
import app.tandemforactual.ui.core.state.TransactionItem

/** Multi-select on the activity list: which transactions are picked and whether a bulk action is running. */
internal class ActivitySelectionState {
    var selectionMode by mutableStateOf(false)
    var selectedTransactionIds by mutableStateOf<Set<String>>(emptySet())
    var askingToDelete by mutableStateOf(false)
    var confirmBulkDelete by mutableStateOf(false)
    var isDeletingSelection by mutableStateOf(false)
    var isSelectingAll by mutableStateOf(false)
    var bulkMenuOpen by mutableStateOf(false)
    var bulkPicker by mutableStateOf<ActivityBulkPicker?>(null)
    var confirmingBulkAction by mutableStateOf<ActivityBulkAction?>(null)
    var runningBulkAction by mutableStateOf<ActivityBulkAction?>(null)
    var reconciledDeleteId by mutableStateOf<String?>(null)
        private set

    /** The row last tapped; a split part opens the whole split, which has no row of its own. */
    var openedRowId by mutableStateOf<String?>(null)
    private var confirmedDeleteId by mutableStateOf<String?>(null)

    /** Whether [rowId] is the row whose details are shown, as [shownId] or as the tapped part of that split. */
    fun isOpen(
        rowId: String?,
        shownId: String,
        rows: List<TransactionItem>,
    ): Boolean =
        !rowId.isNullOrBlank() && shownId.isNotBlank() &&
            (rowId == shownId || (rowId == openedRowId && rows.none { it.recordId == shownId }))

    fun toggle(transactionId: String) {
        selectedTransactionIds =
            if (transactionId in selectedTransactionIds) {
                selectedTransactionIds - transactionId
            } else {
                selectedTransactionIds + transactionId
            }
        if (selectedTransactionIds.isEmpty()) selectionMode = false
    }

    fun startSelecting(transactionId: String) {
        selectionMode = true
        selectedTransactionIds = selectedTransactionIds + transactionId
    }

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

    fun clear() {
        selectedTransactionIds = emptySet()
        selectionMode = false
        bulkMenuOpen = false
        bulkPicker = null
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
