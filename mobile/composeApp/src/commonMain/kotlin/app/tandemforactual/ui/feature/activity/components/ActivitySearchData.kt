@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.activity.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.format.loadMissingNames
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.search.ActivitySearchField
import app.tandemforactual.ui.core.search.ActivitySearchFilter
import app.tandemforactual.ui.core.search.ActivitySearchRecord
import app.tandemforactual.ui.core.search.ActivitySortOrder
import app.tandemforactual.ui.core.search.matchesActivitySearch
import app.tandemforactual.ui.core.search.prepareActivitySearch
import app.tandemforactual.ui.core.search.withReceipts
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.observeActivitySearchRecords
import app.tandemforactual.ui.core.state.ActivitySearchCache
import app.tandemforactual.ui.core.state.ActivitySearchResultCache
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.CountingRecordSet
import app.tandemforactual.ui.core.state.offBudgetAccountIds
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.ui.LocalReceiptPhotoKeys
import app.tandemforactual.ui.feature.activity.activityCategoryGroups
import app.tandemforactual.ui.feature.activity.activitySearchSuggestions
import app.tandemforactual.ui.feature.activity.buildSearchActivityRecords
import app.tandemforactual.ui.feature.activity.initialSortedMatches
import app.tandemforactual.ui.feature.activity.needsCategoryIds
import app.tandemforactual.ui.feature.activity.recentActivitySearchMonthFilters
import app.tandemforactual.ui.feature.activity.sortActivitySearchIndices
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_import_action_matched
import app.tandemforactual.ui.generated.resources.activity_search_approved
import app.tandemforactual.ui.generated.resources.activity_search_has_receipt
import app.tandemforactual.ui.generated.resources.activity_search_no_receipt
import app.tandemforactual.ui.generated.resources.activity_search_tag
import app.tandemforactual.ui.generated.resources.activity_search_unapproved
import app.tandemforactual.ui.generated.resources.activity_search_unmatched
import app.tandemforactual.ui.generated.resources.activity_search_unreconciled
import app.tandemforactual.ui.generated.resources.sync_value_cleared
import app.tandemforactual.ui.generated.resources.sync_value_reconciled
import app.tandemforactual.ui.generated.resources.sync_value_uncleared
import app.tandemforactual.ui.generated.resources.transactions_type_transfer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** The budget's transactions indexed for search, and whether that index is still being built. */
internal class ActivitySearchIndexState(
    cachedSearch: ActivitySearchCache?,
    isLiveBudget: Boolean,
) {
    var searchableRecords by mutableStateOf(cachedSearch?.searchableRecords ?: emptyList())
    var loadedSearchBudgetId by mutableStateOf(cachedSearch?.budgetId ?: "")
    var isBuildingSearchRecords by mutableStateOf(isLiveBudget && cachedSearch == null)

    fun clear() {
        searchableRecords = emptyList()
        loadedSearchBudgetId = ""
        isBuildingSearchRecords = false
    }

    suspend fun refresh(
        state: AppState,
        mobileSession: TandemMobileSession,
    ) {
        val records = mobileSession.activitySearchRecords
        val accountRecords = mobileSession.accountRecords
        val payeeRecords = mobileSession.payeeRecords
        val categoryRecords = mobileSession.categoryRecords
        val groupRecords = mobileSession.categoryGroupRecords
        val displaySettings = mobileSession.budgetDisplaySettings
        val currentCache = state.activitySearchCache
        if (
            currentCache?.matches(
                state.selectedBudgetId,
                records,
                accountRecords,
                payeeRecords,
                categoryRecords,
                groupRecords,
                displaySettings,
            ) == true
        ) {
            searchableRecords = currentCache.searchableRecords
            loadedSearchBudgetId = state.selectedBudgetId
            isBuildingSearchRecords = false
        } else {
            isBuildingSearchRecords = true
            val indexed = indexRecords(records, accountRecords, payeeRecords, categoryRecords, groupRecords)
            state.activitySearchCache =
                ActivitySearchCache(
                    state.selectedBudgetId,
                    records,
                    accountRecords,
                    payeeRecords,
                    categoryRecords,
                    groupRecords,
                    displaySettings,
                    indexed,
                )
            searchableRecords = indexed
            loadedSearchBudgetId = state.selectedBudgetId
            isBuildingSearchRecords = false
        }
    }
}

