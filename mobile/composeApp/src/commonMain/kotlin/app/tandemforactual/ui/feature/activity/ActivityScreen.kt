@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.activity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.navigation.openGeneralActivitySearch
import app.tandemforactual.ui.core.navigation.openTransaction
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.transactions.deleteTransactionsWithUndo
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LocalRouteLazyListState
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.ui.SyncNoticeCard
import app.tandemforactual.ui.core.ui.TransactionRow
import app.tandemforactual.ui.core.ui.TransactionSelectionFloatingBar
import app.tandemforactual.ui.core.ui.transactionSyncNeedsReview
import app.tandemforactual.ui.core.ui.transactionSyncOperation
import app.tandemforactual.ui.core.ui.transactionSyncOperations
import app.tandemforactual.ui.core.ui.transactionToOpen
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.RowMenuAction
import app.tandemforactual.ui.design.rows.SkeletonRows
import app.tandemforactual.ui.design.templates.PageLazyColumn
import app.tandemforactual.ui.design.templates.bottomBarOverlap
import app.tandemforactual.ui.design.templates.tandemListItemModifier
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemFloatingEnter
import app.tandemforactual.ui.design.theme.tandemFloatingExit
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.feature.activity.components.ActivityBulkActions
import app.tandemforactual.ui.feature.activity.components.ActivityBulkItem
import app.tandemforactual.ui.feature.activity.components.ActivityPagingEffects
import app.tandemforactual.ui.feature.activity.components.ActivitySelectionState
import app.tandemforactual.ui.feature.activity.components.activityBulkItems
import app.tandemforactual.ui.feature.activity.components.activityEmptyItem
import app.tandemforactual.ui.feature.activity.components.activityPageStatusItem
import app.tandemforactual.ui.feature.activity.components.activitySearchEntryItem
import app.tandemforactual.ui.feature.activity.components.activitySelectionMenuActions
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_sync_needs_review
import app.tandemforactual.ui.generated.resources.activity_sync_needs_review_detail
import app.tandemforactual.ui.generated.resources.activity_sync_waiting
import app.tandemforactual.ui.generated.resources.activity_sync_waiting_detail
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.TriangleAlert
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.put
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ActivityScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    liveTransactions: List<TransactionItem>,
    sortCache: ActivityTransactionSortCache,
    onActivitySelectionTotalChanged: (Long?) -> Unit,
    isRefreshing: Boolean,
    onSyncNow: () -> Unit,
    detailInPane: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    val isLiveBudget = state.selectedBudgetId.isNotBlank()
    val activityListState = LocalRouteLazyListState.current ?: rememberLazyListState()
    ActivityPagingEffects(mobileSession, state.selectedBudgetId, isLiveBudget, activityListState, state.activitySortOrder)
    val selection = remember(state.selectedBudgetId) { ActivitySelectionState() }
    ActivitySelectionResetEffect(mobileSession, selection)
    val transactions = remember(liveTransactions) { liveTransactions.filterNot(TransactionItem::isSplitParent) }
    val showAccountName = remember(transactions) { spansSeveralAccounts(transactions) }
    val sortedRows = rememberSortedActivityTransactions(state, liveTransactions, transactions, sortCache)
    val sortedTransactions = sortedRows.rows
    ScrollToTopOnSortChangeEffect(sortedRows.order, activityListState)
    val rowContext = rememberActivityRowContext(state, mobileSession, navigation, scope, detailInPane, showAccountName, selection)
    ActivitySelectionTotalEffect(state.selectedBudgetId, isLiveBudget, selection, sortedTransactions, onActivitySelectionTotalChanged)
    Box(Modifier.fillMaxSize()) {
        val syncOperations = remember(mobileSession.pendingWrites) { transactionSyncOperations(mobileSession.pendingWrites) }
        PageLazyColumn(
            verticalSpacing = TandemSpacing.xxSmall,
            isRefreshing = isRefreshing,
            onRefresh = onSyncNow.takeIf { isLiveBudget },
        ) {
            activitySearchEntryItem { openGeneralActivitySearch(state, navigation) }
            if (isLiveBudget) activitySyncItem(syncOperations, navigation)
            item(key = "activity-sort") {
                ActivitySortControl(state.activitySortOrder) { state.activitySortOrder = it }
            }
            val firstPageLoading = mobileSession.activity.activityTransactionPageBudgetId != state.selectedBudgetId
            if (isLiveBudget && transactions.isEmpty() && firstPageLoading) {
                item(key = "activity-loading") { SkeletonRows() }
            } else if (transactions.isEmpty()) {
                activityEmptyItem(isLiveBudget, navigation)
            } else {
                activityTransactionItems(
                    rowContext,
                    sortedTransactions,
                    selection,
                    syncOperations,
                )
            }
            if (isLiveBudget) {
                activityPageStatusItem(mobileSession) {
                    scope.launch { mobileSession.activity.loadMoreActivityTransactions(state.selectedBudgetId) }
                }
            }
            if (selection.selectionMode) item(key = "activity-selection-bottom-inset") { Spacer(Modifier.height(136.dp)) }
        }
        ActivitySelectionBar(state, mobileSession, scope, isLiveBudget, selection, sortedTransactions)
        ActivityWriteErrorBanner(mobileSession, selection, Modifier.align(Alignment.TopCenter))
    }
    val selectedIds = selection.selectedTransactionIds
    val bulkItems = remember(selectedIds, sortedTransactions) { activityBulkItems(selectedIds, sortedTransactions) }
    ActivityBulkDeleteEffect(mobileSession, state.selectedBudgetId, selection, bulkItems.count(ActivityBulkItem::reconciled))
    ReconciledDeleteDialog(mobileSession, state.selectedBudgetId, selection)
    ActivityBulkActions(state, mobileSession, selection, bulkItems)
}

