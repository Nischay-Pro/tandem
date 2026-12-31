@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.database.WaitingBulkGroup
import app.tandemforactual.data.store.bulkGroupOf
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.WAITING_BULK_GROUPS_SHOWN
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.formatMomentAtEpochMilliseconds
import app.tandemforactual.ui.core.format.syncMomentFormatTemplates
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.transactions.undoWaitingBulkGroup
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.theme.TandemLayout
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

/** What the rows of single waiting changes need to name one and open it, as Pending changes does. */
internal class WaitingRowSources(
    val navigation: AppNavigation,
    val transactions: List<TransactionItem>,
    val budgetMonth: LiveBudgetMonthSummary?,
    val schedules: List<LiveScheduleSummary>,
)

/** Changes not sent yet: each bulk action as one [groups] row, and the single ones. */
internal data class WaitingChanges(
    val groups: List<WaitingBulkGroup> = emptyList(),
    val transactions: List<OutboxOperationEntity> = emptyList(),
    val schedules: List<OutboxOperationEntity> = emptyList(),
    val budgetMutations: List<QueuedBudgetReorder> = emptyList(),
) {
    val isEmpty get() = groups.isEmpty() && transactions.isEmpty() && schedules.isEmpty() && budgetMutations.isEmpty()

    val isSending get() = (transactions + schedules).any { it.status == SENDING_STATUS }

    /** What [filter] shows. Without [sources] the single changes can't be named, so only [groups] are listed. */
    fun shownUnder(
        filter: ChangeFilter,
        sources: WaitingRowSources?,
    ): WaitingChanges {
        if (sources == null) return WaitingChanges(groups)

        fun under(own: ChangeFilter) = filter == ChangeFilter.ALL || filter == own
        return WaitingChanges(
            groups,
            transactions.filter { bulkGroupOf(it.idempotencyKey) == null && under(ChangeFilter.TRANSACTIONS) },
            schedules.filter { under(ChangeFilter.SETUP) },
            budgetMutations.filter { under(ChangeFilter.BUDGET) },
        )
    }
}

/** Everything waiting to be sent as it is now, without the bulk [WaitingChanges.groups], which are read from disk. */
internal fun waitingChanges(
    state: AppState,
    mobileSession: TandemMobileSession,
): WaitingChanges {
    val work = syncCenterWork(state, mobileSession)
    return WaitingChanges(
        transactions = work.transactionsWaiting,
        schedules = work.schedulesWaiting,
        budgetMutations = work.budgetMutations,
    )
}

/** The single waiting changes, then bulk ones, each of those undone with one tap however many changes it holds. */
internal fun LazyListScope.waitingChangeItems(
    waiting: WaitingChanges,
    state: AppState,
    mobileSession: TandemMobileSession,
    sources: WaitingRowSources?,
    onUndo: (WaitingBulkGroup) -> Unit,
) {
    if (waiting.isEmpty) return
    item(key = "waiting") {
        SectionCard(stringResource(Res.string.sync_history_waiting_title), stringResource(Res.string.sync_history_waiting_detail)) {
            if (sources != null) SingleWaitingRows(waiting, state, mobileSession, sources)
            WaitingBulkRows(waiting, mobileSession.nowEpochMillis(), !state.readOnlyMode && !mobileSession.isPerformingBudgetAction, onUndo)
        }
    }
}

@Composable
private fun SingleWaitingRows(
    waiting: WaitingChanges,
    state: AppState,
    mobileSession: TandemMobileSession,
    sources: WaitingRowSources,
) {
    var divided = false
    waiting.transactions.forEach { operation ->
        PendingTransactionRow(operation, divided, sources.transactions, state, mobileSession, sources.navigation)
        divided = true
    }
    waiting.schedules.forEach { operation ->
        PendingScheduleRow(operation, divided, sources.schedules, state, mobileSession, sources.navigation)
        divided = true
    }
    waiting.budgetMutations.forEach { mutation ->
        PendingBudgetRow(mutation, divided, sources.budgetMonth, state, mobileSession, sources.navigation)
        divided = true
    }
}

@Composable
private fun WaitingBulkRows(
    waiting: WaitingChanges,
    now: Long,
    canUndo: Boolean,
    onUndo: (WaitingBulkGroup) -> Unit,
) {
    val templates = syncMomentFormatTemplates()
    val singles = waiting.transactions.size + waiting.schedules.size + waiting.budgetMutations.size
    waiting.groups.forEachIndexed { index, group ->
        if (index > 0 || singles > 0) DividerLine()
        ListRow(
            pluralStringResource(Res.plurals.session_bulk_transaction_count, group.writes, formatInteger(group.writes)),
            formatMomentAtEpochMilliseconds(group.startedAtEpochMs, now, templates),
            leading = RowLeading.None,
            options = ListRowOptions(dense = true),
        )
        TandemActionButton(
            stringResource(Res.string.sync_history_undo_action),
            TandemActionButtonTone.NEUTRAL,
            Modifier
                .fillMaxWidth()
                .padding(horizontal = TandemLayout.listRowHorizontalInset)
                .padding(bottom = TandemSpacing.small),
            icon = Lucide.Undo2,
            enabled = canUndo,
            onClick = { onUndo(group) },
        )
    }
    if (waiting.groups.size >= WAITING_BULK_GROUPS_SHOWN) {
        DividerLine()
        ListRow(
            stringResource(Res.string.sync_history_waiting_more),
            leading = RowLeading.None,
            options = ListRowOptions(dense = true),
        )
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