private suspend fun indexRecords(
    records: List<SearchableBudgetTransaction>,
    accountRecords: List<BudgetRecordEntity>,
    payeeRecords: List<BudgetRecordEntity>,
    categoryRecords: List<BudgetRecordEntity>,
    groupRecords: List<BudgetRecordEntity>,
): List<ActivitySearchRecord> {
    val missing = loadMissingNames()
    return withContext(Dispatchers.Default) {
        buildSearchActivityRecords(
            records = records,
            accounts = namesById(accountRecords),
            payees = namesById(payeeRecords),
            categories = namesById(categoryRecords),
            categoryGroups = activityCategoryGroups(categoryRecords, groupRecords),
            missing = missing,
            needsCategory = needsCategoryIds(records, CountingRecordSet(categoryRecords, groupRecords, payeeRecords, accountRecords)),
            offBudgetAccounts = offBudgetAccountIds(accountRecords),
        )
    }
}

private fun namesById(records: List<BudgetRecordEntity>): Map<String, String> =
    records
        .mapNotNull { record ->
            record.recordName()?.let { record.recordId to it }
        }.toMap()

/** Observes the budget's transactions and keeps them indexed for search, reusing the cached index when it still matches. */
@Composable
internal fun rememberActivitySearchIndex(
    state: AppState,
    mobileSession: TandemMobileSession,
    isLiveBudget: Boolean,
    cachedSearch: ActivitySearchCache?,
): ActivitySearchIndexState {
    LaunchedEffect(state.selectedBudgetId, mobileSession, mobileSession.databaseGeneration) {
        if (isLiveBudget) mobileSession.observeActivitySearchRecords(state.selectedBudgetId)
    }
    val index = remember(state.selectedBudgetId) { ActivitySearchIndexState(cachedSearch, isLiveBudget) }
    LaunchedEffect(
        state.selectedBudgetId,
        mobileSession.activitySearchRecordsBudgetId,
        mobileSession.activitySearchRecords,
        mobileSession.accountRecords,
        mobileSession.payeeRecords,
        mobileSession.categoryRecords,
        mobileSession.categoryGroupRecords,
        mobileSession.budgetDisplaySettings,
    ) {
        if (!isLiveBudget) {
            index.clear()
        } else if (mobileSession.activitySearchRecordsBudgetId != state.selectedBudgetId) {
            index.clear()
        } else {
            index.refresh(state, mobileSession)
        }
    }
    return index
}

/** The index with each record marked by whether it has a receipt photo, keeping [previous] when the marks match it. */
@Composable
internal fun rememberReceiptMarkedRecords(
    records: List<ActivitySearchRecord>,
    previous: List<ActivitySearchRecord>?,
): List<ActivitySearchRecord> {
    val receiptKeys = LocalReceiptPhotoKeys.current
    return remember(records, receiptKeys) { receiptMarkedRecords(records, receiptKeys, previous) }
}

internal fun receiptMarkedRecords(
    records: List<ActivitySearchRecord>,
    receiptKeys: Set<String>,
    previous: List<ActivitySearchRecord>?,
): List<ActivitySearchRecord> {
    if (records.none { (it.recordId?.let(receiptKeys::contains) == true) != it.hasReceipt }) return records
    val marked = records.withReceipts(receiptKeys)
    return previous?.takeIf { it == marked } ?: marked
}

private var lastQuickFilters: Pair<List<ActivitySearchRecord>, List<ActivitySearchFilter>>? = null

/** Month, status, transfer and tag filters offered before anything is typed, worked out off the main thread. */
@Composable
internal fun rememberActivityQuickFilters(searchableRecords: List<ActivitySearchRecord>): List<ActivitySearchFilter> {
    fun cached() = lastQuickFilters?.takeIf { it.first === searchableRecords }?.second
    val filters by produceState(cached() ?: emptyList(), searchableRecords) {
        value = cached() ?: withContext(Dispatchers.Default) { activityQuickFilters(searchableRecords) }
        lastQuickFilters = searchableRecords to value
    }
    return filters
}

