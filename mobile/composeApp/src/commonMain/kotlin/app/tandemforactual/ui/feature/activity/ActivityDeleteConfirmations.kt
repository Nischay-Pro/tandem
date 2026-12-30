@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.activity

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.transactions.deleteTransactionSelection
import app.tandemforactual.ui.core.session.transactions.deleteTransactionsWithUndo
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.feature.activity.components.ActivitySelectionState
import app.tandemforactual.ui.feature.activity.components.rememberOnScreen
import app.tandemforactual.ui.feature.activity.components.showUnseenWriteFailure
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_bulk_delete_confirm
import app.tandemforactual.ui.generated.resources.activity_bulk_delete_keep
import app.tandemforactual.ui.generated.resources.activity_bulk_delete_message
import app.tandemforactual.ui.generated.resources.activity_bulk_delete_reconciled
import app.tandemforactual.ui.generated.resources.activity_bulk_delete_title
import app.tandemforactual.ui.generated.resources.activity_delete_reconciled_confirm
import app.tandemforactual.ui.generated.resources.activity_delete_reconciled_dismiss
import app.tandemforactual.ui.generated.resources.activity_delete_reconciled_message
import app.tandemforactual.ui.generated.resources.activity_delete_reconciled_title
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Asks before deleting the selected transactions, then deletes them once confirmed. */
@Composable
internal fun ActivityBulkDeleteEffect(
    mobileSession: TandemMobileSession,
    budgetId: String,
    selection: ActivitySelectionState,
    reconciledCount: Int = 0,
    checked: Boolean = true,
) {
    val fetch = mobileSession.activity.bulkRecordFetch(budgetId)
    if (selection.askingToDelete && checked) {
        val count = selection.selectedTransactionIds.size
        val removed = stringResource(Res.string.activity_bulk_delete_message)
        val message =
            if (reconciledCount == 0) {
                removed
            } else {
                val reconciled =
                    pluralStringResource(Res.plurals.activity_bulk_delete_reconciled, reconciledCount, formatInteger(reconciledCount))
                "$removed $reconciled"
            }
        DestructiveConfirmationDialog(
            title = pluralStringResource(Res.plurals.activity_bulk_delete_title, count, formatInteger(count)),
            message = message,
            confirmLabel = stringResource(Res.string.activity_bulk_delete_confirm),
            dismissLabel = stringResource(Res.string.activity_bulk_delete_keep),
            onDismissRequest = { selection.answerDelete(confirmed = false) },
        ) {
            selection.warnedReconciled = reconciledCount
            selection.answerDelete(confirmed = true)
        }
    }
    val onScreen = rememberOnScreen()
    LaunchedEffect(selection.confirmBulkDelete) {
        if (selection.confirmBulkDelete && selection.deleteClaim.take()) {
            val started = selection.generation
            val ids = selection.selectedTransactionIds
            // In the session's scope, so leaving the page can't stop a confirmed delete part way.
            mobileSession.sessionScope.launch {
                var remaining: Set<String>? = null
                try {
                    val now = fetch(ids).count { it.reconciled }
                    if (now > selection.warnedReconciled) {
                        selection.askToDelete(started)
                    } else {
                        remaining = deleteTransactionSelection(mobileSession, budgetId, ids).remaining
                        if (!onScreen.value && remaining == ids) mobileSession.showUnseenWriteFailure(budgetId)
                    }
                } finally {
                    selection.endDelete(started, remaining)
                }
            }
        }
    }
}

@Composable
internal fun ReconciledDeleteDialog(
    mobileSession: TandemMobileSession,
    budgetId: String,
    selection: ActivitySelectionState,
) {
    val scope = mobileSession.sessionScope
    if (selection.row.reconciledDeleteId == null) return
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.activity_delete_reconciled_title),
        message = stringResource(Res.string.activity_delete_reconciled_message),
        confirmLabel = stringResource(Res.string.activity_delete_reconciled_confirm),
        dismissLabel = stringResource(Res.string.activity_delete_reconciled_dismiss),
        onDismissRequest = selection.row::keepReconciled,
    ) {
        scope.launch { selection.row.confirmReconciled { mobileSession.transactions.deleteTransactionsWithUndo(budgetId, setOf(it)) } }
    }
}
