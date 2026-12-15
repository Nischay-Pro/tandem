@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.activity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.BALANCE_CURRENT_COLUMN
import app.tandemforactual.ui.core.format.TransactionDateLabels
import app.tandemforactual.ui.core.format.rememberTodayIsoDate
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.transactionDateLabels
import app.tandemforactual.ui.core.navigation.openTransaction
import app.tandemforactual.ui.core.search.ActivitySearchField
import app.tandemforactual.ui.core.search.ActivitySearchFilter
import app.tandemforactual.ui.core.search.ActivitySearchRecord
import app.tandemforactual.ui.core.search.ActivitySortOrder
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.transactions.deleteTransactionsWithUndo
import app.tandemforactual.ui.core.state.ActivitySearchResultCache
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LocalRouteLazyListState
import app.tandemforactual.ui.core.state.MerchantIconMatcherPack
import app.tandemforactual.ui.core.state.ScheduledOccurrence
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.state.longValue
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.ui.ActivitySearchInput
import app.tandemforactual.ui.core.ui.ScheduledOccurrencesCard
import app.tandemforactual.ui.core.ui.TransactionRow
import app.tandemforactual.ui.core.ui.TransactionSelectionFloatingBar
import app.tandemforactual.ui.core.ui.rememberRegisterOccurrences
import app.tandemforactual.ui.core.ui.transactionSyncOperations
import app.tandemforactual.ui.design.feedback.EmptyState
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.SkeletonRows
import app.tandemforactual.ui.design.templates.bottomBarOverlap
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemFloatingEnter
import app.tandemforactual.ui.design.theme.tandemFloatingExit
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.feature.activity.components.ActivityBulkActions
import app.tandemforactual.ui.feature.activity.components.ActivityBulkItem
import app.tandemforactual.ui.feature.activity.components.ActivitySavedSearchControls
import app.tandemforactual.ui.feature.activity.components.ActivitySearchEvaluationState
import app.tandemforactual.ui.feature.activity.components.ActivitySearchFilterChips
import app.tandemforactual.ui.feature.activity.components.ActivitySearchIndexState
import app.tandemforactual.ui.feature.activity.components.ActivitySearchResultsHeader
import app.tandemforactual.ui.feature.activity.components.ActivitySearchSelectionTotalEffect
import app.tandemforactual.ui.feature.activity.components.ActivitySearchSuggestions
import app.tandemforactual.ui.feature.activity.components.ActivitySelectionState
import app.tandemforactual.ui.feature.activity.components.SaveActivitySearchSheet
import app.tandemforactual.ui.feature.activity.components.SaveActivitySearchState
import app.tandemforactual.ui.feature.activity.components.activitySearchBulkItems
import app.tandemforactual.ui.feature.activity.components.activitySelectionMenuActions
import app.tandemforactual.ui.feature.activity.components.rememberActivityQuickFilters
import app.tandemforactual.ui.feature.activity.components.rememberActivitySearchEvaluation
import app.tandemforactual.ui.feature.activity.components.rememberActivitySearchIndex
import app.tandemforactual.ui.feature.activity.components.rememberReceiptMarkedRecords
import app.tandemforactual.ui.feature.activity.components.rememberSaveActivitySearchState
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_empty_title
import app.tandemforactual.ui.generated.resources.activity_search_no_matches
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ActivitySearchScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    merchantIconMatcher: MerchantIconMatcherPack?,
    onActivitySelectionTotalChanged: (Long?) -> Unit,
    autoFocusSearch: Boolean,
) {
    val scope = rememberCoroutineScope()
    var search by rememberSaveable { mutableStateOf(state.activitySearchQuery) }
    val saveSearch = rememberSaveActivitySearchState()
    val isLiveBudget = state.selectedBudgetId.isNotBlank()
    val selection = remember(state.selectedBudgetId) { ActivitySelectionState() }
    val filters = state.activitySearchFilters
    val cachedSearch = state.activitySearchCache?.takeIf { it.budgetId == state.selectedBudgetId }
    val index = rememberActivitySearchIndex(state, mobileSession, isLiveBudget, cachedSearch)
    val searchableRecords = rememberReceiptMarkedRecords(index.searchableRecords, state.activitySearchResultCache?.sourceRecords)
    val cachedEvaluation = cachedSearchEvaluation(state, search, filters, searchableRecords)
    val quickFilters = rememberActivityQuickFilters(searchableRecords)
    val evaluation = rememberActivitySearchEvaluation(state, search, filters, searchableRecords, quickFilters, cachedEvaluation)
    ActivitySearchSelectionTotalEffect(state.selectedBudgetId, isLiveBudget, selection, searchableRecords, onActivitySelectionTotalChanged)
    val resultsListState = LocalRouteLazyListState.current ?: rememberLazyListState()
    SearchQueryChangedEffect(search, filters, selection, resultsListState)
    val onSearchChange: (String) -> Unit = {
        search = it
        state.activitySearchQuery = it
    }
    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = TandemSpacing.screen, vertical = TandemSpacing.medium),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
        ) {
            ActivitySearchInput(
                value = search,
                onValueChange = onSearchChange,
                autoFocus = autoFocusSearch,
                focusRequestKey = state.activitySearchFocusRequest,
            )
            ActivitySavedSearchControls(state, mobileSession, scope, search, saveSearch, onSearchChange)
            if (filters.isNotEmpty()) ActivitySearchFilterChips(filters) { state.activitySearchFilters = filters - it }
            val writeError = mobileSession.transactionWriteMessage.takeIf { selection.selectionMode }
            writeError?.let { InlineMessage(it.resolve(), InlineMessageKind.ERROR) }
            ActivitySearchResults(
                state,
                mobileSession,
                navigation,
                merchantIconMatcher,
                search,
                index,
                evaluation,
                selection,
                resultsListState,
            ) {
                ActivitySearchSuggestions(state, search, quickFilters, evaluation.suggestions) { onSearchChange("") }
                ActivitySearchResultsHeader(state, search.isNotBlank() || filters.isNotEmpty(), evaluation.resultIndices.size)
            }
        }
        ActivitySearchSelectionBar(isLiveBudget, selection, evaluation.sortedMatches.indices, evaluation.sortedMatches.records)
    }
    ActivitySaveSearchSheet(state, mobileSession, scope, saveSearch, search, filters)
    ActivitySearchBulkActions(state, mobileSession, selection, searchableRecords)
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

