@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.activity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.format.rememberTodayIsoDate
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.transactionDateLabels
import app.tandemforactual.ui.core.navigation.openTransaction
import app.tandemforactual.ui.core.search.ActivitySearchField
import app.tandemforactual.ui.core.search.ActivitySearchRecord
import app.tandemforactual.ui.core.search.ActivitySortOrder
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.transactions.deleteTransactionsWithUndo
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LocalRouteLazyListState
import app.tandemforactual.ui.core.state.MerchantIconMatcherPack
import app.tandemforactual.ui.core.state.ScheduledOccurrence
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.ui.ActivitySearchInput
import app.tandemforactual.ui.core.ui.ScheduledOccurrencesCard
import app.tandemforactual.ui.core.ui.TransactionRow
import app.tandemforactual.ui.core.ui.rememberRegisterOccurrences
import app.tandemforactual.ui.core.ui.transactionSyncOperation
import app.tandemforactual.ui.core.ui.transactionSyncOperations
import app.tandemforactual.ui.design.feedback.EmptyState
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.SkeletonRows
import app.tandemforactual.ui.design.templates.SearchPage
import app.tandemforactual.ui.design.templates.bottomBarOverlap
import app.tandemforactual.ui.design.templates.searchPageCompacts
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.feature.activity.components.ActivitySavedSearchControls
import app.tandemforactual.ui.feature.activity.components.ActivitySearchEvaluationState
import app.tandemforactual.ui.feature.activity.components.ActivitySearchIndexState
import app.tandemforactual.ui.feature.activity.components.ActivitySearchProgress
import app.tandemforactual.ui.feature.activity.components.ActivitySearchResultsHeader
import app.tandemforactual.ui.feature.activity.components.ActivitySearchSuggestions
import app.tandemforactual.ui.feature.activity.components.ActivitySelectionState
import app.tandemforactual.ui.feature.activity.components.activitySelectionMenuActions
import app.tandemforactual.ui.feature.activity.components.rememberSaveActivitySearchState
import app.tandemforactual.ui.feature.activity.components.rememberWindowedRefinements
import app.tandemforactual.ui.feature.activity.components.rememberWindowedSearch
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_empty_title
import app.tandemforactual.ui.generated.resources.activity_saved_search_filters
import app.tandemforactual.ui.generated.resources.activity_search_no_matches
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ActivitySearchScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    merchantIconMatcher: MerchantIconMatcherPack?,
    onActivitySelectionTotalChanged: (Long?) -> Unit,
    liveAccounts: List<LiveAccountSummary>,
    autoFocusSearch: Boolean,
) {
    val scope = rememberCoroutineScope()
    var search by rememberSaveable { mutableStateOf(state.activitySearchQuery) }
    val saveSearch = rememberSaveActivitySearchState()
    val selection = remember(state.selectedBudgetId) { ActivitySelectionState() }
    val filters = state.activitySearchFilters
    val windowed = rememberWindowedSearch(state, mobileSession, search, filters) != null
    val memory = if (windowed) null else rememberActivitySearchScreenData(state, mobileSession, search, filters)
    val (windowQuickFilters, windowSuggestions) = rememberWindowedRefinements(state, mobileSession, windowed, search)
    val resultsListState = LocalRouteLazyListState.current ?: rememberLazyListState()
    SearchQueryChangedEffect(search, filters, selection, resultsListState)
    ScrollToTopOnSortChangeEffect(memory?.evaluation?.sortedMatches?.order ?: state.activitySortOrder, resultsListState)
    val focusRequest = state.activitySearchFocusRequest
    val focusOnOpen = remember(focusRequest) { searchFocusesOnOpen(state) }
    LaunchedEffect(focusRequest) { state.activitySearchFocusHandled = focusRequest }
    val onSearchChange: (String) -> Unit = {
        search = it
        state.activitySearchQuery = it
    }
    var fieldFocused by remember { mutableStateOf(false) }
    // The selected total is in the title bar, so selecting keeps it.
    val compact = searchPageCompacts(fieldFocused) && !selection.selectionMode
    val signs = compactSearchSigns(compact, windowed, resultsListState, mobileSession, search to filters)
    Box(Modifier.fillMaxSize()) {
        SearchPage(
            compact,
            onFocusChange = { fieldFocused = it },
            field = { ActivitySearchInput(search, onSearchChange, autoFocusSearch && focusOnOpen, focusRequest, busy = signs.busy) },
            compactEnd = { ActiveFilterCount(filters.size) },
        ) {
            if (!compact) ActivitySavedSearchControls(state, mobileSession, scope, search, saveSearch, onSearchChange)
            ActivitySearchProgress(mobileSession, signs.quiet)
            val writeError = mobileSession.transactionWriteMessage.takeIf { selection.selectionMode }
            writeError?.let { InlineMessage(it.resolve(), InlineMessageKind.ERROR) }
            if (windowed) ActivitySelectionLimitNotice(selection)
            ActivitySearchResults(
                state,
                mobileSession,
                navigation,
                merchantIconMatcher,
                search,
                memory,
                selection,
                resultsListState,
                liveAccounts,
                compact,
            ) {
                ActivitySearchSuggestions(
                    state,
                    search,
                    memory?.quickFilters ?: windowQuickFilters,
                    memory?.evaluation?.suggestions ?: windowSuggestions,
                ) { onSearchChange("") }
                ActivitySearchResultsHeader(state, search.isNotBlank() || filters.isNotEmpty(), shownCount(memory, mobileSession))
            }
        }
        ActivitySearchBar(memory?.evaluation, state, mobileSession, scope, selection)
    }
    ActivitySaveSearchSheet(state, mobileSession, scope, saveSearch, search, filters)
    ActivitySearchBulk(memory?.searchableRecords, state, mobileSession, selection, onActivitySelectionTotalChanged)
}

