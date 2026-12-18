package app.tandemforactual.data.planning

/** A group's row with the rows of its categories under it. */
data class ReportGroupRow(
    val row: ReportRow,
    val categories: List<ReportRow>,
)

/** The groups of a report by category, each with its categories, and the interval keys every figure is split into. */
data class ReportGroups(
    val intervals: List<String>,
    val groups: List<ReportGroupRow>,
)

/** The rows Actual puts under its "Uncategorized & Off budget" group, in its order. */
private val OWN_CATEGORY_ROWS = listOf(ReportSpecialRow.UNCATEGORIZED, ReportSpecialRow.TRANSFERS, ReportSpecialRow.OFF_BUDGET)

/**
 * Actual's grouped spreadsheet: each group row that shows from [byGroup], with the category rows that show from
 * [byCategory] under it, finding a category's group with [groupOf]; the intervals trimmed over the groups and their
 * categories when the report trims, and both the groups and each group's categories in the report's order.
 */
internal fun reportGroups(
    byGroup: ReportTally,
    byCategory: ReportTally,
    groupOf: (String) -> String?,
): ReportGroups {
    val categories = byCategory.shownRows()
    val grouped =
        byGroup.shownRows().map { group ->
            val under =
                if (group.special == null) {
                    categories.filter { it.special == null && it.key?.let(groupOf) == group.key }
                } else {
                    OWN_CATEGORY_ROWS.mapNotNull { kind -> categories.firstOrNull { it.special == kind } }
                }
            ReportGroupRow(group, under)
        }
    val kept = byGroup.trimmed(grouped.flatMap { group -> listOf(group.row.intervals) + group.categories.map { it.intervals } })

    fun cut(row: ReportRow) = row.copy(intervals = kept.map(row.intervals::get))
    val groups =
        byGroup.sorted(grouped) { it.row.totalMinor }.map { group ->
            ReportGroupRow(cut(group.row), byGroup.sorted(group.categories) { it.totalMinor }.map(::cut))
        }
    return ReportGroups(kept.map(byGroup.keys::get), groups)
}
