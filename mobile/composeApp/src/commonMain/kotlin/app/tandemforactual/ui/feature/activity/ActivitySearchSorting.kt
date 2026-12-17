package app.tandemforactual.ui.feature.activity

import app.tandemforactual.ui.core.format.formatMonth
import app.tandemforactual.ui.core.format.monthIdOf
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.search.ActivitySearchField
import app.tandemforactual.ui.core.search.ActivitySearchFilter
import app.tandemforactual.ui.core.search.ActivitySearchRecord
import app.tandemforactual.ui.core.search.ActivitySortOrder
import app.tandemforactual.ui.core.search.daysInSearchMonth
import app.tandemforactual.ui.core.search.isActivitySearchMonthId
import app.tandemforactual.ui.core.state.ActivitySearchResultCache
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.feature.activity.components.ActivitySearchMatches
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_search_date
import kotlin.math.abs

internal fun recentActivitySearchMonthFilters(records: List<ActivitySearchRecord>): List<ActivitySearchFilter> =
    records
        .asSequence()
        .map { monthIdOf(it.dateIso) }
        .filter(::isActivitySearchMonthId)
        .distinct()
        .sortedDescending()
        .take(RECENT_MONTH_FILTERS)
        .map { monthId ->
            val year = monthId.substringBefore('-').toInt()
            val month = monthId.substringAfter('-').toInt()
            ActivitySearchFilter(ActivitySearchField.DATE_MONTH, monthId, uiText(Res.string.activity_search_date, formatMonth(year, month)))
        }.toList()

internal fun toggleActivitySearchFilter(
    filters: List<ActivitySearchFilter>,
    selected: ActivitySearchFilter,
): List<ActivitySearchFilter> {
    val existing = filters.firstOrNull { it.field == selected.field && it.value == selected.value }
    if (existing != null) return filters - existing
    if (selected.field == ActivitySearchField.DATE_MONTH) {
        val equivalentActiveDateFilters = filters.filter { activityDateFilterCoversMonth(it, selected.value) }
        if (equivalentActiveDateFilters.isNotEmpty()) return filters - equivalentActiveDateFilters.toSet()
    }

    val retained =
        if (
            selected.field in
            setOf(
                ActivitySearchField.DATE_MONTH,
                ActivitySearchField.DATE_ON,
                ActivitySearchField.DATE_RANGE,
                ActivitySearchField.DATE_MONTH_OF_YEAR,
                ActivitySearchField.DATE_MONTH_DAY,
            )
        ) {
            filters.filterNot {
                it.field in
                    setOf(
                        ActivitySearchField.DATE_MONTH,
                        ActivitySearchField.DATE_ON,
                        ActivitySearchField.DATE_RANGE,
                        ActivitySearchField.DATE_MONTH_OF_YEAR,
                        ActivitySearchField.DATE_MONTH_DAY,
                    )
            }
        } else {
            filters
        }
    return retained + selected
}

internal fun isActivitySearchFilterActive(
    filters: List<ActivitySearchFilter>,
    quickFilter: ActivitySearchFilter,
): Boolean {
    if (filters.any { it.field == quickFilter.field && it.value == quickFilter.value }) return true
    return quickFilter.field == ActivitySearchField.DATE_MONTH &&
        filters.any { activityDateFilterCoversMonth(it, quickFilter.value) }
}

internal fun sortActivitySearchIndices(
    indices: List<Int>,
    records: List<ActivitySearchRecord>,
    order: ActivitySortOrder,
): List<Int> =
    sortedForActivity(
        indices.filter { it in records.indices },
        order,
        { records[it].dateIso },
        { records[it].amountMinorUnits },
        { records[it].payee },
    )

internal fun sortActivityTransactions(
    transactions: List<TransactionItem>,
    order: ActivitySortOrder,
): List<TransactionItem> =
    if (order == ActivitySortOrder.NEWEST_FIRST) {
        transactions
    } else {
        sortedForActivity(transactions, order, TransactionItem::dateIso, TransactionItem::amountMinorUnits, TransactionItem::payee)
    }

/**
 * [items] in the chosen order, given newest first as Actual lists them. Oldest first is that list backwards, so a day's
 * transactions read in the order they were added; the other orders keep newest first among equals.
 */
