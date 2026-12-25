package app.tandemforactual.ui.core.search

import app.tandemforactual.data.actual.normalisedText
import app.tandemforactual.data.counting.CountingOptions
import app.tandemforactual.data.counting.CountingSources
import app.tandemforactual.data.counting.FlowKind
import app.tandemforactual.data.store.ActivityCountedRule
import app.tandemforactual.data.store.ActivitySearchClause
import app.tandemforactual.data.store.ActivitySearchDates
import app.tandemforactual.data.store.ActivitySearchLabels
import app.tandemforactual.data.store.ActivitySearchSpec
import app.tandemforactual.data.store.ActivitySearchText
import app.tandemforactual.data.store.ActivitySplits

/**
 * The names a search is matched against, as the rows show them, so the database only has to compare ids: [payees],
 * [accounts] and [categories] by id (an id the budget no longer holds under its "deleted" name), what a row without one
 * shows, each category's group, and the transactions with a receipt, with what counting needs to tell income and spending.
 */
internal class ActivitySearchNames(
    val payees: Map<String, String>,
    val accounts: Map<String, String>,
    val categories: Map<String, String>,
    val categoryGroups: Map<String, ActivitySearchGroup>,
    val fallbacks: ActivitySearchFallbacks,
    val offBudgetAccounts: Set<String> = emptySet(),
    val transferPayees: Set<String> = emptySet(),
    val categoryRemap: Map<String, String> = emptyMap(),
    val receiptRecordIds: Set<String> = emptySet(),
    val countingSources: CountingSources? = null,
    val countingOptions: CountingOptions = CountingOptions(),
)

/** What a row shows for a payee, account or category it has none of, or that the budget no longer holds. */
internal class ActivitySearchFallbacks(
    val noPayee: String,
    val deletedPayee: String,
    val noAccount: String,
    val deletedAccount: String,
    val uncategorized: String,
    val deletedCategory: String,
)

/** A category's group, by its id and name. */
internal class ActivitySearchGroup(
    val id: String?,
    val name: String,
)

/** [prepared] as the database answers it, matching the same rows [matchesActivitySearch] does. */
internal fun activitySearchSpec(
    prepared: PreparedActivitySearch,
    names: ActivitySearchNames,
): ActivitySearchSpec =
    ActivitySearchSpec(
        text = prepared.normalizedQuery.takeIf { it.isNotEmpty() }?.let { queryText(it, prepared, names) },
        dates = prepared.queryDate?.let { ActivitySearchDates(it.startInclusive, it.endInclusive, it.monthOfYear, it.monthDay) },
        explicitDate = prepared.hasExplicitDatePrefix,
        tag = prepared.queryTag,
        clauses = prepared.filters.filter { it.filter.field !in KIND_FIELDS }.map { filterClause(it, names) },
        impossible = prepared.hasExplicitDatePrefix && prepared.queryDate == null,
        labels =
            ActivitySearchLabels(
                names.payees.keys,
                names.accounts.keys,
                names.categories.keys,
                names.offBudgetAccounts,
                names.transferPayees,
                names.categoryRemap,
            ),
        splits = ActivitySplits.PARENTS_TOO,
        partsOnly = prepared.filters.any { it.filter.field in PART_FIELDS },
        counted = countedRule(prepared, names),
    )

private val KIND_FIELDS =
    mapOf(
        ActivitySearchField.INCOME to setOf(FlowKind.INCOME, FlowKind.UNCATEGORIZED_IN),
        ActivitySearchField.SPENDING to setOf(FlowKind.SPENDING),
    )

private fun countedRule(
    prepared: PreparedActivitySearch,
    names: ActivitySearchNames,
): ActivityCountedRule? {
    val sources = names.countingSources ?: return null
    val kinds = prepared.filters.mapNotNull { KIND_FIELDS[it.filter.field] }.reduceOrNull { first, second -> first intersect second }
    val uncategorized =
        prepared.filters.any {
            it.filter.field == ActivitySearchField.CATEGORY &&
                it.filter.value.equals(names.fallbacks.uncategorized, true)
        }
    return ActivityCountedRule(sources, names.countingOptions, kinds, uncategorized).takeIf { kinds != null || uncategorized }
}

private fun queryText(
    needle: String,
    prepared: PreparedActivitySearch,
    names: ActivitySearchNames,
): ActivitySearchText = text(needle, prepared.queryAmount, prepared.queryDatePrefixes, names)

private fun text(
    needle: String,
    amount: Long?,
    datePrefixes: List<String>,
    names: ActivitySearchNames,
): ActivitySearchText =
    ActivitySearchText(
        needle = needle,
        amount = amount,
        datePrefixes = datePrefixes,
        payeeIds = names.payees.idsHolding(needle),
        payeeNone = holds(names.fallbacks.noPayee, needle),
        payeeDeleted = holds(names.fallbacks.deletedPayee, needle),
        accountIds = names.accounts.idsHolding(needle),
        accountNone = holds(names.fallbacks.noAccount, needle),
        accountDeleted = holds(names.fallbacks.deletedAccount, needle),
        categoryIds = names.categories.idsHolding(needle),
        categoryNone = holds(names.fallbacks.uncategorized, needle),
        categoryDeleted = holds(names.fallbacks.deletedCategory, needle),
    )

private fun holds(
    label: String,
    needle: String,
): Boolean = normalisedText(label).contains(needle)

internal fun Map<String, String>.idsHolding(needle: String): Set<String> = filterValues { normalisedText(it).contains(needle) }.keys

internal fun Map<String, String>.idsNamed(value: String): Set<String> = filterValues { it.equals(value, ignoreCase = true) }.keys + value

internal fun anyText(
    filter: PreparedActivitySearchFilter,
    names: ActivitySearchNames,
): ActivitySearchClause = ActivitySearchClause.Text(text(filter.normalizedText, filter.textAmount, filter.textDatePrefixes, names))

internal fun payeeContains(
    filter: PreparedActivitySearchFilter,
    names: ActivitySearchNames,
): ActivitySearchClause =
    ActivitySearchClause.PayeeContains(
        filter.normalizedText,
        names.payees.idsHolding(filter.normalizedText) + filter.filter.value,
        holds(names.fallbacks.noPayee, filter.normalizedText),
        holds(names.fallbacks.deletedPayee, filter.normalizedText),
    )
