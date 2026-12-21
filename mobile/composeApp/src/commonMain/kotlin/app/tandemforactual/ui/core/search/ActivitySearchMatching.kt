package app.tandemforactual.ui.core.search

import app.tandemforactual.data.counting.FlowKind
import app.tandemforactual.ui.core.DATE_LENGTH
import app.tandemforactual.ui.core.MONTH_START
import app.tandemforactual.ui.core.TAG_SET_EXCLUDED
import app.tandemforactual.ui.core.TAG_SET_SEPARATOR

private val OUTFLOW_FIELDS =
    setOf(
        ActivitySearchField.OUTFLOW_IS,
        ActivitySearchField.OUTFLOW_AT_LEAST,
        ActivitySearchField.OUTFLOW_AT_MOST,
    )

internal fun matchesActivitySearch(
    record: ActivitySearchRecord,
    query: String,
    filters: List<ActivitySearchFilter>,
): Boolean = matchesActivitySearch(record, prepareActivitySearch(query, filters))

internal fun matchesActivitySearch(
    record: ActivitySearchRecord,
    prepared: PreparedActivitySearch,
): Boolean {
    if (prepared.hasExplicitDatePrefix && prepared.queryDate == null) return false
    if (prepared.queryTag != null && record.tagNames.none { it.equals(prepared.queryTag, ignoreCase = true) }) return false
    val textMatches =
        prepared.normalizedQuery.isEmpty() ||
            matchesAnyText(record, prepared.normalizedQuery, prepared.queryAmount, prepared.queryDatePrefixes)
    val dateMatches = prepared.queryDate?.matches(record.dateIso)
    val matchesQuery =
        when {
            dateMatches == null -> textMatches
            prepared.hasExplicitDatePrefix -> dateMatches
            else -> dateMatches || textMatches
        }
    if (!matchesQuery) return false
    return prepared.filters.all { filter -> matchesFilter(record, filter) }
}

private fun matchesAnyText(
    record: ActivitySearchRecord,
    normalizedQuery: String,
    queryAmount: Long?,
    queryDatePrefixes: List<String> = emptyList(),
): Boolean {
    val amountMatches = queryAmount != null && kotlin.math.abs(record.amountMinorUnits) == queryAmount
    val dateMatches = queryDatePrefixes.any(record.dateIso::startsWith)
    return amountMatches || dateMatches || record.normalizedSearchText.contains(normalizedQuery)
}

private fun matchesFilter(
    record: ActivitySearchRecord,
    prepared: PreparedActivitySearchFilter,
): Boolean =
    when (prepared.filter.field) {
        ActivitySearchField.ANY_CONTAINS,
        ActivitySearchField.PAYEE_CONTAINS,
        ActivitySearchField.NOTES_CONTAIN,
        ActivitySearchField.TAG,
        ActivitySearchField.ACCOUNT,
        ActivitySearchField.CATEGORY,
        ActivitySearchField.CATEGORY_GROUP,
        -> matchesTextFilter(record, prepared)

        ActivitySearchField.CATEGORY_IN -> record.categoryId in prepared.values

        ActivitySearchField.CATEGORY_GROUP_IN -> record.categoryGroupId in prepared.values

        ActivitySearchField.PAYEE_IN -> record.payeeId in prepared.values

        ActivitySearchField.ACCOUNT_IN -> record.accountId in prepared.values

        ActivitySearchField.TAG_SET -> matchesTagSet(record, prepared.filter.value)

        ActivitySearchField.CATEGORY_NOT_IN -> record.categoryId !in prepared.values

        ActivitySearchField.ACCOUNT_NOT_IN -> record.accountId !in prepared.values

        ActivitySearchField.DATE_MONTH,
        ActivitySearchField.DATE_ON,
        ActivitySearchField.DATE_RANGE,
        ActivitySearchField.DATE_MONTH_OF_YEAR,
        ActivitySearchField.DATE_MONTH_DAY,
        -> matchesDateFilter(record, prepared.filter)

        ActivitySearchField.OUTFLOW_IS,
        ActivitySearchField.OUTFLOW_AT_LEAST,
        ActivitySearchField.OUTFLOW_AT_MOST,
        ActivitySearchField.INFLOW_IS,
        ActivitySearchField.INFLOW_AT_LEAST,
        ActivitySearchField.INFLOW_AT_MOST,
        -> matchesAmountFilter(record, prepared)

        ActivitySearchField.CLEARED,
        ActivitySearchField.UNCLEARED,
        ActivitySearchField.RECONCILED,
        ActivitySearchField.UNRECONCILED,
        ActivitySearchField.APPROVED,
        ActivitySearchField.UNAPPROVED,
        ActivitySearchField.MATCHED,
        ActivitySearchField.UNMATCHED,
        -> matchesStatusFilter(record, prepared.filter.field)

        ActivitySearchField.INCOME,
        ActivitySearchField.SPENDING,
        ActivitySearchField.TRANSFER,
        ActivitySearchField.HAS_RECEIPT,
        ActivitySearchField.NO_RECEIPT,
        -> matchesKindFilter(record, prepared.filter.field)
    }