@Composable
private fun ActivitySelectionResetEffect(
    mobileSession: TandemMobileSession,
    selection: ActivitySelectionState,
) {
    LaunchedEffect(mobileSession.activity.activityTransactionPageGeneration) {
        selection.clear()
        selection.askingToDelete = false
        selection.confirmBulkDelete = false
    }
}

private fun spansSeveralAccounts(transactions: List<TransactionItem>): Boolean =
    transactions
        .asSequence()
        .map(TransactionItem::account)
        .distinct()
        .take(2)
        .count() > 1

@Composable
private fun ActivityWriteErrorBanner(
    mobileSession: TandemMobileSession,
    selection: ActivitySelectionState,
    modifier: Modifier = Modifier,
) {
    mobileSession.transactionWriteMessage?.takeIf { selection.selectionMode }?.let {
        InlineMessage(
            it.resolve(),
            InlineMessageKind.ERROR,
            modifier = modifier.padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.small),
        )
    }
}

@Composable
private fun rememberSortedActivityTransactions(
    state: AppState,
    transactionSource: List<TransactionItem>,
    transactions: List<TransactionItem>,
    sortCache: ActivityTransactionSortCache,
): SortedActivityRows {
    val selectedSortOrder = state.activitySortOrder
    val cachedSorted = sortCache.get(state.selectedBudgetId, transactionSource, selectedSortOrder)
    val ready =
        remember(transactions, cachedSorted, selectedSortOrder) { readySortedActivityRows(transactions, cachedSorted, selectedSortOrder) }
    var sorted by remember(state.selectedBudgetId) { mutableStateOf(ready ?: SortedActivityRows(emptyList(), selectedSortOrder)) }
    LaunchedEffect(state.selectedBudgetId, transactionSource, selectedSortOrder) {
        sorted = ready
            ?: SortedActivityRows(
                withContext(Dispatchers.Default) { sortActivityTransactions(transactions, selectedSortOrder) }
                    .also { sortCache.put(state.selectedBudgetId, transactionSource, selectedSortOrder, it) },
                selectedSortOrder,
            )
    }
    return ready ?: sorted
}

