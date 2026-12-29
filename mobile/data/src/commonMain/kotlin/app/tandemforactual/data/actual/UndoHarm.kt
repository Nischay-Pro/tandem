package app.tandemforactual.data.actual

/** What each changed column of a row goes back to; null when undo leaves it as it is. */
internal typealias Befores = Map<String, Restore?>

/**
 * What undo writes back, the rows the change created that it must not delete, and for each row how many earlier values
 * it knows but leaves.
 */
internal class UndoPlan(
    val befores: Map<RowChange, Befores>,
    val kept: Set<String>,
    val left: Map<RowChange, Int>,
)

/**
 * [befores] without what would do harm, from either source of earlier values. A split with its lines, or the two sides
 * of a transfer, is taken back as a whole or not at all, deletions included; other fields are decided one by one.
 */
internal fun ActualDatabase.withoutHarm(
    set: ChangeSet,
    befores: Map<RowChange, Befores>,
): UndoPlan {
    val planned = befores.mapValues { LinkedHashMap(it.value) }
    val rows = planned.filterKeys { it.dataset == "transactions" }
    leavePartners(rows)
    // What is left from here on is known, and left only because putting it back would do harm.
    val known = planned.mapValues { it.value.known() }
    rows.values.forEach { columns ->
        columns.entries.forEach { if (it.value != null && pointsAtDeleted(set, it.key, it.value?.value)) it.setValue(null) }
    }
    leavePartners(rows)
    val transactions = rows.mapKeys { it.key.row }
    val families = UndoFamilies(this, set, transactions)
    val kept = mutableSetOf<String>()
    val refused = families.refused()
    refused.forEach { family ->
        family.rows.forEach { id -> transactions[id]?.let { leave(it, family.transfer) } }
        kept += set.rows.filter { it.dataset == "transactions" && it.created && it.row in family.rows }.map { it.row }
    }
    transactions.forEach { (id, columns) -> if (columns["category"] != null && families.takesNoCategory(id)) columns["category"] = null }
    val created = set.rows.filter { it.created }.mapTo(HashSet()) { it.row }
    val staying = (transactions.keys + refused.flatMap { it.rows }).filter { it !in created || it in kept }
    kept += stillUsed(staying, transactions)
    val left = planned.mapValues { (row, columns) -> known.getValue(row) - columns.known() }
    return UndoPlan(planned, kept, left)
}

private fun Befores.known() = values.count { it != null }

private fun leavePartners(rows: Map<RowChange, LinkedHashMap<String, Restore?>>) =
    rows.forEach { (row, columns) -> columnsLeftWithAPartner(row, columns).forEach { columns[it] = null } }

/**
 * What the transactions in [ids] still use once [befores] are back, directly or through one another: an account and its
 * transfer payee, a category and its group, a payee, a schedule and its rule. What the change added of these stays.
 */
private fun ActualDatabase.stillUsed(
    ids: List<String>,
    befores: Map<String, Befores>,
): Set<String> {
    val next = ArrayDeque<String>()
    ids.forEach { id ->
        val current = first("SELECT acct, category, description, schedule, tombstone FROM transactions WHERE id = ?", id).orEmpty()
        val after = current.mapValues { (column, now) -> befores[id]?.get(column).let { if (it == null) now else it.value } }
        if (!truthy(after["tombstone"])) next += after.values.filterIsInstance<String>()
    }
    val used = mutableSetOf<String>()
    while (next.isNotEmpty()) {
        val id = next.removeFirst()
        if (used.add(id)) DEPENDENCIES.forEach { sql -> next += query(sql, id).mapNotNull { it["id"] as String? } }
    }
    return used
}

private val DEPENDENCIES =
    listOf(
        "SELECT id FROM payees WHERE transfer_acct = ?",
        "SELECT transfer_acct AS id FROM payees WHERE id = ?",
        "SELECT cat_group AS id FROM categories WHERE id = ?",
        "SELECT rule AS id FROM schedules WHERE id = ?",
    )

/** Drops the figures of a row in a refused family; its category too when the row would have changed shape with them. */
private fun leave(
    columns: LinkedHashMap<String, Restore?>,
    transfer: Boolean,
) {
    val reshaped = SHAPE_COLUMNS.any { it in columns }
    val left = FIGURES + (if (transfer) listOf("description") else emptyList()) + if (reshaped) listOf("category") else emptyList()
    left.forEach { if (it in columns) columns[it] = null }
}

/**
 * Whether [value] would point [column] of a transaction at something deleted since. A merged category or payee still
 * leads to a live one, and what [set] itself deleted comes back with the undo.
 */
private fun ActualDatabase.pointsAtDeleted(
    set: ChangeSet,
    column: String,
    value: Any?,
): Boolean {
    val (table, sql) = TARGETS[column] ?: return false
    val target = first(sql, value, value)?.get("id") as String? ?: return false
    return set.rows.none { it.dataset == table && it.row == target && it.deleted }
}

private val SHAPE_COLUMNS = listOf("isParent", "isChild", "parent_id", "transferred_id")
private val FIGURES = listOf("amount", "date", "acct", "cleared", "reconciled", "tombstone", "error") + SHAPE_COLUMNS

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

/**
 * The columns of [befores] that must stay as the edit wrote them because a column they belong with can't be restored:
 * reconciling sets cleared and reconciled together, and moving to an off-budget account clears the category with the account.
 */
private fun columnsLeftWithAPartner(
    row: RowChange,
    befores: Befores,
): Set<String> =
    pairsOf(row)
        .flatMap { pair ->
            val present = pair.filter { it in befores }
            if (present.any { befores[it] == null }) present else emptyList()
        }.toSet()

/** Cleared goes with reconciled; a category goes with the account only when the move cleared it, as moving off budget does. */
private fun pairsOf(row: RowChange): List<List<String>> {
    val categoryCleared = row.fields.any { it.column == "category" && it.after == CrdtValue.Null }
    return listOf(listOf("cleared", "reconciled")) + if (categoryCleared) listOf(listOf("category", "acct")) else emptyList()
}