private fun matchesTextFilter(
    record: ActivitySearchRecord,
    prepared: PreparedActivitySearchFilter,
): Boolean {
    val value = prepared.filter.value
    return when (prepared.filter.field) {
        ActivitySearchField.ANY_CONTAINS -> matchesAnyText(record, prepared)
        ActivitySearchField.PAYEE_CONTAINS -> record.payee.contains(value, ignoreCase = true) || record.payeeId == value
        ActivitySearchField.NOTES_CONTAIN -> record.notes.contains(value, ignoreCase = true)
        ActivitySearchField.TAG -> record.tagNames.any { it.equals(value, ignoreCase = true) }
        ActivitySearchField.ACCOUNT -> record.accountId == value || record.account.equals(value, ignoreCase = true)
        ActivitySearchField.CATEGORY -> record.inCategory(value)
        ActivitySearchField.CATEGORY_GROUP -> record.categoryGroupId == value || record.categoryGroup.equals(value, ignoreCase = true)
        else -> false
    }
}

/**
 * Whether the record's tags are exactly a set: [value] names the tags it must use, then after a "#" the ones it must
 * not, each list split by [TAG_SET_SEPARATOR]. Tags match case by case, as Actual's do.
 */
private fun matchesTagSet(
    record: ActivitySearchRecord,
    value: String,
): Boolean {
    val parts = value.split(TAG_SET_EXCLUDED, limit = 2).map { part -> part.split(TAG_SET_SEPARATOR).filter(String::isNotEmpty) }
    return record.tagNames.containsAll(parts[0]) && parts.getOrElse(1) { emptyList() }.none(record.tagNames::contains)
}

private fun matchesDateFilter(
    record: ActivitySearchRecord,
    filter: ActivitySearchFilter,
): Boolean =
    when (filter.field) {
        ActivitySearchField.DATE_MONTH -> record.dateIso.startsWith(filter.value)
        ActivitySearchField.DATE_ON -> record.dateIso.startsWith(filter.value)
        ActivitySearchField.DATE_RANGE -> filter.value.split("..", limit = 2).let { it.size == 2 && record.dateIso in it[0]..it[1] }
        ActivitySearchField.DATE_MONTH_OF_YEAR -> monthOf(record.dateIso) == filter.value.toIntOrNull()
        ActivitySearchField.DATE_MONTH_DAY -> record.dateIso.substringOrNull(MONTH_START, DATE_LENGTH) == filter.value
        else -> false
    }

private fun matchesAmountFilter(
    record: ActivitySearchRecord,
    prepared: PreparedActivitySearchFilter,
): Boolean {
    val expectedAmount = prepared.expectedAmount ?: return false
    val field = prepared.filter.field
    val inDirection = if (field in OUTFLOW_FIELDS) record.amountMinorUnits < 0 else record.amountMinorUnits > 0
    val absoluteAmount = kotlin.math.abs(record.amountMinorUnits)
    val withinBound =
        when (field) {
            ActivitySearchField.OUTFLOW_IS, ActivitySearchField.INFLOW_IS -> absoluteAmount == expectedAmount
            ActivitySearchField.OUTFLOW_AT_LEAST, ActivitySearchField.INFLOW_AT_LEAST -> absoluteAmount >= expectedAmount
            else -> absoluteAmount <= expectedAmount
        }
    return inDirection && withinBound
}

private fun matchesStatusFilter(
    record: ActivitySearchRecord,
    field: ActivitySearchField,
): Boolean =
    when (field) {
        ActivitySearchField.CLEARED -> record.cleared == true
        ActivitySearchField.UNCLEARED -> record.cleared == false
        ActivitySearchField.RECONCILED -> record.reconciled == true
        ActivitySearchField.UNRECONCILED -> record.reconciled == false
        ActivitySearchField.APPROVED -> record.approved == true
        ActivitySearchField.UNAPPROVED -> record.approved == false
        ActivitySearchField.MATCHED -> record.matched == true
        ActivitySearchField.UNMATCHED -> record.matched == false
        else -> false
    }

private fun matchesKindFilter(
    record: ActivitySearchRecord,
    field: ActivitySearchField,
): Boolean =
    when (field) {
        ActivitySearchField.INCOME -> record.flowKind == FlowKind.INCOME || record.flowKind == FlowKind.UNCATEGORIZED_IN
        ActivitySearchField.SPENDING -> record.flowKind == FlowKind.SPENDING
        ActivitySearchField.TRANSFER -> record.transfer
        ActivitySearchField.HAS_RECEIPT -> record.hasReceipt
        ActivitySearchField.NO_RECEIPT -> !record.hasReceipt
        else -> false
    }

private fun matchesAnyText(
    record: ActivitySearchRecord,
    prepared: PreparedActivitySearchFilter,
) = matchesAnyText(
    record,
    prepared.filter.value
        .trim()
        .lowercase(),
    prepared.textAmount,
    prepared.textDatePrefixes,
)