/** Reports the selected transactions' total to the shell while selecting, and clears it on leaving. */
@Composable
private fun ActivitySelectionTotalEffect(
    budgetId: String,
    isLiveBudget: Boolean,
    selection: ActivitySelectionState,
    sortedTransactions: List<TransactionItem>,
    onActivitySelectionTotalChanged: (Long?) -> Unit,
) {
    val selectedTotalMinor =
        remember(sortedTransactions, selection.selectedTransactionIds) {
            sortedTransactions
                .asSequence()
                .filter { it.recordId in selection.selectedTransactionIds }
                .sumOf(TransactionItem::amountMinorUnits)
        }
    LaunchedEffect(isLiveBudget, selection.selectionMode, selection.selectedTransactionIds, selectedTotalMinor) {
        onActivitySelectionTotalChanged(
            selectedTotalMinor.takeIf { isLiveBudget && selection.selectionMode && selection.selectedTransactionIds.isNotEmpty() },
        )
    }
    DisposableEffect(budgetId) {
        onDispose { onActivitySelectionTotalChanged(null) }
    }
}

/** A notice for changes that are waiting to sync or need review. */
private fun LazyListScope.activitySyncItem(
    syncOperations: Map<String, OutboxOperationEntity>,
    navigation: AppNavigation,
) {
    item(key = "activity-sync") {
        val needsReview = syncOperations.values.count { transactionSyncNeedsReview(it.status) }
        val waiting = syncOperations.size - needsReview
        AnimatedVisibility(syncOperations.isNotEmpty()) {
            if (needsReview > 0) {
                SyncNoticeCard(
                    Lucide.TriangleAlert,
                    tandemPalette.warning,
                    pluralStringResource(Res.plurals.activity_sync_needs_review, needsReview, needsReview),
                    stringResource(Res.string.activity_sync_needs_review_detail),
                    onClick = { navigation.open(AppRoute.SYNC_CENTER) },
                )
            } else {
                SyncNoticeCard(
                    Lucide.Clock,
                    tandemPalette.accent,
                    pluralStringResource(Res.plurals.activity_sync_waiting, waiting, waiting),
                    stringResource(Res.string.activity_sync_waiting_detail),
                    onClick = { navigation.open(AppRoute.PENDING_CHANGES) },
                )
            }
        }
    }
}

private class ActivityRowContext(
    val state: AppState,
    val mobileSession: TandemMobileSession,
    val navigation: AppNavigation,
    val scope: CoroutineScope,
    val isLiveBudget: Boolean,
    val detailInPane: Boolean,
    val showAccountName: Boolean,
    val selectionMenuActions: List<RowMenuAction>,
) {
    fun swipeDelete(
        selection: ActivitySelectionState,
        transactionId: String,
        reconciled: Boolean,
    ) {
        selection.deleteOne(transactionId, reconciled) {
            scope.launch {
                mobileSession.transactions.deleteTransactionsWithUndo(state.selectedBudgetId, setOf(transactionId))
            }
        }
    }
}

@Composable
private fun rememberActivityRowContext(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    scope: CoroutineScope,
    detailInPane: Boolean,
    showAccountName: Boolean,
    selection: ActivitySelectionState,
): ActivityRowContext {
    val isLiveBudget = state.selectedBudgetId.isNotBlank()
    val menuActions = activitySelectionMenuActions(selection)
    return remember(state, mobileSession, navigation, scope, isLiveBudget, detailInPane, showAccountName, menuActions) {
        ActivityRowContext(state, mobileSession, navigation, scope, isLiveBudget, detailInPane, showAccountName, menuActions)
    }
}

