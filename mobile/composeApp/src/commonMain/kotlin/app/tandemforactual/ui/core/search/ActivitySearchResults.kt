package app.tandemforactual.ui.core.search

/** Filters opened from a figure, such as a report's or a payee's, which counts a split by its parts and never by itself. */
internal val PART_FIELDS = setOf(ActivitySearchField.CATEGORY_NOT_IN, ActivitySearchField.PAYEE_IN, ActivitySearchField.TAG_SET)

/**
 * The indices of the [records] the search finds, or of every transaction when [prepared] is null. A split is found by its
 * own payee, note and total, as in Actual, but only when none of its parts is, so its money never shows twice.
 */
internal fun findActivitySearchMatches(
    records: List<ActivitySearchRecord>,
    prepared: PreparedActivitySearch?,
): List<Int> {
    if (prepared == null) return records.indices.filter { records[it].splitPartIds == null }
    val matched = records.indices.filter { matchesActivitySearch(records[it], prepared) }
    val matchedIds = matched.mapNotNullTo(HashSet()) { records[it].recordId }
    val partsOnly = prepared.filters.any { it.filter.field in PART_FIELDS }
    return matched.filter { index ->
        val partIds = records[index].splitPartIds
        partIds == null || (!partsOnly && partIds.isNotEmpty() && partIds.none(matchedIds::contains))
    }
}