/** The suggestions and results header, then a skeleton, an empty state or the matching transactions, scrolling together. */
@Composable
private fun ColumnScope.ActivitySearchResults(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    merchantIconMatcher: MerchantIconMatcherPack?,
    search: String,
    index: ActivitySearchIndexState,
    evaluation: ActivitySearchEvaluationState,
    selection: ActivitySelectionState,
    resultsListState: LazyListState,
    header: @Composable ColumnScope.() -> Unit,
) {
    val isLiveBudget = state.selectedBudgetId.isNotBlank()
    val filters = state.activitySearchFilters
    val registerAccount = filters.singleOrNull()?.takeIf { it.field == ActivitySearchField.ACCOUNT && search.isBlank() }?.value
    val scheduled = rememberRegisterOccurrences(mobileSession, registerAccount)
    val balanceNow =
        registerAccount
            ?.takeIf { state.activitySortOrder == ActivitySortOrder.NEWEST_FIRST }
            ?.let { id -> mobileSession.accountRecords.firstOrNull { it.recordId == id } }
            ?.recordBody()
            ?.longValue(BALANCE_CURRENT_COLUMN)
    val body = activitySearchBody(isLiveBudget && !index.isReady(mobileSession, state.selectedBudgetId), evaluation)
    val emptyTitle = if (filters.isEmpty() && search.isBlank()) Res.string.activity_empty_title else Res.string.activity_search_no_matches
    val emptyMessage = stringResource(emptyTitle)
    ActivitySearchResultList(
        state,
        mobileSession,
        navigation,
        merchantIconMatcher,
        if (body == ActivitySearchBody.RESULTS) evaluation.sortedMatches.indices else emptyList(),
        evaluation.sortedMatches.records,
        selection,
        resultsListState,
        if (body == ActivitySearchBody.LOADING) emptyList() else scheduled,
        balanceNow,
        leadingItems = {
            searchHeaderItem(header)
            if (body == ActivitySearchBody.LOADING) item(key = "search-loading") { SkeletonRows() }
        },
        trailingItems = {
            if (body == ActivitySearchBody.EMPTY) {
                item(key = "search-empty") {
                    EmptyState(emptyMessage, modifier = Modifier.fillMaxWidth().padding(TandemSpacing.large))
                }
            }
        },
    )
}

