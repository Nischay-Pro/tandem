package app.tandemforactual.data.actual

/** A transaction by id, as it is or as it would be after an undo. */
private typealias View = (String) -> Row?

/** A split with all its lines and both sides of any transfer among them, or one plain transaction. */
internal class UndoFamily(
    val rows: Set<String>,
    var transfer: Boolean,
    /** Set when the only harm is that it would come back into a deleted account. */
    var deleted: Boolean = false,
)

/** The families a change touched, as they are now and as undoing all of [befores] and its creations would leave them. */
internal class UndoFamilies(
    private val db: ActualDatabase,
    private val set: ChangeSet,
    private val befores: Map<String, Befores>,
) {
    private val changed = set.rows.filter { it.dataset == "transactions" }
    private val created = changed.filter { it.created }.mapTo(HashSet()) { it.row }

    /** Splits undo turns back into one transaction itself once their lines are gone. */
    private val stopping = changed.filter { !it.created && it.fields.any(::mayHaveStartedSplit) }.mapTo(HashSet()) { it.row }
    private val end =
        set.rows
            .flatMap { row -> row.fields.map { it.timestamp } }
            .maxOrNull()
            .orEmpty()

    private val now: View = { db.first(SHAPE, it) }
    private val after: View = { id ->
        now(id)?.let { current ->
            val restored = befores[id].orEmpty().mapNotNull { (column, before) -> before?.let { column to it.value } }
            current + restored + if (id in created) mapOf("tombstone" to 1L) else emptyMap()
        }
    }

    /** The families undo would break, or bring into a deleted account, or whose reconciled figures it would move. */
    fun refused(): List<UndoFamily> {
        val seen = mutableSetOf<String>()
        val found =
            changed.mapNotNull { row -> if (row.row in seen) null else family(row.row).also { seen += it.rows } }.associateWith {
                problems(after, it.rows) - problems(now, it.rows)
            }
        val asTheyWere = db.broughtBackAsTheyWere(set, found.filterValues { it.isNotEmpty() }.map { it.key.rows }, end)
        return found.keys.filter { family ->
            var new = found.getValue(family)
            if (family.rows in asTheyWere) new = new.filterTo(HashSet(), ::notFromBefore)
            val reconciled = family.rows.any(::movesReconciled)
            family.deleted = !reconciled && new.all { it.startsWith("account ") }
            // Then the payee that names the other account stays as it is too.
            family.transfer = family.transfer || new.any { it.startsWith(ONE_SIDE) }
            new.isNotEmpty() || reconciled
        }
    }

    /** A split total, or a transfer between two budget accounts, that had no category must not be given one. */
    fun takesNoCategory(id: String): Boolean {
        val row = after(id) ?: return false
        if (now(id)?.get("category") != null) return false
        val split = truthy(row["isParent"]) && lines(id).mapNotNull(after).any { !truthy(it["tombstone"]) }
        val other = (row["transferred_id"] as String?)?.let(after)
        return split || (other != null && listOf(row, other).none { accountIs(it["acct"], "offbudget") })
    }

    private fun family(start: String): UndoFamily {
        val rows = linkedSetOf<String>()
        var transfer = false
        val next = ArrayDeque(listOf(start))
        while (next.isNotEmpty()) {
            val id = next.removeFirst()
            if (!rows.add(id)) continue
            listOfNotNull(now(id), after(id)).forEach { row ->
                (row["transferred_id"] as String?)?.let {
                    transfer = true
                    next += it
                }
                (row["parent_id"] as String?)?.takeIf { truthy(row["isChild"]) }?.let { next += it }
            }
            next += lines(id)
        }
        return UndoFamily(rows, transfer)
    }

    private fun lines(parent: String): List<String> =
        db.query("SELECT id FROM transactions WHERE parent_id = ?", parent).map { it["id"] as String }

    /** What doesn't add up or match among the live rows of [family] in [view]. */
    private fun problems(
        view: View,
        family: Set<String>,
    ): Set<String> {
        val live = family.mapNotNull(view).filter { !truthy(it["tombstone"]) }
        return live.flatMapTo(mutableSetOf()) { row ->
            val id = row["id"] as String
            val lines = live.filter { truthy(it["isChild"]) && it["parent_id"] == id }
            val found = splitProblems(row, lines) + transferProblems(row, view) + lineProblems(row, view) + accountProblems(row)
            found.map { "$it $id" }
        }
    }

    private fun splitProblems(
        whole: Row,
        lines: List<Row>,
    ): List<String> {
        if (!truthy(whole["isParent"])) return emptyList()
        if (lines.isEmpty()) return if (whole["id"] in stopping) emptyList() else listOf("no lines")
        val differing = SHARED_WITH_LINES.filter { column -> lines.any { number(it[column]) != number(whole[column]) } }
        val total = lines.sumOf { number(it["amount"]) as Long? ?: 0L }
        return if (total == number(whole["amount"])) differing else differing + "total"
    }

    private fun lineProblems(
        line: Row,
        view: View,
    ): List<String> {
        if (!truthy(line["isChild"])) return emptyList()
        val whole = (line["parent_id"] as String?)?.let(view)
        val orphan = whole == null || truthy(whole["tombstone"]) || !truthy(whole["isParent"])
        return when {
            !orphan -> emptyList()
            truthy(whole?.get("tombstone")) -> listOf(HEADLESS)
            else -> listOf("orphan")
        }
    }

    /** Actual keeps each side's own date, so dates may differ. */
    private fun transferProblems(
        side: Row,
        view: View,
    ): List<String> {
        val id = side["transferred_id"] as String? ?: return db.unlinked(side)
        val other = view(id)?.takeIf { !truthy(it["tombstone"]) } ?: return listOf(ONE_SIDE)
        val found = mutableListOf<String>()
        if (number(side["amount"]) != (number(other["amount"]) as Long?)?.let { -it }) found += "sides"
        if (db.transferAccount(side["description"]) != other["acct"]) found += "payee"
        if (other["transferred_id"] != side["id"]) found += "link"
        return found
    }

    /** An account the change itself deleted comes back with the undo. */
    private fun accountProblems(row: Row): List<String> {
        val account = row["acct"]
        val returns = set.rows.any { it.dataset == "accounts" && it.row == account && it.deleted }
        return if (!returns && accountIs(account, "tombstone")) listOf("account") else emptyList()
    }

    /** Whether a figure of [id] would move although it was reconciled after the change being undone. */
    private fun movesReconciled(id: String): Boolean {
        val current = now(id)?.takeIf { truthy(it["reconciled"]) } ?: return false
        val restored = after(id) ?: return false
        val moves = RECONCILED_FIGURES.any { number(current[it]) != number(restored[it]) }
        val reconciledAt =
            db
                .first("SELECT MAX(timestamp) AS last FROM messages_crdt WHERE row = ? AND column = 'reconciled'", id)
                ?.get("last") as String?
        return moves && reconciledAt != null && reconciledAt > end
    }

    private fun accountIs(
        account: Any?,
        flag: String,
    ): Boolean = db.first("SELECT id FROM accounts WHERE id = ? AND $flag = 1", account) != null
}

