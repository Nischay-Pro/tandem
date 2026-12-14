package app.tandemforactual.data.actual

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
                    "SELECT timestamp, dataset, row, column FROM messages_crdt WHERE timestamp > ? AND timestamp <= ? ORDER BY timestamp",
                    deletion.after,
                    deletion.through,
                ).filter { ActualTimestamp.parse(it["timestamp"] as String)?.node == node }
        val last = writes.lastOrNull()
        if (last == null || last["timestamp"] != deletion.through || cellOf(last) != Cell("categories", id, "tombstone")) {
            fail(CATEGORY_CHANGED)
        }
        val cells = writes.groupBy(::cellOf)
        if (cells.any { (cell, cellWrites) -> db.lastWriteTo(cell.dataset, cell.row, cell.column) != cellWrites.last()["timestamp"] }) {
            fail(CATEGORY_CHANGED)
        }
        requireRoomFor(id)
        val restores = cells.mapNotNull { (cell, cellWrites) -> restoredValue(cell, cellWrites.size, deletion)?.let { cell to it } }
        restores.forEach { (cell, value) -> writer.update(cell.dataset, cell.row, mapOf(cell.column to value)) }
    }

private data class Cell(
    val dataset: String,
    val row: String,
    val column: String,
)

private fun cellOf(write: Row) = Cell(write["dataset"] as String, write["row"] as String, write["column"] as String)

/** The category's group still exists and no other category in it has taken its name. */
private fun ActualBudgetEdits.requireRoomFor(id: String) {
    val category = db.first("SELECT cat_group, name FROM categories WHERE id = ?", id) ?: fail(CATEGORY_CHANGED)
    val groupId = category["cat_group"]
    if (groups().none { it["id"] == groupId }) fail(CATEGORY_CHANGED)
    val name = (category["name"] as String).trim().lowercase()
    if (categories().any { it["cat_group"] == groupId && (it["name"] as String).trim().lowercase() == name }) fail(CATEGORY_NAME_TAKEN)
}

/** What [cell] held before the delete, or null when it needs nothing written back. */
private fun ActualBudgetEdits.restoredValue(
    cell: Cell,
    writes: Int,
    deletion: CategoryDeletion,
): Any? {
    val id = deletion.categoryId
    return when {
        cell == Cell("categories", id, "tombstone") -> 0L
        cell.dataset == "category_mapping" && cell.column == "transferId" -> forwardedFrom(cell, writes, deletion)
        cell.dataset in BUDGET_TABLES && cell.column == "amount" -> amountBeforeTransfer(cell, deletion)
        cell.dataset in BUDGET_TABLES && cell.column in setOf("month", "category") -> null
        else -> fail(CATEGORY_CHANGED)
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
    val earlier =
        db.first(
            "SELECT value FROM messages_crdt WHERE dataset = ? AND row = ? AND column = ? AND timestamp <= ? ORDER BY timestamp DESC LIMIT 1",
            cell.dataset,
            cell.row,
            cell.column,
            deletion.after,
        )
    return (earlier?.get("value") as String?)?.let { CrdtValue.deserialize(it) as? CrdtValue.Text }?.value ?: fail(CATEGORY_CHANGED)
}

/** The destination's amount before `doTransfer` added the category's, while the category's own amount is unchanged. */
private fun ActualBudgetEdits.amountBeforeTransfer(
    cell: Cell,
    deletion: CategoryDeletion,
): Long {
    val table = cell.dataset
    val destination = db.first("SELECT month, amount FROM $table WHERE id = ?", cell.row) ?: fail(CATEGORY_CHANGED)
    val source = db.first("SELECT id, amount FROM $table WHERE month = ? AND category = ?", destination["month"], deletion.categoryId)
    val sourceWrite = source?.let { db.lastWriteTo(table, it["id"] as String, "amount") }
    if (sourceWrite != null && sourceWrite > deletion.after) fail(CATEGORY_CHANGED)
    return (destination["amount"] as Number).toLong() - ((source?.get("amount") as Number?)?.toLong() ?: 0L)
}
