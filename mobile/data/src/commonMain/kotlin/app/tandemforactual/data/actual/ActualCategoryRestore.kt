package app.tandemforactual.data.actual

/** The error code of a category restore refused because what the delete wrote has changed since. */
const val CATEGORY_RESTORE_CHANGED = "category_restore_changed"

/** The error code of a category restore refused because another category in its group now has its name. */
const val CATEGORY_RESTORE_NAME_TAKEN = "category_restore_name_taken"

private const val CATEGORY_CHANGED = "This category changed after it was deleted, so undo can’t bring it back exactly"

private val BUDGET_TABLES = setOf("zero_budgets", "reflect_budgets")

/**
 * Undoes this device's [deleteCategory] with the same ids: brings the category back, points the mappings it forwarded
 * back at it and takes its budgeted amounts back out of the destination. Refused, changing nothing, when anything the
 * delete wrote has changed since, so the budget comes back exactly as it was or not at all.
 */
fun ActualBudgetEdits.restoreCategory(deletion: CategoryDeletion) =
    writer.batch {
        val id = deletion.categoryId
        val node = ActualTimestamp.parse(deletion.through)?.node
        val writes =
            db
                .query(
                    "SELECT id, timestamp, dataset, row, column FROM messages_crdt WHERE timestamp > ? AND timestamp <= ? ORDER BY timestamp",
                    deletion.after,
                    deletion.through,
                ).filter { ActualTimestamp.parse(it["timestamp"] as String)?.node == node }
        val last = writes.lastOrNull()
        if (last == null || last["timestamp"] != deletion.through || cellOf(last) != Cell("categories", id, "tombstone")) refuse()
        val cells = writes.groupBy(::cellOf)
        if (cells.any { (cell, cellWrites) -> db.lastWriteTo(cell.dataset, cell.row, cell.column) != cellWrites.last()["timestamp"] }) {
            refuse()
        }
        requireRoomFor(id)
        val span =
            Span(
                deletion,
                writes.minOf { (it["id"] as Number).toLong() },
                cells.keys
                    .filter { it.column == "month" }
                    .map { it.row }
                    .toSet(),
            )
        val restores = cells.mapNotNull { (cell, cellWrites) -> restoredValue(cell, cellWrites.size, span)?.let { cell to it } }
        restores.forEach { (cell, value) -> writer.update(cell.dataset, cell.row, mapOf(cell.column to value)) }
    }

private data class Cell(
    val dataset: String,
    val row: String,
    val column: String,
)

/** What the delete wrote: its receipt, the log id of its first write and the budget rows it created. */
private class Span(
    val deletion: CategoryDeletion,
    val firstLogId: Long,
    val createdRows: Set<String>,
)

private fun cellOf(write: Row) = Cell(write["dataset"] as String, write["row"] as String, write["column"] as String)

private fun refuse(): Nothing = throw ActualEditException(CATEGORY_CHANGED, CATEGORY_RESTORE_CHANGED)

/** The category's group still exists and no other category in it has taken its name. */
private fun ActualBudgetEdits.requireRoomFor(id: String) {
    val category = db.first("SELECT cat_group, name FROM categories WHERE id = ?", id) ?: refuse()
    val groupId = category["cat_group"]
    if (groups().none { it["id"] == groupId }) refuse()
    val name = (category["name"] as String).trim().lowercase()
    if (categories().any { it["cat_group"] == groupId && (it["name"] as String).trim().lowercase() == name }) {
        throw ActualEditException(CATEGORY_NAME_TAKEN, CATEGORY_RESTORE_NAME_TAKEN)
    }
}

/** What [cell] held before the delete, or null when it needs nothing written back. */
private fun ActualBudgetEdits.restoredValue(
    cell: Cell,
    writes: Int,
    span: Span,
): Any? {
    val id = span.deletion.categoryId
    return when {
        cell == Cell("categories", id, "tombstone") -> 0L
        cell.dataset == "category_mapping" && cell.column == "transferId" -> forwardedFrom(cell, writes, span.deletion)
        cell.dataset in BUDGET_TABLES && cell.column == "amount" -> amountBeforeTransfer(cell, span)
        cell.dataset in BUDGET_TABLES && cell.column in setOf("month", "category") -> null
        else -> refuse()
    }
}

/**
 * Every mapping the delete moved pointed at the category, which is why it moved. Its own mapping is written twice when
 * it pointed at itself; written once, it pointed elsewhere, and only the log can say where.
 */
private fun ActualBudgetEdits.forwardedFrom(
    cell: Cell,
    writes: Int,
    deletion: CategoryDeletion,
): String {
    val id = deletion.categoryId
    if (cell.row != id || writes > 1) return id
    return (db.loggedValueAt(cell.dataset, cell.row, cell.column, deletion.after) as? CrdtValue.Text)?.value ?: refuse()
}

/**
 * The destination's amount before `doTransfer` added the category's: the log's value as of the delete, or "no row" when
 * the delete created it. Refused when that disagrees with today's amount less the category's, or when either amount
 * took a change since the delete, including an older one from another device that arrived after it.
 */
private fun ActualBudgetEdits.amountBeforeTransfer(
    cell: Cell,
    span: Span,
): Long? {
    val table = cell.dataset
    val deletion = span.deletion
    val destination = db.first("SELECT month, amount FROM $table WHERE id = ?", cell.row) ?: refuse()
    val source = db.first("SELECT id, amount FROM $table WHERE month = ? AND category = ?", destination["month"], deletion.categoryId)
    val sourceRow = source?.get("id") as String?
    if (sourceRow != null && tookChangeSince(table, sourceRow, span)) refuse()
    if (db.tookLateWrite(table, cell.row, "amount", deletion.after, span.firstLogId)) refuse()
    val sourceAmount = (source?.get("amount") as Number?)?.toLong() ?: 0L
    val beforeTransfer = (destination["amount"] as Number).toLong() - sourceAmount
    val logged =
        if (cell.row in span.createdRows) {
            0L
        } else {
            db.loggedValueAt(table, cell.row, "amount", deletion.after)?.let { (it as? CrdtValue.Number)?.value?.toLong() ?: refuse() }
        }
    if (logged == null && sourceAmount == 0L) return null
    if (logged != beforeTransfer) refuse()
    return logged
}

private fun ActualBudgetEdits.tookChangeSince(
    table: String,
    row: String,
    span: Span,
): Boolean {
    val after = span.deletion.after
    val last = db.lastWriteTo(table, row, "amount")
    return (last != null && last > after) || db.tookLateWrite(table, row, "amount", after, span.firstLogId)
}
