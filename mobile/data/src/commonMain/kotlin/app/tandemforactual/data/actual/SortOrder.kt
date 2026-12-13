package app.tandemforactual.data.actual

internal data class SortOrder(
    val id: String,
    val sortOrder: Double,
)

/** Actual's `shoveSortOrders`: the new position before [targetId], and any rows that must move to make room. */
internal fun shove(
    items: List<SortOrder>,
    targetId: String?,
): Pair<List<SortOrder>, Double> {
    val to = items.indexOfFirst { it.id == targetId }
    if (targetId == null || to == -1) return emptyList<SortOrder>() to ((items.lastOrNull()?.sortOrder ?: 0.0) + SORT_INCREMENT)
    val updates = mutableListOf<SortOrder>()
    val before = items.getOrNull(to - 1)
    if (items[to].sortOrder - (before?.sortOrder ?: 0.0) <= 2) {
        var next = to
        var order = kotlin.math.floor(items[next].sortOrder) + SORT_INCREMENT
        while (next < items.size && order > items[next].sortOrder) {
            updates += SortOrder(items[next].id, order)
            next++
            order += SORT_INCREMENT
        }
    }
    val above = items[to]
    val position = if (before == null) above.sortOrder / 2 else (before.sortOrder + above.sortOrder) / 2
    return updates to position
}

internal fun orders(rows: List<Row>) = rows.map { SortOrder(it["id"] as String, (it["sort_order"] as Number?)?.toDouble() ?: 0.0) }
