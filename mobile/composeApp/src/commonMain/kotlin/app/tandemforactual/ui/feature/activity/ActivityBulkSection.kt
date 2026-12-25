@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.activity

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.ACTIVITY_SELECTION_REREAD_DELAY_MS
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.feature.activity.components.ActivityBulkActions
import app.tandemforactual.ui.feature.activity.components.ActivityBulkItem
import app.tandemforactual.ui.feature.activity.components.ActivitySelectionState
import app.tandemforactual.ui.feature.activity.components.activityBulkItems
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_selected_of_total
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import org.jetbrains.compose.resources.stringResource

private class LoadedBulkItems(
    val generation: Int,
    val ids: Set<String>,
    val items: List<ActivityBulkItem>,
)

/**
 * The bulk actions of the selection and its total, both read from the database for the whole selection, so scrolling the
 * list changes neither. Nothing runs until the selection's rows are read, so the reconciled warning can't be skipped.
 */
@Composable
internal fun ActivityBulkSection(
    state: AppState,
    mobileSession: TandemMobileSession,
    selection: ActivitySelectionState,
    isLiveBudget: Boolean,
    onActivitySelectionTotalChanged: (Long?) -> Unit,
) {
    val selectedIds = selection.selectedTransactionIds
    val budgetId = state.selectedBudgetId
    val loaded by produceState<LoadedBulkItems?>(null, selectedIds, budgetId) {
        var first = true
        snapshotFlow { mobileSession.activity.window.changes }.collectLatest {
            if (!first) delay(ACTIVITY_SELECTION_REREAD_DELAY_MS)
            first = false
            val started = selection.generation
            value = LoadedBulkItems(started, selectedIds, activityBulkItems(selectedIds, mobileSession.activity.bulkRecordFetch(budgetId)))
        }
    }
    val items = loaded?.takeIf { it.ids == selectedIds }?.items
    ActivityBulkDeleteEffect(mobileSession, budgetId, selection, items?.count(ActivityBulkItem::reconciled) ?: 0, items != null)
    ReconciledDeleteDialog(mobileSession, budgetId, selection)
    ActivityBulkActions(state, mobileSession, selection, items.orEmpty())
    LaunchedEffect(items) {
        val read = loaded
        if (read != null && items != null && items.size < selectedIds.size) {
            selection.keepOnly(items.mapTo(mutableSetOf(), ActivityBulkItem::id), read.generation)
        }
    }
    LaunchedEffect(items, isLiveBudget, selection.selectionMode) {
        if (items != null) {
            onActivitySelectionTotalChanged(
                items.sumOf(ActivityBulkItem::amountMinor).takeIf { isLiveBudget && selection.selectionMode && items.isNotEmpty() },
            )
        }
    }
    DisposableEffect(budgetId) { onDispose { onActivitySelectionTotalChanged(null) } }
}

/** Says how many rows are selected of how many when Select all stopped at its limit. */
@Composable
internal fun ActivitySelectionLimitNotice(
    selection: ActivitySelectionState,
    modifier: Modifier = Modifier,
) {
    val picked = selection.selectedTransactionIds.size
    if (selection.selectionMode && selection.everyTotal > picked && selection.everyId.isNotEmpty()) {
        InlineMessage(
            stringResource(Res.string.activity_selected_of_total, formatInteger(picked), formatInteger(selection.everyTotal)),
            InlineMessageKind.INFO,
            modifier = modifier.padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.small),
        )
    }
}
