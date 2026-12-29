@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.activity

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.search.ActivitySearchFilter
import app.tandemforactual.ui.core.search.ActivitySearchRecord
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.ActivitySearchResultCache
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.TransactionSelectionFloatingBar
import app.tandemforactual.ui.design.theme.tandemFloatingEnter
import app.tandemforactual.ui.design.theme.tandemFloatingExit
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.feature.activity.components.ActivityBulkActions
import app.tandemforactual.ui.feature.activity.components.ActivityBulkItem
import app.tandemforactual.ui.feature.activity.components.ActivitySearchEvaluationState
import app.tandemforactual.ui.feature.activity.components.ActivitySearchIndexState
import app.tandemforactual.ui.feature.activity.components.ActivitySearchSelectionTotalEffect
import app.tandemforactual.ui.feature.activity.components.ActivitySelectionState
import app.tandemforactual.ui.feature.activity.components.activitySearchBulkItems
import app.tandemforactual.ui.feature.activity.components.rememberActivityQuickFilters
import app.tandemforactual.ui.feature.activity.components.rememberActivitySearchEvaluation
import app.tandemforactual.ui.feature.activity.components.rememberActivitySearchIndex
import app.tandemforactual.ui.feature.activity.components.rememberReceiptMarkedRecords
import kotlinx.coroutines.CoroutineScope

/** What the in-memory search keeps for the screen: the index, its records, the quick filters and the evaluated results. */
internal data class ActivitySearchScreenData(
    val index: ActivitySearchIndexState,
    val searchableRecords: List<ActivitySearchRecord>,
    val quickFilters: List<ActivitySearchFilter>,
    val evaluation: ActivitySearchEvaluationState,
)

@Composable
internal fun rememberActivitySearchScreenData(
    state: AppState,
    mobileSession: TandemMobileSession,
    search: String,
    filters: List<ActivitySearchFilter>,
): ActivitySearchScreenData {
    val isLiveBudget = state.selectedBudgetId.isNotBlank()
    val cachedSearch = state.activitySearchCache?.takeIf { it.budgetId == state.selectedBudgetId }
    val index = rememberActivitySearchIndex(state, mobileSession, isLiveBudget, cachedSearch)
    val searchableRecords = rememberReceiptMarkedRecords(index.searchableRecords, state.activitySearchResultCache?.sourceRecords)
    val cachedEvaluation = cachedSearchEvaluation(state, search, filters, searchableRecords)
    val quickFilters = rememberActivityQuickFilters(searchableRecords)
    val evaluation = rememberActivitySearchEvaluation(state, search, filters, searchableRecords, quickFilters, cachedEvaluation)
    return ActivitySearchScreenData(index, searchableRecords, quickFilters, evaluation)
}

private fun cachedSearchEvaluation(
    state: AppState,
    search: String,
    filters: List<ActivitySearchFilter>,
    searchableRecords: List<ActivitySearchRecord>,
): ActivitySearchResultCache? =
    state.activitySearchResultCache?.takeIf { cached ->
        cached.budgetId == state.selectedBudgetId &&
            cached.query == search &&
            cached.filters == filters &&
            cached.sourceRecords === searchableRecords
    }

/** The floating selection bar, over the whole search when the database answers it, else over the results held in memory. */
@Composable
internal fun BoxScope.ActivitySearchBar(
    evaluation: ActivitySearchEvaluationState?,
    state: AppState,
    mobileSession: TandemMobileSession,
    scope: CoroutineScope,
    selection: ActivitySelectionState,
) {
    val isLiveBudget = state.selectedBudgetId.isNotBlank()
    if (evaluation == null) {
        ActivityWindowSelectionBar(state, mobileSession, scope, isLiveBudget, selection)
    } else {
        ActivitySearchSelectionBar(isLiveBudget, selection, evaluation.sortedMatches.indices, evaluation.sortedMatches.records)
    }
}

/** The bulk actions and the selection's total, from the database for a search it answers, else from the records in memory. */
@Composable
internal fun ActivitySearchBulk(
    searchableRecords: List<ActivitySearchRecord>?,
    state: AppState,
    mobileSession: TandemMobileSession,
    selection: ActivitySelectionState,
    onActivitySelectionTotalChanged: (Long?) -> Unit,
) {
    val isLiveBudget = state.selectedBudgetId.isNotBlank()
    if (searchableRecords == null) {
        ActivityBulkSection(state, mobileSession, selection, isLiveBudget, onActivitySelectionTotalChanged)
    } else {
        val budgetId = state.selectedBudgetId
        ActivitySearchSelectionTotalEffect(budgetId, isLiveBudget, selection, searchableRecords, onActivitySelectionTotalChanged)
        ActivitySearchBulkActions(state, mobileSession, selection, searchableRecords)
    }
}

@Composable
private fun ActivitySearchBulkActions(
    state: AppState,
    mobileSession: TandemMobileSession,
    selection: ActivitySelectionState,
    searchableRecords: List<ActivitySearchRecord>,
) {
    val selectedIds = selection.selectedTransactionIds
    val bulkItems = remember(selectedIds, searchableRecords) { activitySearchBulkItems(selectedIds, searchableRecords) }
    ActivityBulkDeleteEffect(mobileSession, state.selectedBudgetId, selection, bulkItems.count(ActivityBulkItem::reconciled))
    ReconciledDeleteDialog(mobileSession, state.selectedBudgetId, selection)
    ActivityBulkActions(state, mobileSession, selection, bulkItems)
}

/** The floating bar for selecting every visible result or deleting the selection. */
@Composable
internal fun BoxScope.ActivitySearchSelectionBar(
    isLiveBudget: Boolean,
    selection: ActivitySelectionState,
    sortedResultIndices: List<Int>,
    searchableRecords: List<ActivitySearchRecord>,
) {
    val visibleTransactionIds =
        remember(sortedResultIndices, searchableRecords) {
            sortedResultIndices.mapNotNull { searchableRecords.getOrNull(it)?.recordId }.toSet()
        }
    AnimatedVisibility(
        visible = isLiveBudget && selection.selectionMode,
        modifier = Modifier.align(Alignment.BottomCenter),
        enter = tandemFloatingEnter(tandemReduceMotion),
        exit = tandemFloatingExit(tandemReduceMotion),
    ) {
        val allSelected = visibleTransactionIds.isNotEmpty() && selection.selectedTransactionIds.containsAll(visibleTransactionIds)
        TransactionSelectionFloatingBar(
            selectedCount = selection.selectedTransactionIds.size,
            allSelected = allSelected,
            canDelete = selection.selectedTransactionIds.isNotEmpty() && !selection.isDeletingSelection,
            isWorking = selection.isDeletingSelection || selection.runningBulkAction != null,
            onToggleAll = {
                selection.selectAll(if (allSelected) emptySet() else visibleTransactionIds)
            },
            onDelete = { selection.askToDelete() },
            onClose = selection::clear,
            onEdit = { selection.bulkMenuOpen = true },
            modifier = Modifier.measuringSelectionBar(selection),
        )
    }
}