private fun <T> sortedForActivity(
    items: List<T>,
    order: ActivitySortOrder,
    date: (T) -> String,
    amount: (T) -> Long,
    payee: (T) -> String,
): List<T> {
    val primary: Comparator<T> =
        when (order) {
            ActivitySortOrder.NEWEST_FIRST -> compareByDescending(date)
            ActivitySortOrder.OLDEST_FIRST -> compareBy(date)
            ActivitySortOrder.AMOUNT_HIGH_TO_LOW -> compareByDescending { abs(amount(it)) }
            ActivitySortOrder.AMOUNT_LOW_TO_HIGH -> compareBy { abs(amount(it)) }
            ActivitySortOrder.PAYEE_A_TO_Z -> Comparator { first, second -> payee(first).compareTo(payee(second), ignoreCase = true) }
        }
    val source = if (order == ActivitySortOrder.OLDEST_FIRST) items.asReversed() else items
    return source.sortedWith(primary.thenByDescending(date))
}

/**
 * The results to show before the chosen sort finishes: never the unsorted list in another order, because the results
 * list keeps its place by row and would jump to wherever the row it was showing ends up.
 */
internal fun initialSortedMatches(
    cachedEvaluation: ActivitySearchResultCache?,
    matches: ActivitySearchMatches,
    sortOrder: ActivitySortOrder,
): ActivitySearchMatches {
    val cachedSort = cachedEvaluation?.sortedIndices?.takeIf { it.first == sortOrder }?.second
    return when {
        sortOrder == ActivitySortOrder.NEWEST_FIRST -> matches
        cachedSort != null -> ActivitySearchMatches(matches.records, cachedSort, sortOrder)
        else -> ActivitySearchMatches(matches.records, emptyList(), sortOrder)
    }
}

/** Activity rows and the order they are in. */
internal class SortedActivityRows(
    val rows: List<TransactionItem>,
    val order: ActivitySortOrder,
)

/** The rows in [order] when no sort has to run first: newest first is the list as loaded, other orders need [cached]. */
internal fun readySortedActivityRows(
    transactions: List<TransactionItem>,
    cached: List<TransactionItem>?,
    order: ActivitySortOrder,
): SortedActivityRows? =
    when {
        order == ActivitySortOrder.NEWEST_FIRST -> SortedActivityRows(transactions, order)
        cached != null -> SortedActivityRows(cached, order)
        else -> null
    }

internal class ActivityTransactionSortCache {
    private var budgetId: String? = null
    private var source: List<TransactionItem>? = null
    private val byOrder = mutableMapOf<ActivitySortOrder, List<TransactionItem>>()

    fun get(
        budgetId: String,
        source: List<TransactionItem>,
        order: ActivitySortOrder,
    ): List<TransactionItem>? {
        resetFor(budgetId, source)
        return byOrder[order]
    }

    fun put(
        budgetId: String,
        source: List<TransactionItem>,
        order: ActivitySortOrder,
        sorted: List<TransactionItem>,
    ) {
        resetFor(budgetId, source)
        byOrder[order] = sorted
    }

    private fun resetFor(
        budgetId: String,
        source: List<TransactionItem>,
    ) {
        if (this.budgetId != budgetId || this.source !== source) {
            this.budgetId = budgetId
            this.source = source
            byOrder.clear()
        }
    }
}

private fun activityDateFilterCoversMonth(
    filter: ActivitySearchFilter,
    monthId: String,
): Boolean {
    if (!isActivitySearchMonthId(monthId)) return false

    val year = monthId.substringBefore('-').toIntOrNull() ?: return false
    val month = monthId.substringAfter('-').toIntOrNull() ?: return false
    val first = "$monthId-01"
    val last = "$monthId-${daysInSearchMonth(year, month).toString().padStart(2, '0')}"
    return when (filter.field) {
        ActivitySearchField.DATE_MONTH_OF_YEAR -> {
            filter.value.toIntOrNull() == month
        }

        ActivitySearchField.DATE_RANGE -> {
            val range = filter.value.split("..", limit = 2)
            range.size == 2 && range[0] <= first && range[1] >= last
        }

        else -> {
            false
        }
    }
}

private const val RECENT_MONTH_FILTERS = 3