/** Says that filters are on while their chips make room for the results. */
@Composable
private fun ActiveFilterCount(count: Int) {
    if (count == 0) return
    Text(
        pluralStringResource(Res.plurals.activity_saved_search_filters, count, count),
        color = tandemPalette.accent,
        fontSize = TandemTypography.caption,
    )
}

private fun shownCount(
    memory: ActivitySearchScreenData?,
    mobileSession: TandemMobileSession,
): Int {
    val window = mobileSession.activity.searchWindow
    return memory?.evaluation?.resultIndices?.size ?: (window.matchCount ?: window.items.size.toLong()).toInt()
}

/**
 * Whether opening search should bring up the keyboard: only for a new, blank search. One opened with a filter, such
 * as from a payee or tag, shows its results, and coming back to a search left open doesn't type into it again.
 */
internal fun searchFocusesOnOpen(state: AppState): Boolean =
    state.activitySearchFocusRequest != state.activitySearchFocusHandled &&
        state.activitySearchQuery.isBlank() &&
        state.activitySearchFilters.isEmpty()

/** The suggestions and results header, then a skeleton, an empty state or the matching transactions, scrolling together. */
@Composable
private fun ColumnScope.ActivitySearchResults(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    merchantIconMatcher: MerchantIconMatcherPack?,
    search: String,
    memory: ActivitySearchScreenData?,
    selection: ActivitySelectionState,
    resultsListState: LazyListState,
    liveAccounts: List<LiveAccountSummary>,
    compact: Boolean,
    header: @Composable ColumnScope.() -> Unit,
) {
    if (memory == null) {
        ActivityWindowResults(
            state,
            mobileSession,
            navigation,
            merchantIconMatcher,
            search,
            selection,
            resultsListState,
            compact,
            header,
        )
        return
    }
    val index = memory.index
    val evaluation = memory.evaluation
    val isLiveBudget = state.selectedBudgetId.isNotBlank()
    val filters = state.activitySearchFilters
    val registerAccount = filters.singleOrNull()?.takeIf { it.field == ActivitySearchField.ACCOUNT && search.isBlank() }?.value
    val scheduled = rememberRegisterOccurrences(mobileSession, registerAccount)
    val balanceNow =
        registerAccount
            ?.takeIf { state.activitySortOrder == ActivitySortOrder.NEWEST_FIRST }
            ?.let { id -> registerBalanceNow(liveAccounts, id) }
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

internal fun LazyListScope.searchHeaderItem(header: @Composable ColumnScope.() -> Unit) {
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
        remember(sortedResultIndices, searchableRecords, balanceNow) {
            balanceNow?.let { now ->
                val rows = sortedResultIndices.mapNotNull { index -> searchableRecords.getOrNull(index) }
                runningBalances(registerSteps(rows, searchableRecords), now)
            }
        }
    val isLiveBudget = state.selectedBudgetId.isNotBlank()
    ShowFirstResultWithKeyboard(resultsListState, sortedResultIndices.size)
    LazyColumn(
        state = resultsListState,
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(bottom = selection.barInset()),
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
                val transaction =
                    remember(record, state.budgetDisplaySettings, merchantIconMatcher, todayIso, dateLabels) {
                        record.toTransactionItem(state.budgetDisplaySettings, merchantIconMatcher, todayIso, dateLabels)
                    }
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
                    transaction,
                    selection,
                    syncOperations,
                    isLiveBudget,
                    showDateHeader = state.activitySortOrder.groupsByDate && previousDate != record.dateIso,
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
internal fun ActivitySearchResultRow(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    scope: CoroutineScope,
    merchantIconMatcher: MerchantIconMatcherPack?,
    transaction: TransactionItem,
    selection: ActivitySelectionState,
    syncOperations: Map<String, OutboxOperationEntity>,
    isLiveBudget: Boolean,
    showDateHeader: Boolean,
    runningBalance: Long?,
    showDateInRow: Boolean = !state.activitySortOrder.groupsByDate,
) {
    val transactionId = transaction.recordId
    val canEdit = isLiveBudget && !state.readOnlyMode
    TransactionRow(
        transaction,
        state.privacyModeEnabled,
        activityStyle = true,
        selectionMode = selection.selectionMode,
        selected = transactionId != null && transactionId in selection.selectedTransactionIds,
        showDateHeader = showDateHeader,
        showDateInRow = showDateInRow,
        showAccount = true,
        showDivider = true,
        syncStatus = transactionSyncOperation(syncOperations, transaction)?.status,
        onLongClick = transactionId?.takeIf { canEdit }?.let { { selection.startSelecting(it) } },
        selectionMenuActions = activitySelectionMenuActions(selection),
        runningBalance = runningBalance?.let { state.formatCurrency(it) },
        onSwipeDelete =
            if (canEdit && !selection.selectionMode && transactionId != null) {
                {
                    selection.row.deleteOne(transactionId, transaction.reconciled == true) {
                        mobileSession.sessionScope.launch {
                            mobileSession.transactions.deleteTransactionsWithUndo(state.selectedBudgetId, setOf(transactionId))
                        }
                    }
                }
            } else {
                null
            },
        swipeDeleteHeld = transactionId != null && selection.row.holdsSwipe(transactionId),
    ) {
        if (selection.selectionMode && transactionId != null) {
            selection.toggle(transactionId)
        } else {
            openTransaction(state, navigation, transaction, isLive = isLiveBudget)
        }
    }
}
