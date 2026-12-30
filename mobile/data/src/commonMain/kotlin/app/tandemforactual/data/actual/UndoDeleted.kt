package app.tandemforactual.data.actual

/**
 * Whether [value] would point [column] of a transaction at something deleted since. A merged category or payee still
 * leads to a live one, and what [set] itself deleted comes back with the undo.
 */
internal fun ActualDatabase.pointsAtDeleted(
    set: ChangeSet,
    column: String,
    value: Any?,
): Boolean {
    val (table, sql) = TARGETS[column] ?: return false
    val target = first(sql, value, value)?.get("id") as String? ?: return false
    return set.rows.none { it.dataset == table && it.row == target && it.deleted }
}

private fun direct(table: String) = table to "SELECT id FROM $table WHERE id IN (?, ?) AND tombstone = 1"

private fun mapped(
    table: String,
    mapping: String,
    target: String,
) = table to "SELECT id FROM $table WHERE id = COALESCE((SELECT $target FROM $mapping WHERE id = ?), ?) AND tombstone = 1"

private val TARGETS =
    mapOf(
        "acct" to direct("accounts"),
        "schedule" to direct("schedules"),
        "category" to mapped("categories", "category_mapping", "transferId"),
        "description" to mapped("payees", "payee_mapping", "targetId"),
    )
