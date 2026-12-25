package app.tandemforactual.data.store

internal const val AMOUNT_INDEX = "index_budget_records_budgetId_recordType_amountMinor"
internal const val PAYEE_INDEX = "index_budget_records_budgetId_recordType_payeeId_recordDate_sortOrder_recordId"

/**
 * The index a group's rows are read through. Without it the date index is chosen and every row is tested, which on a big
 * budget takes a fifth of a second per group; a group of unknown payees reads fast through the date index, so it has none.
 */
internal fun scanGroupHint(group: ActivityScanGroup?): String {
    val filters = group?.anyOf.orEmpty()
    val byPayee = filters.any { it is ActivityScanFilter.Payees } && filters.none { it is ActivityScanFilter.UnknownPayee }
    return when {
        filters.size == 1 && filters.single() is ActivityScanFilter.AbsAmount -> " INDEXED BY $AMOUNT_INDEX"
        byPayee -> " INDEXED BY $PAYEE_INDEX"
        else -> ""
    }
}

/** The condition a group puts on the rows a read looks at, with its values bound, or nothing for no group. */
internal fun scanGroupSql(
    parts: SqlParts,
    group: ActivityScanGroup?,
): String {
    if (group == null) return ""
    val options =
        group.anyOf.map { filter ->
            when (filter) {
                is ActivityScanFilter.Payees -> inList(parts, "payeeId", filter.ids)
                ActivityScanFilter.NoPayee -> "payeeId IS NULL"
                is ActivityScanFilter.UnknownPayee -> "(payeeId IS NOT NULL AND payeeId NOT IN ${ofIds(parts, filter.held)})"
                is ActivityScanFilter.AbsAmount -> absAmount(parts, filter.value)
            }
        }
    return " AND (${options.joinToString(" OR ")})"
}

private fun absAmount(
    parts: SqlParts,
    value: Long,
): String {
    val equal = "amountMinor IN (${parts.whole(value)}, ${parts.whole(-value)})"
    return if (value == 0L) "(amountMinor IS NULL OR $equal)" else equal
}