private enum class ActivitySearchBody { LOADING, EMPTY, RESULTS }

private fun activitySearchBody(
    isIndexing: Boolean,
    evaluation: ActivitySearchEvaluationState,
): ActivitySearchBody =
    when {
        isIndexing -> ActivitySearchBody.LOADING
        evaluation.isEvaluatingSearch && evaluation.resultIndices.isEmpty() -> ActivitySearchBody.LOADING
        evaluation.resultIndices.isEmpty() -> ActivitySearchBody.EMPTY
        else -> ActivitySearchBody.RESULTS
    }

private fun LazyListScope.searchHeaderItem(header: @Composable ColumnScope.() -> Unit) {
    item(key = "search-header") {
        Column(
            Modifier.fillMaxWidth().padding(bottom = TandemSpacing.medium),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
            content = header,
        )
    }
}

/** The matching transactions with date headers, selection and opening. */
@Composable
private fun ColumnScope.ActivitySearchResultList(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    merchantIconMatcher: MerchantIconMatcherPack?,
    sortedResultIndices: List<Int>,
    searchableRecords: List<ActivitySearchRecord>,
    selection: ActivitySelectionState,
    resultsListState: LazyListState,
    scheduled: List<ScheduledOccurrence>,
    balanceNow: Long?,
    leadingItems: LazyListScope.() -> Unit,
    trailingItems: LazyListScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    val syncOperations = remember(mobileSession.pendingWrites) { transactionSyncOperations(mobileSession.pendingWrites) }
    val todayIso = rememberTodayIsoDate()
    val dateLabels = transactionDateLabels()
    val balances =
        remember(sortedResultIndices, searchableRecords, balanceNow, todayIso) {
            balanceNow?.let { now ->
                val rows =
                    sortedResultIndices.mapNotNull { index ->
                        searchableRecords.getOrNull(index)?.let { it.dateIso to it.amountMinorUnits }
                    }
                runningBalances(rows, now, todayIso)
            }
        }
    val isLiveBudget = state.selectedBudgetId.isNotBlank()
    LazyColumn(
        state = resultsListState,
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(bottom = if (selection.selectionMode) 88.dp else 0.dp),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall),
    ) {
        leadingItems()
        if (scheduled.isNotEmpty()) {
            item(key = "register-scheduled") { ScheduledOccurrencesCard(state, mobileSession, navigation, scheduled) }
        }
        itemsIndexed(
            sortedResultIndices,
            key = { _, index ->
                val record = searchableRecords.getOrNull(index)
                "search:${record?.recordId ?: index}"
            },
        ) { position, index ->
            searchableRecords.getOrNull(index)?.let { record ->
                val previousDate =
                    sortedResultIndices
                        .getOrNull(position - 1)
                        ?.let(searchableRecords::getOrNull)
                        ?.dateIso
                ActivitySearchResultRow(
                    state,
                    mobileSession,
                    navigation,
                    scope,
                    merchantIconMatcher,
                    record,
                    selection,
                    syncOperations,
                    isLiveBudget,
                    todayIso,
                    dateLabels,
                    showDateHeader = previousDate != record.dateIso,
                    runningBalance = balances?.getOrNull(position),
                )
            }
        }
        trailingItems()
    }
}

private fun ActivitySearchIndexState.isReady(
    mobileSession: TandemMobileSession,
    budgetId: String,
): Boolean = mobileSession.activitySearchRecordsBudgetId == budgetId && loadedSearchBudgetId == budgetId && !isBuildingSearchRecords

