@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.activity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.format.missingNames
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.navigation.openGeneralActivitySearch
import app.tandemforactual.ui.core.navigation.openTransaction
import app.tandemforactual.ui.core.search.ActivitySortOrder
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.transactions.deleteTransactionsWithUndo
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LocalRouteLazyListState
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.rememberRecordNames
import app.tandemforactual.ui.core.ui.TransactionRow
import app.tandemforactual.ui.core.ui.TransactionSelectionFloatingBar
import app.tandemforactual.ui.core.ui.transactionSyncOperation
import app.tandemforactual.ui.core.ui.transactionSyncOperations
import app.tandemforactual.ui.core.ui.transactionToOpen
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.RowMenuAction
import app.tandemforactual.ui.design.rows.SkeletonRows
import app.tandemforactual.ui.design.templates.PageLazyColumn
import app.tandemforactual.ui.design.templates.tandemListItemModifier
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemFloatingEnter
import app.tandemforactual.ui.design.theme.tandemFloatingExit
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.feature.activity.components.ActivitySelectionState
import app.tandemforactual.ui.feature.activity.components.ActivityWindowEffects
import app.tandemforactual.ui.feature.activity.components.activityEmptyItem
import app.tandemforactual.ui.feature.activity.components.activityPageStatusItem
import app.tandemforactual.ui.feature.activity.components.activitySearchEntryItem
import app.tandemforactual.ui.feature.activity.components.activitySelectionMenuActions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun ActivityScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    windowTransactions: List<TransactionItem>,
    onActivitySelectionTotalChanged: (Long?) -> Unit,
    isRefreshing: Boolean,
    onSyncNow: () -> Unit,
    detailInPane: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    val isLiveBudget = state.selectedBudgetId.isNotBlank()
    val activityListState = LocalRouteLazyListState.current ?: rememberLazyListState()
    val window = mobileSession.activity.window
    val names = mobileSession.rememberRecordNames()
    val missing = missingNames()
    val payeeName: (String?) -> String = { id -> id?.let { names.payees[it] ?: missing.deletedPayee } ?: missing.payee }
    ActivityWindowEffects(mobileSession, state.selectedBudgetId, isLiveBudget, activityListState, state.activitySortOrder, payeeName)
    val selection = remember(state.selectedBudgetId) { ActivitySelectionState() }
    ActivitySelectionResetEffect(mobileSession, selection)
    val transactions = windowTransactions
    val showAccountName = showsAccountNames(mobileSession.accountRecords.size)
    val sortedTransactions = transactions
    val shownOrder = window.request?.order ?: state.activitySortOrder
    ScrollToTopOnSortChangeEffect(shownOrder, activityListState)
    val rowContext = rememberActivityRowContext(state, mobileSession, navigation, scope, detailInPane, showAccountName, selection)
    Box(Modifier.fillMaxSize()) {
        val syncOperations = remember(mobileSession.pendingWrites) { transactionSyncOperations(mobileSession.pendingWrites) }
        PageLazyColumn(
            verticalSpacing = TandemSpacing.xxSmall,
            isRefreshing = isRefreshing,
            onRefresh = onSyncNow.takeIf { isLiveBudget },
        ) {
            activitySearchEntryItem { openGeneralActivitySearch(state, navigation) }
            if (isLiveBudget) activitySyncItem(mobileSession, state.selectedBudgetId, navigation)
            item(key = "activity-sort") {
                ActivitySortControl(state.activitySortOrder) { state.activitySortOrder = it }
            }
            val firstPageLoading = window.budgetId != state.selectedBudgetId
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
                    shownOrder,
                    window.aboveDate.takeIf { window.hasNewer },
                )
            }
            if (isLiveBudget) {
                activityPageStatusItem(mobileSession) {
                    scope.launch { window.retry(state.selectedBudgetId) }
                }
            }
            if (selection.selectionMode) item(key = "activity-selection-bottom-inset") { Spacer(Modifier.height(136.dp)) }
        }
        ActivitySelectionBar(state, mobileSession, scope, isLiveBudget, selection, sortedTransactions)
        Column(Modifier.align(Alignment.TopCenter)) {
            ActivityWriteErrorBanner(mobileSession, selection)
            ActivitySelectionLimitNotice(selection)
        }
    }
    ActivityBulkSection(state, mobileSession, selection, isLiveBudget, onActivitySelectionTotalChanged)
}

/** Rows name their account only when the budget has more than one. */
internal fun showsAccountNames(accountCount: Int): Boolean = accountCount > 1

@Composable
private fun ActivitySelectionResetEffect(
    mobileSession: TandemMobileSession,
    selection: ActivitySelectionState,
) {
    LaunchedEffect(mobileSession.activity.window.generation) {
        selection.clear()
    }
}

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
        selection.row.deleteOne(transactionId, reconciled) {
            mobileSession.sessionScope.launch {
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
    shownOrder: ActivitySortOrder,
    dateAbove: String?,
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
                    shownOrder.groupsByDate,
                ) && (index > 0 || dateAbove == null || dateAbove != transaction.dateIso),
            showDateInRow = !shownOrder.groupsByDate,
            showAccount = context.showAccountName,
            showDivider = true,
            syncStatus = transactionSyncOperation(syncOperations, transaction)?.status,
            modifier = if (isLiveBudget) tandemListItemModifier(tandemReduceMotion) else Modifier,
            onLongClick = transactionId?.takeIf { canEdit }?.let { { selection.startSelecting(it) } },
            highlighted =
                context.detailInPane &&
                    selection.row.isOpen(
                        transactionId,
                        state.selectedTransactionRecordId,
                        sortedTransactions,
                    ),
            selectionMenuActions = context.selectionMenuActions,
            onSwipeDelete =
                transactionId?.takeIf { canEdit && !selection.selectionMode }?.let {
                    { context.swipeDelete(selection, it, transaction.reconciled == true) }
                },
            swipeDeleteHeld = transactionId != null && selection.row.holdsSwipe(transactionId),
        ) {
            if (selection.selectionMode && transactionId != null) {
                selection.toggle(transactionId)
            } else {
                selection.row.openedRowId = transactionId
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
        )
    }
}
