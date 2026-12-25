package app.tandemforactual.data.store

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