private const val ONE_SIDE = "one side"

private const val HEADLESS = "headless"

/** A deleted account, or a split deleted by another change, would be new harm even to rows that come back as they were. */
private fun notFromBefore(problem: String) = problem.startsWith("account ") || problem.startsWith("$HEADLESS ")

private const val SHAPE =
    "SELECT id, acct, amount, date, cleared, reconciled, category, description, tombstone, isParent, isChild, parent_id, " +
        "transferred_id FROM transactions WHERE id = ?"

private val SHARED_WITH_LINES = listOf("acct", "date", "cleared", "reconciled")

private val RECONCILED_FIGURES = listOf("amount", "date", "acct", "cleared", "tombstone")

private fun ActualDatabase.transferAccount(payee: Any?): Any? =
    first(
        "SELECT transfer_acct FROM payees WHERE id = COALESCE((SELECT targetId FROM payee_mapping WHERE id = ?), ?)",
        payee,
        payee,
    )?.get("transfer_acct")

/** A payee that names an account makes a transfer, which needs its other side. */
private fun ActualDatabase.unlinked(side: Row): List<String> =
    if (!truthy(side["isParent"]) && transferAccount(side["description"]) != null) listOf(ONE_SIDE) else emptyList()

private fun number(value: Any?): Any? = (value as? Number)?.toLong() ?: value
