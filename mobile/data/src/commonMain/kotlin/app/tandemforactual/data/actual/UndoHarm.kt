package app.tandemforactual.data.actual

/** What each changed column of a row goes back to; null when undo leaves it as it is. */
internal typealias Befores = Map<String, Restore?>

/**
 * What undo writes back, the rows the change created that it must not delete and those of them it says it kept, and for
 * each row how many earlier values it knows but leaves.
 */
internal class UndoPlan(
    val befores: Map<RowChange, Befores>,
    val kept: Set<String>,
    val reported: Set<String>,
    val left: Map<RowChange, Int>,
    /** How many of each row's [left] stay because they would use something deleted since. */
    val gone: Map<RowChange, Int>,
    /** Added entries left out because their account was deleted since. */
    val deletedAccount: Set<String>,
)

/**
 * [befores] without what would do harm, from either source of earlier values. A split with its lines, or the two sides
 * of a transfer, is taken back as a whole or not at all, deletions included; other fields are decided one by one.
 */
internal fun ActualDatabase.withoutHarm(
    set: ChangeSet,
    befores: Map<RowChange, Befores>,
    waiting: Set<String>?,
): UndoPlan {
    val planned = befores.mapValues { LinkedHashMap(it.value) }
    val rows = planned.filterKeys { it.dataset == "transactions" }
    leavePartners(rows)
    // What is left from here on is known, and left only because putting it back would do harm.
    val known = planned.mapValues { it.value.known() }
    leaveDeleted(set, rows)
    val deletedLeft = planned.mapValues { (row, columns) -> known.getValue(row) - columns.known() }
    val transactions = rows.mapKeys { it.key.row }
    val families = UndoFamilies(this, set, transactions)
    val kept = mutableSetOf<String>()
    val refused = families.refused()
    refused.forEach { family ->
        family.rows.forEach { id -> transactions[id]?.let { leave(it, family.transfer) } }
        kept += set.rows.filter { it.dataset == "transactions" && it.created && it.row in family.rows }.map { it.row }
    }
    transactions.forEach { (id, columns) ->
        if (columns["category"]?.value != null && families.takesNoCategory(id)) columns["category"] = null
    }
    val created = set.rows.filter { it.created }.mapTo(HashSet()) { it.row }
    val staying = (transactions.keys + refused.flatMap { it.rows }).filter { it !in created || it in kept }
    val left = planned.mapValues { (row, columns) -> known.getValue(row) - columns.known() }
    val intoDeleted = refused.filter { it.deleted }.flatMapTo(HashSet()) { it.rows }
    val gone = left.mapValues { (row, count) -> if (row.row in intoDeleted) count else deletedLeft.getValue(row) }
    val mine = kept + stillUsed(staying, transactions)
    val elsewhere = usedElsewhere(set, planned, waiting)
    return UndoPlan(planned, mine + elsewhere, reported(refused.isNotEmpty(), left, mine, elsewhere), left, gone, intoDeleted)
}

/** Leaves what would point at something deleted since, and the columns that go with it. */
private fun ActualDatabase.leaveDeleted(
    set: ChangeSet,
    rows: Map<RowChange, LinkedHashMap<String, Restore?>>,
) {
    rows.values.forEach { columns ->
        columns.entries.forEach { if (it.value != null && pointsAtDeleted(set, it.key, it.value?.value)) it.setValue(null) }
    }
    leavePartners(rows)
}

/** What only this change's own entries still use is worth telling only when some of the change stayed for harm. */
private fun reported(
    refused: Boolean,
    left: Map<RowChange, Int>,
    mine: Set<String>,
    elsewhere: Set<String>,
) = if (refused || left.values.any { it > 0 }) mine + elsewhere else elsewhere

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
    val next = mutableListOf<String>()
    ids.forEach { id ->
        val current = first("SELECT acct, category, description, schedule, tombstone FROM transactions WHERE id = ?", id).orEmpty()
        val after = current.mapValues { (column, now) -> befores[id]?.get(column).let { if (it == null) now else it.value } }
        if (!truthy(after["tombstone"])) next += after.values.filterIsInstance<String>()
    }
    return withDependencies(next)
}

/** Drops the figures of a row in a refused family; its category too when the row would have changed shape with them. */
private fun leave(
    columns: LinkedHashMap<String, Restore?>,
    transfer: Boolean,
) {
    val reshaped = SHAPE_COLUMNS.any { it in columns }
    val left = FIGURES + (if (transfer) listOf("description") else emptyList()) + if (reshaped) listOf("category") else emptyList()
    left.forEach { if (it in columns) columns[it] = null }
}

private val SHAPE_COLUMNS = listOf("isParent", "isChild", "parent_id", "transferred_id")
private val FIGURES = listOf("amount", "date", "acct", "cleared", "reconciled", "tombstone", "error") + SHAPE_COLUMNS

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
