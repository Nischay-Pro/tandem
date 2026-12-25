@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.activity.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import app.tandemforactual.ui.core.format.named
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.search.ActivitySearchField
import app.tandemforactual.ui.core.search.ActivitySearchFilter
import app.tandemforactual.ui.core.search.ActivitySearchRecord
import app.tandemforactual.ui.feature.activity.SearchSuggestionFacts
import app.tandemforactual.ui.feature.activity.recentActivitySearchMonthFilters
import app.tandemforactual.ui.feature.activity.toSuggestionFacts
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
import kotlinx.coroutines.withContext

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
    activityQuickFilters(searchableRecords.toSuggestionFacts())

internal fun activityQuickFilters(facts: SearchSuggestionFacts): List<ActivitySearchFilter> =
    buildList {
        addAll(recentActivitySearchMonthFilters(facts))
        if (facts.hasCleared) {
            add(ActivitySearchFilter(ActivitySearchField.CLEARED, "", uiText(Res.string.sync_value_cleared)))
            add(ActivitySearchFilter(ActivitySearchField.UNCLEARED, "", uiText(Res.string.sync_value_uncleared)))
        }
        if (facts.hasReconciled) {
            add(ActivitySearchFilter(ActivitySearchField.RECONCILED, "", uiText(Res.string.sync_value_reconciled)))
            add(ActivitySearchFilter(ActivitySearchField.UNRECONCILED, "", uiText(Res.string.activity_search_unreconciled)))
        }
        if (facts.hasApproved) {
            add(ActivitySearchFilter(ActivitySearchField.APPROVED, "", uiText(Res.string.activity_search_approved)))
            add(ActivitySearchFilter(ActivitySearchField.UNAPPROVED, "", uiText(Res.string.activity_search_unapproved)))
        }
        if (facts.hasMatched) {
            add(ActivitySearchFilter(ActivitySearchField.MATCHED, "", uiText(Res.string.accounts_import_action_matched)))
            add(ActivitySearchFilter(ActivitySearchField.UNMATCHED, "", uiText(Res.string.activity_search_unmatched)))
        }
        if (facts.hasReceipt) {
            add(ActivitySearchFilter(ActivitySearchField.HAS_RECEIPT, "", uiText(Res.string.activity_search_has_receipt)))
            add(ActivitySearchFilter(ActivitySearchField.NO_RECEIPT, "", uiText(Res.string.activity_search_no_receipt)))
        }
        if (facts.hasTransfer) {
            add(ActivitySearchFilter(ActivitySearchField.TRANSFER, "", uiText(Res.string.transactions_type_transfer)))
        }
        facts.tags
            .asSequence()
            .distinct()
            .sortedBy(String::lowercase)
            .take(MAX_QUICK_TAG_FILTERS)
            .forEach { tag -> add(ActivitySearchFilter(ActivitySearchField.TAG, tag, uiText(Res.string.activity_search_tag, named(tag)))) }
    }

private const val MAX_QUICK_TAG_FILTERS = 4
