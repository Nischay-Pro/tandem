@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.activity.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import app.tandemforactual.data.store.ActivitySearchSpec
import app.tandemforactual.ui.core.ACTIVITY_SEARCH_RECOUNT_QUIET_MS
import app.tandemforactual.ui.core.ACTIVITY_SEARCH_REFRESH_DELAY_MS
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.format.missingNames
import app.tandemforactual.ui.core.search.ActivitySearchFallbacks
import app.tandemforactual.ui.core.search.ActivitySearchField
import app.tandemforactual.ui.core.search.ActivitySearchFilter
import app.tandemforactual.ui.core.search.ActivitySearchGroup
import app.tandemforactual.ui.core.search.ActivitySearchNames
import app.tandemforactual.ui.core.search.PreparedActivitySearch
import app.tandemforactual.ui.core.search.activitySearchOrder
import app.tandemforactual.ui.core.search.activitySearchSpec
import app.tandemforactual.ui.core.search.prepareActivitySearch
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.pendingCategoryTransfersFor
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.CountingRecordSet
import app.tandemforactual.ui.core.state.forSearch
import app.tandemforactual.ui.core.state.offBudgetAccountIds
import app.tandemforactual.ui.core.state.transactionCategoryName
import app.tandemforactual.ui.core.ui.LocalReceiptPhotoKeys
import app.tandemforactual.ui.feature.activity.SearchSuggestionFacts
import app.tandemforactual.ui.feature.activity.activityCategoryGroups
import app.tandemforactual.ui.feature.activity.activitySearchSuggestions
import app.tandemforactual.ui.feature.activity.toSuggestionFacts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Whether the database answers [prepared] exactly as the in-memory search does: all but a single account's register. */
internal fun windowSearchExact(prepared: PreparedActivitySearch): Boolean =
    prepared.normalizedQuery.isNotEmpty() || prepared.filters
        .singleOrNull()
        ?.filter
        ?.field != ActivitySearchField.ACCOUNT

@Composable
private fun rememberWindowedNames(
    state: AppState,
    mobileSession: TandemMobileSession,
): ActivitySearchNames {
    val remap = mobileSession.budgetQueue.pendingCategoryTransfersFor(state.selectedBudgetId, mobileSession.categoryRecords)
    return rememberSearchNames(mobileSession, remap, LocalReceiptPhotoKeys.current)
}

/**
 * What the suggestions and quick filters read, from the database while the search is windowed, so no list of every
 * transaction is held. Read again once changes to the budget have been quiet for a while.
 */
@Composable
private fun rememberWindowedFacts(
    state: AppState,
    mobileSession: TandemMobileSession,
    enabled: Boolean,
): SearchSuggestionFacts? {
    val names = rememberWindowedNames(state, mobileSession)
    val budgetId = state.selectedBudgetId
    val changes = mobileSession.activity.window.changes
    val facts by produceState<SearchSuggestionFacts?>(null, enabled, budgetId, names, changes) {
        if (!enabled) {
            value = null
            return@produceState
        }
        if (value != null) delay(ACTIVITY_SEARCH_RECOUNT_QUIET_MS)
        val window = mobileSession.activity.searchWindow
        window.readFacts(budgetId, names.transferPayees, names.offBudgetAccounts, names.receiptRecordIds)?.let { read ->
            value = withContext(Dispatchers.Default) { read.toSuggestionFacts(names) }
        }
    }
    return facts
}

/** The quick filters, and the suggestions for [search], from [facts]. */
@Composable
internal fun rememberWindowedRefinements(
    state: AppState,
    mobileSession: TandemMobileSession,
    enabled: Boolean,
    search: String,
): Pair<List<ActivitySearchFilter>, List<ActivitySearchFilter>> {
    val facts = rememberWindowedFacts(state, mobileSession, enabled)
    val settings = state.budgetDisplaySettings
    val quick = remember(facts) { facts?.let { activityQuickFilters(it) }.orEmpty() }
    val suggestions by produceState(emptyList<ActivitySearchFilter>(), facts, search, settings) {
        value =
            if (facts == null || search.isBlank()) {
                emptyList()
            } else {
                delay(SUGGESTION_DEBOUNCE_MS)
                withContext(Dispatchers.Default) {
                    activitySearchSuggestions(
                        search,
                        facts,
                        settings?.currencyCode,
                        settings?.numberFormat,
                    ) { formatCurrency(it, settings) }
                }
            }
    }
    return quick to suggestions
}

private const val SUGGESTION_DEBOUNCE_MS = 150L

@Composable
private fun rememberSearchNames(
    mobileSession: TandemMobileSession,
    remap: Map<String, String>,
    receiptKeys: Set<String>,
): ActivitySearchNames {
    val missing = missingNames()
    val countingOptions = mobileSession.planning.countingOptions.forSearch()
    return remember(
        mobileSession.accountRecords,
        mobileSession.payeeRecords,
        mobileSession.categoryRecords,
        mobileSession.categoryGroupRecords,
        missing,
        remap,
        receiptKeys,
        countingOptions,
    ) {
        val groups = activityCategoryGroups(mobileSession.categoryRecords, mobileSession.categoryGroupRecords)
        val uncategorized = transactionCategoryName(null, null, emptyMap(), emptySet(), "")
        ActivitySearchNames(
            namesById(mobileSession.payeeRecords),
            namesById(mobileSession.accountRecords),
            namesById(mobileSession.categoryRecords),
            groups.mapValues { ActivitySearchGroup(it.value.groupId, it.value.groupName) },
            ActivitySearchFallbacks(
                missing.payee,
                missing.deletedPayee,
                missing.account,
                missing.deletedAccount,
                uncategorized,
                missing.deletedCategory,
            ),
            offBudgetAccountIds(mobileSession.accountRecords),
            transferPayeeIds(mobileSession.payeeRecords),
            remap,
            receiptRecordIds = receiptKeys,
            countingSources =
                CountingRecordSet(
                    mobileSession.categoryRecords,
                    mobileSession.categoryGroupRecords,
                    mobileSession.payeeRecords,
                    mobileSession.accountRecords,
                ).sources(),
            countingOptions = countingOptions,
        )
    }
}

/** The search the database answers when it can do so exactly, started over the budget whenever it changes, else null. */
@Composable
internal fun rememberWindowedSearch(
    state: AppState,
    mobileSession: TandemMobileSession,
    search: String,
    filters: List<ActivitySearchFilter>,
): ActivitySearchSpec? {
    val budgetId = state.selectedBudgetId
    val settings = state.budgetDisplaySettings
    val order = state.activitySortOrder
    val names = rememberWindowedNames(state, mobileSession)
    val spec =
        remember(budgetId, search, filters, settings?.currencyCode, settings?.numberFormat, names, order) {
            val prepared = prepareActivitySearch(search, filters, settings?.currencyCode, settings?.numberFormat)
            activitySearchSpec(prepared, names).takeIf { budgetId.isNotBlank() && windowSearchExact(prepared) }
        }
    val searchWindow = mobileSession.activity.searchWindow
    val searchOrder = remember(order, names.payees, names.fallbacks) { activitySearchOrder(order, names) }
    LaunchedEffect(budgetId, spec, searchOrder) {
        if (spec != null) searchWindow.search(budgetId, spec, searchOrder) else searchWindow.cancel()
    }
    LaunchedEffect(mobileSession.activity.window.changes) {
        if (spec != null) {
            delay(ACTIVITY_SEARCH_REFRESH_DELAY_MS)
            searchWindow.refresh(budgetId)
        }
    }
    return spec
}
