@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.transactions

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.transactions.deleteTransactionsWithUndo
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_delete_reconciled_confirm
import app.tandemforactual.ui.generated.resources.activity_delete_reconciled_dismiss
import app.tandemforactual.ui.generated.resources.activity_delete_reconciled_message
import app.tandemforactual.ui.generated.resources.activity_delete_reconciled_title
import app.tandemforactual.ui.generated.resources.swipe_delete
import app.tandemforactual.ui.generated.resources.transactions_delete_cancel
import app.tandemforactual.ui.generated.resources.transactions_delete_confirm
import app.tandemforactual.ui.generated.resources.transactions_delete_confirm_message
import app.tandemforactual.ui.generated.resources.transactions_delete_confirm_title
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Deletes the shown transaction with an undo notice and goes back, once confirmed: a reconciled one gets its own warning. */
@Composable
internal fun DeleteTransactionButton(
    state: AppState,
    mobileSession: TandemMobileSession,
    transactionId: String,
    reconciled: Boolean,
    onDeleted: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var confirming by remember(transactionId) { mutableStateOf(false) }
    val delete = {
        confirming = false
        scope.launch {
            if (mobileSession.transactions.deleteTransactionsWithUndo(state.selectedBudgetId, setOf(transactionId))) onDeleted()
        }
        Unit
    }
    TandemActionButton(
        stringResource(Res.string.swipe_delete),
        TandemActionButtonTone.DESTRUCTIVE,
        Modifier.fillMaxWidth(),
        icon = Lucide.Trash2,
        enabled = !state.readOnlyMode && !mobileSession.isSavingTransaction,
    ) {
        confirming = true
    }
    if (confirming && reconciled) {
        DestructiveConfirmationDialog(
            title = stringResource(Res.string.activity_delete_reconciled_title),
            message = stringResource(Res.string.activity_delete_reconciled_message),
            confirmLabel = stringResource(Res.string.activity_delete_reconciled_confirm),
            dismissLabel = stringResource(Res.string.activity_delete_reconciled_dismiss),
            onDismissRequest = { confirming = false },
            onConfirm = delete,
        )
    } else if (confirming) {
        TransactionDeleteDialog(onDismissRequest = { confirming = false }, onConfirm = delete)
    }
}

/** Asks before deleting a transaction, in Actual's words. */
@Composable
internal fun TransactionDeleteDialog(
    onDismissRequest: () -> Unit,
    onConfirm: () -> Unit,
) {
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.transactions_delete_confirm_title),
        message = stringResource(Res.string.transactions_delete_confirm_message),
        confirmLabel = stringResource(Res.string.transactions_delete_confirm),
        dismissLabel = stringResource(Res.string.transactions_delete_cancel),
        onDismissRequest = onDismissRequest,
        onConfirm = onConfirm,
    )
}
