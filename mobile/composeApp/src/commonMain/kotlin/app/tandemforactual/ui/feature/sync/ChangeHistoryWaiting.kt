@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.tandemforactual.data.database.WaitingBulkGroup
import app.tandemforactual.ui.core.WAITING_BULK_GROUPS_SHOWN
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.formatMomentAtEpochMilliseconds
import app.tandemforactual.ui.core.format.syncMomentFormatTemplates
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.transactions.undoWaitingBulkGroup
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_bulk_transaction_count
import app.tandemforactual.ui.generated.resources.sync_history_undo_action
import app.tandemforactual.ui.generated.resources.sync_history_undo_confirm
import app.tandemforactual.ui.generated.resources.sync_history_undo_dismiss
import app.tandemforactual.ui.generated.resources.sync_history_undo_title
import app.tandemforactual.ui.generated.resources.sync_history_waiting_detail
import app.tandemforactual.ui.generated.resources.sync_history_waiting_more
import app.tandemforactual.ui.generated.resources.sync_history_waiting_title
import app.tandemforactual.ui.generated.resources.sync_history_waiting_undo_message
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Undo2
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Bulk changes not sent yet, each undone with one tap, however many changes it holds. */
internal fun LazyListScope.waitingBulkGroupItems(
    groups: List<WaitingBulkGroup>,
    now: Long,
    canUndo: Boolean,
    onUndo: (WaitingBulkGroup) -> Unit,
) {
    if (groups.isEmpty()) return
    item(key = "waiting-bulk") {
        SectionCard(stringResource(Res.string.sync_history_waiting_title), stringResource(Res.string.sync_history_waiting_detail)) {
            val templates = syncMomentFormatTemplates()
            groups.forEachIndexed { index, group ->
                if (index > 0) DividerLine()
                ListRow(
                    pluralStringResource(Res.plurals.session_bulk_transaction_count, group.writes, formatInteger(group.writes)),
                    formatMomentAtEpochMilliseconds(group.startedAtEpochMs, now, templates),
                    leading = RowLeading.None,
                    options = ListRowOptions(dense = true),
                )
                TandemActionButton(
                    stringResource(Res.string.sync_history_undo_action),
                    TandemActionButtonTone.NEUTRAL,
                    Modifier.fillMaxWidth().padding(bottom = TandemSpacing.small),
                    icon = Lucide.Undo2,
                    enabled = canUndo,
                    onClick = { onUndo(group) },
                )
            }
            if (groups.size >= WAITING_BULK_GROUPS_SHOWN) {
                DividerLine()
                ListRow(
                    stringResource(Res.string.sync_history_waiting_more),
                    leading = RowLeading.None,
                    options = ListRowOptions(dense = true),
                )
            }
        }
    }
}

@Composable
internal fun WaitingUndoDialog(
    budgetId: String,
    group: WaitingBulkGroup,
    mobileSession: TandemMobileSession,
    onDismiss: () -> Unit,
    onDone: () -> Unit,
) {
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.sync_history_undo_title),
        message = stringResource(Res.string.sync_history_waiting_undo_message),
        confirmLabel = stringResource(Res.string.sync_history_undo_confirm),
        dismissLabel = stringResource(Res.string.sync_history_undo_dismiss),
        onDismissRequest = onDismiss,
        onConfirm = {
            onDismiss()
            // The dialog is gone by now, so the work runs in the session's scope.
            mobileSession.sessionScope.launch {
                mobileSession.transactions.undoWaitingBulkGroup(budgetId, group.groupId)
                onDone()
            }
        },
    )
}