/** One matching transaction row, toggling selection or opening it on tap. */
@Composable
private fun ActivitySearchResultRow(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    scope: CoroutineScope,
    merchantIconMatcher: MerchantIconMatcherPack?,
    record: ActivitySearchRecord,
    selection: ActivitySelectionState,
    syncOperations: Map<String, OutboxOperationEntity>,
    isLiveBudget: Boolean,
    todayIso: String,
    dateLabels: TransactionDateLabels,
    showDateHeader: Boolean,
    runningBalance: Long?,
) {
    val transaction =
        remember(record, state.budgetDisplaySettings, merchantIconMatcher, todayIso, dateLabels) {
            record.toTransactionItem(state.budgetDisplaySettings, merchantIconMatcher, todayIso, dateLabels)
        }
    val transactionId = transaction.recordId
    val canEdit = isLiveBudget && !state.readOnlyMode
    TransactionRow(
        transaction,
        state.privacyModeEnabled,
        activityStyle = true,
        selectionMode = selection.selectionMode,
        selected = transactionId != null && transactionId in selection.selectedTransactionIds,
        showDateHeader = showDateHeader,
        showAccount = true,
        showDivider = true,
        syncStatus = transactionId?.let { syncOperations[it]?.status },
        onLongClick = transactionId?.takeIf { canEdit }?.let { { selection.startSelecting(it) } },
        selectionMenuActions = activitySelectionMenuActions(selection),
        runningBalance = runningBalance?.let { state.formatCurrency(it) },
        onSwipeDelete =
            if (canEdit && !selection.selectionMode && transactionId != null) {
                {
                    selection.deleteOne(transactionId, transaction.reconciled == true) {
                        scope.launch {
                            mobileSession.transactions.deleteTransactionsWithUndo(state.selectedBudgetId, setOf(transactionId))
                        }
                    }
                }
            } else {
                null
            },
        swipeDeleteHeld = transactionId != null && selection.holdsSwipe(transactionId),
    ) {
        if (selection.selectionMode && transactionId != null) {
            selection.toggle(transactionId)
        } else {
            openTransaction(state, navigation, transaction, isLive = isLiveBudget)
        }
    }
}

/** The floating bar for selecting every visible result or deleting the selection. */
@Composable
private fun BoxScope.ActivitySearchSelectionBar(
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
        modifier = Modifier.align(Alignment.BottomStart).padding(bottom = bottomBarOverlap()),
        enter = tandemFloatingEnter(tandemReduceMotion),
        exit = tandemFloatingExit(tandemReduceMotion),
    ) {
        val allSelected = visibleTransactionIds.isNotEmpty() && selection.selectedTransactionIds.containsAll(visibleTransactionIds)
        TransactionSelectionFloatingBar(
            allSelected = allSelected,
            canDelete = selection.selectedTransactionIds.isNotEmpty() && !selection.isDeletingSelection,
            isWorking = selection.isDeletingSelection || selection.runningBulkAction != null,
            onToggleAll = {
                selection.selectedTransactionIds = if (allSelected) emptySet() else visibleTransactionIds
                if (allSelected) selection.selectionMode = false
            },
            onDelete = { selection.askingToDelete = true },
            modifier = Modifier.padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.medium),
            onEdit = { selection.bulkMenuOpen = true },
        )
    }
}

/** Clears the selection and returns to the top when the query or filters change, so new suggestions are in view. */
@Composable
private fun SearchQueryChangedEffect(
    search: String,
    filters: List<ActivitySearchFilter>,
    selection: ActivitySelectionState,
    resultsListState: LazyListState,
) {
    var shownQuery by remember { mutableStateOf(search to filters) }
    LaunchedEffect(search, filters) {
        selection.clear()
        if (shownQuery != (search to filters)) {
            shownQuery = search to filters
            resultsListState.scrollToItem(0)
        }
    }
}

@Composable
private fun ActivitySaveSearchSheet(
    state: AppState,
    mobileSession: TandemMobileSession,
    scope: CoroutineScope,
    saveSearch: SaveActivitySearchState,
    search: String,
    filters: List<ActivitySearchFilter>,
) {
    val savedSearches = mobileSession.planning.savedSearches
    SaveActivitySearchSheet(saveSearch) { name ->
        val id = savedSearches.firstOrNull { it.name.equals(name, ignoreCase = true) }?.id ?: newSavedSearchId()
        val entry = SavedActivitySearch(state.selectedBudgetId, name, search, filters)
        scope.launch { mobileSession.planning.saveSearch(state.selectedBudgetId, entry.toSavedSearch(id)) }
    }
}