internal fun activityQuickFilters(searchableRecords: List<ActivitySearchRecord>): List<ActivitySearchFilter> =
    buildList {
        addAll(recentActivitySearchMonthFilters(searchableRecords))
        if (searchableRecords.any { it.cleared != null }) {
            add(ActivitySearchFilter(ActivitySearchField.CLEARED, "", uiText(Res.string.sync_value_cleared)))
            add(ActivitySearchFilter(ActivitySearchField.UNCLEARED, "", uiText(Res.string.sync_value_uncleared)))
        }
        if (searchableRecords.any { it.reconciled != null }) {
            add(ActivitySearchFilter(ActivitySearchField.RECONCILED, "", uiText(Res.string.sync_value_reconciled)))
            add(ActivitySearchFilter(ActivitySearchField.UNRECONCILED, "", uiText(Res.string.activity_search_unreconciled)))
        }
        if (searchableRecords.any { it.approved != null }) {
            add(ActivitySearchFilter(ActivitySearchField.APPROVED, "", uiText(Res.string.activity_search_approved)))
            add(ActivitySearchFilter(ActivitySearchField.UNAPPROVED, "", uiText(Res.string.activity_search_unapproved)))
        }
        if (searchableRecords.any { it.matched != null }) {
            add(ActivitySearchFilter(ActivitySearchField.MATCHED, "", uiText(Res.string.accounts_import_action_matched)))
            add(ActivitySearchFilter(ActivitySearchField.UNMATCHED, "", uiText(Res.string.activity_search_unmatched)))
        }
        if (searchableRecords.any { it.hasReceipt }) {
            add(ActivitySearchFilter(ActivitySearchField.HAS_RECEIPT, "", uiText(Res.string.activity_search_has_receipt)))
            add(ActivitySearchFilter(ActivitySearchField.NO_RECEIPT, "", uiText(Res.string.activity_search_no_receipt)))
        }
        if (searchableRecords.any { it.transfer }) {
            add(ActivitySearchFilter(ActivitySearchField.TRANSFER, "", uiText(Res.string.transactions_type_transfer)))
        }
        searchableRecords
            .asSequence()
            .flatMap { it.tagNames.asSequence() }
            .distinct()
            .sortedBy(String::lowercase)
            .take(MAX_QUICK_TAG_FILTERS)
            .forEach { tag -> add(ActivitySearchFilter(ActivitySearchField.TAG, tag, uiText(Res.string.activity_search_tag, tag))) }
    }

/** Result indices in [order], together with the record list they point into. */
internal class ActivitySearchMatches(
    val records: List<ActivitySearchRecord>,
    val indices: List<Int>,
    val order: ActivitySortOrder = ActivitySortOrder.NEWEST_FIRST,
)

/** The matching result indices, in list order and in the chosen sort, plus refinement suggestions. */
internal class ActivitySearchEvaluationState(
    cachedEvaluation: ActivitySearchResultCache?,
    sortOrder: ActivitySortOrder,
) {
    var suggestions by mutableStateOf(cachedEvaluation?.suggestions ?: emptyList())
    var matches by mutableStateOf(
        ActivitySearchMatches(cachedEvaluation?.sourceRecords ?: emptyList(), cachedEvaluation?.indices ?: emptyList()),
    )
    val resultIndices: List<Int> get() = matches.indices
    var isEvaluatingSearch by mutableStateOf(cachedEvaluation == null)
    var sortedMatches by mutableStateOf(initialSortedMatches(cachedEvaluation, matches, sortOrder))

    suspend fun evaluate(
        state: AppState,
        search: String,
        filters: List<ActivitySearchFilter>,
        searchableRecords: List<ActivitySearchRecord>,
        quickFilters: List<ActivitySearchFilter>,
    ) {
        val currentEvaluation = state.activitySearchResultCache
        if (currentEvaluation != null &&
            currentEvaluation.isFor(state.selectedBudgetId, search, filters, searchableRecords, quickFilters)
        ) {
            matches = ActivitySearchMatches(currentEvaluation.sourceRecords, currentEvaluation.indices)
            suggestions = currentEvaluation.suggestions
            isEvaluatingSearch = false
            return
        }
        isEvaluatingSearch = true
        if (search.isNotBlank()) delay(SEARCH_TYPING_DEBOUNCE_MILLIS)
        val displaySettings = state.budgetDisplaySettings
        val evaluation =
            withContext(Dispatchers.Default) {
                val preparedSearch = prepareActivitySearch(search, filters, displaySettings?.currencyCode, displaySettings?.numberFormat)
                val matchedIndices =
                    if (search.isBlank() && filters.isEmpty()) {
                        searchableRecords.indices.toList()
                    } else {
                        searchableRecords.mapIndexedNotNull { index, record ->
                            index.takeIf { matchesActivitySearch(record, preparedSearch) }
                        }
                    }
                val refinements =
                    if (search.isBlank()) {
                        quickFilters
                    } else {
                        activitySearchSuggestions(search, searchableRecords, displaySettings?.currencyCode, displaySettings?.numberFormat) {
                            formatCurrency(it, displaySettings)
                        }
                    }
                matchedIndices to refinements
            }
        state.activitySearchResultCache =
            ActivitySearchResultCache(
                state.selectedBudgetId,
                search,
                filters,
                searchableRecords,
                evaluation.first,
                evaluation.second,
            )
        matches = ActivitySearchMatches(searchableRecords, evaluation.first)
        suggestions = evaluation.second
        isEvaluatingSearch = false
    }
}

