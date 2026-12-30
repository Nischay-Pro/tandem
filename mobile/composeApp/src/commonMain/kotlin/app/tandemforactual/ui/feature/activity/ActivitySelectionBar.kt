@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.activity

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.ui.TransactionSelectionFloatingBar
import app.tandemforactual.ui.design.theme.tandemFloatingEnter
import app.tandemforactual.ui.design.theme.tandemFloatingExit
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.feature.activity.components.ActivitySelectionState
import kotlinx.coroutines.CoroutineScope

/** The room left under a list so its last row can be scrolled clear of the floating selection bar, whatever its height. */
@Composable
internal fun ActivitySelectionState.barInset(): Dp = if (selectionMode) with(LocalDensity.current) { barHeightPx.toDp() } else 0.dp

/** Reports the bar's laid-out height to [selection] so the list under it can leave room. */
internal fun Modifier.measuringSelectionBar(selection: ActivitySelectionState): Modifier =
    onSizeChanged { selection.barHeightPx = it.height }

/** The floating bar for selecting every transaction or deleting the selection. */
@Composable
internal fun BoxScope.ActivitySelectionBar(
    state: AppState,
    mobileSession: TandemMobileSession,
    scope: CoroutineScope,
    isLiveBudget: Boolean,
    selection: ActivitySelectionState,
    sortedTransactions: List<TransactionItem>,
) {
    AnimatedVisibility(
        visible = isLiveBudget && selection.selectionMode,
        modifier = Modifier.align(Alignment.BottomCenter),
        enter = tandemFloatingEnter(tandemReduceMotion),
        exit = tandemFloatingExit(tandemReduceMotion),
    ) {
        val selectableIds = remember(sortedTransactions) { sortedTransactions.mapNotNull(TransactionItem::recordId).toSet() }
        val window = mobileSession.activity.window
        val wholeListLoaded = !window.hasOlder && !window.hasNewer
        val everyId = if (selection.everyId.isNotEmpty()) selection.everyId else selectableIds.takeIf { wholeListLoaded }.orEmpty()
        val allSelected = everyId.isNotEmpty() && selection.selectedTransactionIds.containsAll(everyId)
        TransactionSelectionFloatingBar(
            selectedCount = selection.selectedTransactionIds.size,
            allSelected = allSelected,
            canDelete = selection.selectedTransactionIds.isNotEmpty() && !selection.isDeletingSelection,
            isWorking = selection.isSelectingAll || selection.runningBulkAction != null,
            onToggleAll = {
                if (!selection.isSelectingAll) {
                    if (allSelected) {
                        selection.clear()
                    } else {
                        selection.selectEvery(scope) { mobileSession.activity.everyActivityRecordId(state.selectedBudgetId) }
                    }
                }
            },
            onDelete = { selection.askToDelete() },
            onClose = selection::clear,
            onEdit = { selection.bulkMenuOpen = true },
            modifier = Modifier.measuringSelectionBar(selection),
        )
    }
}
