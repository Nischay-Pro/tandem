@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.activity

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.ACTIVITY_SELECT_ALL_LIMIT
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.activity.ActivitySearchWindow
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.MerchantIconMatcherPack
import app.tandemforactual.ui.core.ui.TransactionSelectionFloatingBar
import app.tandemforactual.ui.core.ui.transactionSyncOperations
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.EmptyState
import app.tandemforactual.ui.design.feedback.TandemLoadingIndicator
import app.tandemforactual.ui.design.rows.SkeletonRows
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemFloatingEnter
import app.tandemforactual.ui.design.theme.tandemFloatingExit
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.feature.activity.components.ActivitySelectionState
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_empty_title
import app.tandemforactual.ui.generated.resources.activity_search_no_matches
import app.tandemforactual.ui.generated.resources.error_state_retry
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RefreshCw
import kotlinx.coroutines.CoroutineScope
import org.jetbrains.compose.resources.stringResource

/** The matches the database finds, a page at a time as the list scrolls, under the suggestions and results header. */
@Composable
internal fun ColumnScope.ActivityWindowResults(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    merchantIconMatcher: MerchantIconMatcherPack?,
    search: String,
    selection: ActivitySelectionState,
    listState: LazyListState,
    compact: Boolean,
    header: @Composable ColumnScope.() -> Unit,
) {
    val window = mobileSession.activity.searchWindow
    val items = window.items
    val budgetId = state.selectedBudgetId
    val scope = rememberCoroutineScope()
    val syncOperations = remember(mobileSession.pendingWrites) { transactionSyncOperations(mobileSession.pendingWrites) }
    val noFilters = state.activitySearchFilters.isEmpty() && search.isBlank()
    val emptyMessage = stringResource(if (noFilters) Res.string.activity_empty_title else Res.string.activity_search_no_matches)
    val canEdit = budgetId.isNotBlank()
    TrackVisibleEnd(listState, window)
    LazyColumn(
        state = listState,
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(bottom = selection.barInset()),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall),
    ) {
        searchHeaderItem(header)
        if (items.isEmpty() && !window.hasFirstPage && window.error == null) item(key = "search-loading") { SkeletonRows() }
        itemsIndexed(items, key = { position, item -> "search:${item.recordId ?: position}" }) { position, item ->
            val previousDate = items.getOrNull(position - 1)?.dateIso
            val grouped = state.activitySortOrder.groupsByDate
            // A low window with the keyboard up has no room for a date heading above the first match.
            val dateInRow = !grouped || (compact && position == 0)
            ActivitySearchResultRow(
                state,
                mobileSession,
                navigation,
                scope,
                merchantIconMatcher,
                item,
                selection,
                syncOperations,
                canEdit,
                showDateHeader = !dateInRow && previousDate != item.dateIso,
                runningBalance = null,
                showDateInRow = dateInRow,
            )
        }
        windowStatusItems(window, budgetId, emptyMessage)
    }
}

/** What follows the matches: more loading, a retry after a failure, or the empty message once the search has read to the end. */
private fun LazyListScope.windowStatusItems(
    window: ActivitySearchWindow,
    budgetId: String,
    emptyMessage: String,
) {
    val items = window.items
    if (window.hasMore && window.error == null) {
        item(key = "search-more") {
            LaunchedEffect(items.size) { window.loadMore(budgetId) }
            Box(Modifier.fillMaxWidth().padding(TandemSpacing.medium), contentAlignment = Alignment.Center) {
                TandemLoadingIndicator(Modifier.size(22.dp), tandemPalette.accent, 2.dp)
            }
        }
    }
    if (window.error != null) {
        item(key = "search-retry") {
            TandemActionButton(
                stringResource(Res.string.error_state_retry),
                TandemActionButtonTone.NEUTRAL,
                modifier = Modifier.fillMaxWidth(),
                icon = Lucide.RefreshCw,
                onClick = window::retry,
            )
        }
    }
    if (items.isEmpty() && window.hasFirstPage && window.error == null) {
        item(key = "search-empty") {
            EmptyState(emptyMessage, modifier = Modifier.fillMaxWidth().padding(TandemSpacing.large))
        }
    }
}

/** The floating bar for selecting every match, however many the list has loaded, or deleting the selection. */
@Composable
internal fun BoxScope.ActivityWindowSelectionBar(
    state: AppState,
    mobileSession: TandemMobileSession,
    scope: CoroutineScope,
    isLiveBudget: Boolean,
    selection: ActivitySelectionState,
) {
    val window = mobileSession.activity.searchWindow
    AnimatedVisibility(
        visible = isLiveBudget && selection.selectionMode,
        modifier = Modifier.align(Alignment.BottomCenter),
        enter = tandemFloatingEnter(tandemReduceMotion),
        exit = tandemFloatingExit(tandemReduceMotion),
    ) {
        val loadedIds = remember(window.items) { window.items.mapNotNull { it.recordId }.toSet() }
        val everyId = if (selection.everyId.isNotEmpty()) selection.everyId else loadedIds.takeIf { !window.hasMore }.orEmpty()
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
                        val budgetId = state.selectedBudgetId
                        selection.selectEvery(scope) { window.matchingIds(budgetId, ACTIVITY_SELECT_ALL_LIMIT) }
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

/** Tells the search window how far down the list is on screen, so a refresh reads that far. */
@Composable
private fun TrackVisibleEnd(
    listState: LazyListState,
    window: ActivitySearchWindow,
) {
    LaunchedEffect(listState) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo }.collect { window.visibleEnd = it.lastOrNull()?.index ?: 0 }
    }
}