/** Runs the search over the index whenever the query, filters or index change, then sorts the results. */
@Composable
internal fun rememberActivitySearchEvaluation(
    state: AppState,
    search: String,
    filters: List<ActivitySearchFilter>,
    searchableRecords: List<ActivitySearchRecord>,
    quickFilters: List<ActivitySearchFilter>,
    cachedEvaluation: ActivitySearchResultCache?,
): ActivitySearchEvaluationState {
    val evaluation = remember(state.selectedBudgetId) { ActivitySearchEvaluationState(cachedEvaluation, state.activitySortOrder) }
    LaunchedEffect(state.selectedBudgetId, search, filters, searchableRecords, quickFilters, state.budgetDisplaySettings) {
        evaluation.evaluate(state, search, filters, searchableRecords, quickFilters)
    }
    val selectedSortOrder = state.activitySortOrder
    val matches = evaluation.matches
    LaunchedEffect(matches, selectedSortOrder) {
        if (selectedSortOrder == ActivitySortOrder.NEWEST_FIRST) {
            evaluation.sortedMatches = matches
        } else {
            val sorted = withContext(Dispatchers.Default) { sortActivitySearchIndices(matches.indices, matches.records, selectedSortOrder) }
            evaluation.sortedMatches = ActivitySearchMatches(matches.records, sorted, selectedSortOrder)
            state.activitySearchResultCache?.takeIf { it.indices === matches.indices }?.let { cache ->
                state.activitySearchResultCache = cache.copy(sortedIndices = selectedSortOrder to sorted)
            }
        }
    }
    return evaluation
}

/** Reports the selected results' total to the shell while selecting, and clears it on leaving. */
@Composable
internal fun ActivitySearchSelectionTotalEffect(
    budgetId: String,
    isLiveBudget: Boolean,
    selection: ActivitySelectionState,
    searchableRecords: List<ActivitySearchRecord>,
    onActivitySelectionTotalChanged: (Long?) -> Unit,
) {
    val selectedTotalMinor =
        remember(searchableRecords, selection.selectedTransactionIds) {
            searchableRecords
                .asSequence()
                .filter { it.recordId in selection.selectedTransactionIds }
                .sumOf(ActivitySearchRecord::amountMinorUnits)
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

private fun ActivitySearchResultCache.isFor(
    budgetId: String,
    search: String,
    filters: List<ActivitySearchFilter>,
    searchableRecords: List<ActivitySearchRecord>,
    quickFilters: List<ActivitySearchFilter>,
): Boolean {
    val sameSearch = this.budgetId == budgetId && query == search && this.filters == filters
    return sameSearch && sourceRecords === searchableRecords && (search.isNotBlank() || suggestions == quickFilters)
}

private const val MAX_QUICK_TAG_FILTERS = 4

private const val SEARCH_TYPING_DEBOUNCE_MILLIS = 150L
