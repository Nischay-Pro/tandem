package app.tandemforactual.data.actual

private const val RULES_NAMING =
    "SELECT id FROM rules WHERE tombstone = 0 AND (conditions LIKE '%' || ? || '%' OR actions LIKE '%' || ? || '%')"

/** For each table whose added rows others can name, the live rows that do, with the table they are in. */
private val USES =
    mapOf(
        "payees" to ("transactions" to "SELECT id FROM v_transactions WHERE payee = ?"),
        "accounts" to ("transactions" to "SELECT id FROM v_transactions WHERE account = ?"),
        "categories" to ("transactions" to "SELECT id FROM v_transactions WHERE category = ?"),
        "category_groups" to ("categories" to "SELECT id FROM categories WHERE cat_group = ? AND tombstone = 0"),
    )

private val DEPENDENCIES =
    listOf(
        "SELECT id FROM payees WHERE transfer_acct = ?",
        "SELECT transfer_acct AS id FROM payees WHERE id = ?",
        "SELECT cat_group AS id FROM categories WHERE id = ?",
        "SELECT rule AS id FROM schedules WHERE id = ?",
    )

/** What a budget row holds that a category can't be deleted with. */
private val BUDGET_FIGURES = listOf("amount", "carryover", "goal")

/** The columns of a changed row that name another, when undo can take the name back out. */
private val NAMING_COLUMNS = mapOf("categories" to listOf("cat_group"), "rules" to listOf("conditions", "actions"))

/**
 * The rows [set] added that are used by something that stays once [befores] are back: entries, rules, budget amounts, or
 * a change still [waiting] on this device, with what those rows need in turn. Deleting one would damage what names it.
 * When what is waiting can't be told, every such row counts as used.
 */
internal fun ActualDatabase.usedElsewhere(
    set: ChangeSet,
    befores: Map<RowChange, Befores>,
    waiting: Set<String>?,
): Set<String> {
    val added = set.rows.filter { it.created && (it.dataset in USES || it.dataset == "schedules") }
    if (waiting == null) return withDependencies(added.map { it.row })
    val held = withDependencies(added.filter { it.dataset == "schedules" && it.row in waiting }.map { it.row })
    val after = AfterUndo(this, set, befores, held)
    return withDependencies(added.filter { it.row in held || it.row in waiting || after.uses(it) }.map { it.row })
}

/** The budget as it would be after undoing [set], in which the added rows in [held] stay. */
private class AfterUndo(
    private val db: ActualDatabase,
    private val set: ChangeSet,
    befores: Map<RowChange, Befores>,
    private val held: Set<String>,
) {
    private val restored = befores.mapKeys { it.key.dataset to it.key.row }

    fun uses(added: RowChange): Boolean {
        val named = USES[added.dataset]
        return (named != null && others(named.first, named.second, added.row, added.row)) ||
            others("rules", RULES_NAMING, added.row, added.row, added.row) ||
            (added.dataset == "categories" && holdsMoney(added.row))
    }

    private fun others(
        table: String,
        sql: String,
        id: String,
        vararg args: Any?,
    ) = db.query(sql, *args).any { !goes(table, it["id"] as String, id) }

    /** Whether the row of [table] stops naming [id], by being deleted or by getting its earlier value back. */
    private fun goes(
        table: String,
        other: String,
        id: String,
    ): Boolean {
        val row = set.rows.firstOrNull { it.dataset == table && it.row == other } ?: return false
        if (row.created) return other !in held
        // Entries that stay are followed on their own, with what they will hold by then.
        if (table == "transactions") return true
        val values = NAMING_COLUMNS[table].orEmpty().mapNotNull { restored[table to other]?.get(it) }
        return values.isNotEmpty() && values.none { (it.value as? String).orEmpty().contains(id) }
    }

    private fun holdsMoney(category: String): Boolean =
        listOf("zero_budgets", "reflect_budgets").any { table ->
            db.query("SELECT id, amount, carryover, goal FROM $table WHERE category = ?", category).any { row ->
                BUDGET_FIGURES.any { column ->
                    val before = restored[table to row["id"] as String]?.get(column)
                    val value = if (before == null) row[column] else before.value
                    ((value as? Number)?.toLong() ?: 0L) != 0L
                }
            }
        }
}

/** [ids] and everything they need: an account and its transfer payee, a category and its group, a schedule and its rule. */
internal fun ActualDatabase.withDependencies(ids: List<String>): Set<String> {
    val next = ArrayDeque(ids)
    val used = mutableSetOf<String>()
    while (next.isNotEmpty()) {
        val id = next.removeFirst()
        if (used.add(id)) DEPENDENCIES.forEach { sql -> next += query(sql, id).mapNotNull { it["id"] as String? } }
    }
    return used
}
