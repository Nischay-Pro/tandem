package app.tandemforactual.ui.core.search

import app.tandemforactual.data.store.ActivityAmountBound
import app.tandemforactual.data.store.ActivitySearchClause
import app.tandemforactual.data.store.ActivitySearchDates
import app.tandemforactual.ui.core.TAG_SET_EXCLUDED
import app.tandemforactual.ui.core.TAG_SET_SEPARATOR

internal val AMOUNT_FIELDS =
    setOf(
        ActivitySearchField.OUTFLOW_IS,
        ActivitySearchField.OUTFLOW_AT_LEAST,
        ActivitySearchField.OUTFLOW_AT_MOST,
        ActivitySearchField.INFLOW_IS,
        ActivitySearchField.INFLOW_AT_LEAST,
        ActivitySearchField.INFLOW_AT_MOST,
    )

private val OUTFLOW = setOf(ActivitySearchField.OUTFLOW_IS, ActivitySearchField.OUTFLOW_AT_LEAST, ActivitySearchField.OUTFLOW_AT_MOST)

internal fun tagSetClause(value: String): ActivitySearchClause {
    val parts = value.split(TAG_SET_EXCLUDED, limit = 2).map { part -> part.split(TAG_SET_SEPARATOR).filter(String::isNotEmpty) }
    return ActivitySearchClause.TagSet(parts[0], parts.getOrElse(1) { emptyList() })
}

internal fun dateClause(
    field: ActivitySearchField,
    value: String,
): ActivitySearchClause =
    when (field) {
        ActivitySearchField.DATE_RANGE -> dateRange(value)
        ActivitySearchField.DATE_MONTH_OF_YEAR -> monthOfYear(value)
        ActivitySearchField.DATE_MONTH_DAY -> ActivitySearchClause.Dates(ActivitySearchDates(monthDay = value))
        else -> ActivitySearchClause.DatePrefix(value)
    }

private fun monthOfYear(value: String): ActivitySearchClause =
    value.toIntOrNull()?.let { ActivitySearchClause.Dates(ActivitySearchDates(monthOfYear = it)) } ?: ActivitySearchClause.Never

private fun dateRange(value: String): ActivitySearchClause {
    val ends = value.split("..", limit = 2)
    return if (ends.size == 2) ActivitySearchClause.Dates(ActivitySearchDates(ends[0], ends[1])) else ActivitySearchClause.Never
}

internal fun amountClause(
    field: ActivitySearchField,
    expected: Long?,
): ActivitySearchClause {
    if (expected == null) return ActivitySearchClause.Never
    val bound =
        when (field) {
            ActivitySearchField.OUTFLOW_IS, ActivitySearchField.INFLOW_IS -> ActivityAmountBound.IS
            ActivitySearchField.OUTFLOW_AT_LEAST, ActivitySearchField.INFLOW_AT_LEAST -> ActivityAmountBound.AT_LEAST
            else -> ActivityAmountBound.AT_MOST
        }
    return ActivitySearchClause.Amount(field in OUTFLOW, bound, expected)
}
