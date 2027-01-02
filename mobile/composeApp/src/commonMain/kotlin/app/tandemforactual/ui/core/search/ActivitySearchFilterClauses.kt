package app.tandemforactual.ui.core.search

import app.tandemforactual.data.store.ActivityIdColumn
import app.tandemforactual.data.store.ActivitySearchClause
import app.tandemforactual.data.store.ActivityStatusColumn

private val STATUS_FIELDS =
    mapOf(
        ActivitySearchField.CLEARED to (ActivityStatusColumn.CLEARED to true),
        ActivitySearchField.UNCLEARED to (ActivityStatusColumn.CLEARED to false),
        ActivitySearchField.RECONCILED to (ActivityStatusColumn.RECONCILED to true),
        ActivitySearchField.UNRECONCILED to (ActivityStatusColumn.RECONCILED to false),
        ActivitySearchField.APPROVED to (ActivityStatusColumn.APPROVED to true),
        ActivitySearchField.UNAPPROVED to (ActivityStatusColumn.APPROVED to false),
        ActivitySearchField.MATCHED to (ActivityStatusColumn.MATCHED to true),
        ActivitySearchField.UNMATCHED to (ActivityStatusColumn.MATCHED to false),
    )

private val DATE_FIELDS =
    setOf(
        ActivitySearchField.DATE_MONTH,
        ActivitySearchField.DATE_ON,
        ActivitySearchField.DATE_RANGE,
        ActivitySearchField.DATE_MONTH_OF_YEAR,
        ActivitySearchField.DATE_MONTH_DAY,
    )

private val RECORD_FIELDS = setOf(ActivitySearchField.HAS_RECEIPT, ActivitySearchField.NO_RECEIPT)

/** One filter as the database answers it. */
internal fun filterClause(
    filter: PreparedActivitySearchFilter,
    names: ActivitySearchNames,
): ActivitySearchClause {
    val field = filter.filter.field
    return when {
        field in AMOUNT_FIELDS -> amountClause(field, filter.expectedAmount)
        field in STATUS_FIELDS -> STATUS_FIELDS.getValue(field).let { (column, value) -> ActivitySearchClause.Status(column, value) }
        field in DATE_FIELDS -> dateClause(field, filter.filter.value)
        field in RECORD_FIELDS -> recordClause(field, names)
        else -> idOrTextClause(filter, names)
    }
}

private fun recordClause(
    field: ActivitySearchField,
    names: ActivitySearchNames,
): ActivitySearchClause = ids(ActivityIdColumn.RECORD, names.receiptRecordIds, negate = field == ActivitySearchField.NO_RECEIPT)

private fun idOrTextClause(
    filter: PreparedActivitySearchFilter,
    names: ActivitySearchNames,
): ActivitySearchClause {
    val value = filter.filter.value
    return when (filter.filter.field) {
        ActivitySearchField.ACCOUNT -> accountNamed(names, value)
        ActivitySearchField.CATEGORY -> categoryNamed(names, value)
        ActivitySearchField.CATEGORY_GROUP -> ids(ActivityIdColumn.CATEGORY, groupNamed(names, value))
        ActivitySearchField.CATEGORY_GROUP_IN -> ids(ActivityIdColumn.CATEGORY, groupsIn(names, filter.values))
        ActivitySearchField.CATEGORY_IN -> ids(ActivityIdColumn.CATEGORY, filter.values)
        ActivitySearchField.PAYEE_IN -> ids(ActivityIdColumn.PAYEE, filter.values)
        ActivitySearchField.ACCOUNT_IN -> ids(ActivityIdColumn.ACCOUNT, filter.values)
        ActivitySearchField.RECORD_IN -> ids(ActivityIdColumn.RECORD, filter.values)
        ActivitySearchField.CATEGORY_NOT_IN -> ids(ActivityIdColumn.CATEGORY, filter.values, negate = true)
        ActivitySearchField.ACCOUNT_NOT_IN -> ids(ActivityIdColumn.ACCOUNT, filter.values, negate = true)
        else -> textClause(filter, names)
    }
}

private fun textClause(
    filter: PreparedActivitySearchFilter,
    names: ActivitySearchNames,
): ActivitySearchClause =
    when (filter.filter.field) {
        ActivitySearchField.ANY_CONTAINS -> anyText(filter, names)
        ActivitySearchField.PAYEE_CONTAINS -> payeeContains(filter, names)
        ActivitySearchField.NOTES_CONTAIN -> ActivitySearchClause.NotesContain(filter.normalizedText)
        ActivitySearchField.TAG -> ActivitySearchClause.Tag(filter.filter.value)
        ActivitySearchField.TAG_SET -> tagSetClause(filter.filter.value)
        ActivitySearchField.TRANSFER -> ActivitySearchClause.Transfer(true)
        else -> ActivitySearchClause.Never
    }

private fun ids(
    column: ActivityIdColumn,
    ids: Set<String>,
    negate: Boolean = false,
): ActivitySearchClause = ActivitySearchClause.Ids(column, ids, negate)

private fun accountNamed(
    names: ActivitySearchNames,
    value: String,
): ActivitySearchClause =
    ActivitySearchClause.Ids(
        ActivityIdColumn.ACCOUNT,
        names.accounts.idsNamed(value),
        orNull = value.equals(names.fallbacks.noAccount, ignoreCase = true),
        orDeleted = value.equals(names.fallbacks.deletedAccount, ignoreCase = true),
    )

private fun categoryNamed(
    names: ActivitySearchNames,
    value: String,
): ActivitySearchClause =
    ActivitySearchClause.Ids(
        ActivityIdColumn.CATEGORY,
        names.categories.idsNamed(value),
        orDeleted = value.equals(names.fallbacks.deletedCategory, ignoreCase = true),
        orUncategorized = value.equals(names.fallbacks.uncategorized, ignoreCase = true),
    )

private fun groupNamed(
    names: ActivitySearchNames,
    value: String,
): Set<String> = names.categoryGroups.filterValues { it.id == value || it.name.equals(value, ignoreCase = true) }.keys

private fun groupsIn(
    names: ActivitySearchNames,
    groupIds: Set<String>,
): Set<String> = names.categoryGroups.filterValues { it.id in groupIds }.keys