/** The sorted transaction rows, with date headers, selection, swipe to delete and opening. */
private fun LazyListScope.activityTransactionItems(
    context: ActivityRowContext,
    sortedTransactions: List<TransactionItem>,
    selection: ActivitySelectionState,
    syncOperations: Map<String, OutboxOperationEntity>,
) {
    val state = context.state
    val isLiveBudget = context.isLiveBudget
    val canEdit = isLiveBudget && !state.readOnlyMode
    itemsIndexed(
        sortedTransactions,
        key = ::activityRowKey,
        contentType = { _, _ -> "activity-transaction" },
    ) { index, transaction ->
        val transactionId = transaction.recordId
        TransactionRow(
            transaction,
            state.privacyModeEnabled,
            activityStyle = true,
            selectionMode = selection.selectionMode,
            selected = transactionId != null && transactionId in selection.selectedTransactionIds,
            showDateHeader =
                shouldShowActivityDateHeader(
                    transaction.dateLabel,
                    sortedTransactions.getOrNull(index - 1)?.dateLabel,
                    state.activitySortOrder.groupsByDate,
                ),
            showDateInRow = !state.activitySortOrder.groupsByDate,
            showAccount = context.showAccountName,
            showDivider = true,
            syncStatus = transactionSyncOperation(syncOperations, transaction)?.status,
            modifier = if (isLiveBudget) tandemListItemModifier(tandemReduceMotion) else Modifier,
            onLongClick = transactionId?.takeIf { canEdit }?.let { { selection.startSelecting(it) } },
            highlighted = context.detailInPane && selection.isOpen(transactionId, state.selectedTransactionRecordId, sortedTransactions),
            selectionMenuActions = context.selectionMenuActions,
            onSwipeDelete =
                transactionId?.takeIf { canEdit && !selection.selectionMode }?.let {
                    { context.swipeDelete(selection, it, transaction.reconciled == true) }
                },
            swipeDeleteHeld = transactionId != null && selection.holdsSwipe(transactionId),
        ) {
            if (selection.selectionMode && transactionId != null) {
                selection.toggle(transactionId)
            } else {
                selection.openedRowId = transactionId
                openTransaction(
                    state,
                    context.navigation,
                    transactionToOpen(syncOperations, sortedTransactions, transaction),
                    isLive = isLiveBudget,
                    navigate = !context.detailInPane,
                )
            }
        }
    }
}

/** The floating bar for selecting every transaction or deleting the selection. */
@Composable
private fun BoxScope.ActivitySelectionBar(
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
        val allSelected =
            selectableIds.isNotEmpty() &&
                !mobileSession.activity.hasMoreActivityTransactions &&
                selection.selectedTransactionIds.containsAll(selectableIds)
        TransactionSelectionFloatingBar(
            selectedCount = selection.selectedTransactionIds.size,
            allSelected = allSelected,
            canDelete = selection.selectedTransactionIds.isNotEmpty() && !selection.isDeletingSelection,
            isWorking = selection.isSelectingAll || selection.runningBulkAction != null,
            onToggleAll = {
                if (!selection.isSelectingAll) {
                    if (allSelected) {
                        selection.selectedTransactionIds = emptySet()
                        selection.selectionMode = false
                    } else {
                        scope.launch { selectAllActivityTransactions(mobileSession, state.selectedBudgetId, selection) }
                    }
                }
            },
            onDelete = { selection.askingToDelete = true },
            onClose = selection::clear,
            onEdit = { selection.bulkMenuOpen = true },
        )
    }
}

private suspend fun selectAllActivityTransactions(
    mobileSession: TandemMobileSession,
    budgetId: String,
    selection: ActivitySelectionState,
) {
    selection.isSelectingAll = true
    try {
        while (mobileSession.activity.hasMoreActivityTransactions &&
            mobileSession.activity.activityTransactionPageError == null
        ) {
            mobileSession.activity.loadMoreActivityTransactions(budgetId)
        }
        if (mobileSession.activity.activityTransactionPageError == null) {
            selection.selectedTransactionIds =
                mobileSession.activity.activityTransactionRecords
                    .filterNot(BudgetRecordEntity::isParent)
                    .mapTo(mutableSetOf(), BudgetRecordEntity::recordId)
        }
    } finally {
        selection.isSelectingAll = false
    }
}
