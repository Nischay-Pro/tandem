package app.tandemforactual.data.actual

import app.tandemforactual.data.store.markUnreviewed

/** One statement row, as `transactions-import` takes it. */
data class ImportRow(
    val date: String,
    val amount: Long,
    val payeeName: String?,
    val notes: String? = null,
    val importedId: String? = null,
    val category: String? = null,
    val cleared: Boolean? = null,
    val rawSyncedData: String? = null,
    val matchId: String? = null,
    /** The amount as the file wrote it, before any reversal of its signs. */
    val fileAmount: Long = amount,
)

/** An account transaction a statement row can be paired with. */
data class LedgerTransaction(
    val id: String,
    val date: String,
    val amount: Long,
    val payeeName: String?,
    val importedPayee: String?,
    val notes: String?,
    val importedId: String?,
    val cleared: Boolean,
    val reconciled: Boolean,
    val bankSynced: Boolean,
    /** The row this device last read it from, or null when there was none or the import was undone, which unclears it. */
    val fileDate: String?,
    val fileAmount: Long?,
    val filePayee: String?,
)

enum class ImportOutcome { ADD, UPDATE, UNCHANGED, RECONCILED }

data class ImportResult(
    val added: List<String>,
    val updated: List<String>,
    /** What happens to each row, in input order. */
    val outcomes: List<ImportOutcome>,
    /** The transaction each row became or matched, reconciled ones included. */
    val rows: List<FileRow>,
)

/**
 * Actual's `reconcileTransactions`: rows already imported (same `imported_id`) update their match; otherwise a
 * transaction with the same amount within seven days is matched, preferring one with the same payee, then the closest
 * date. Matches never change reconciled transactions, and anything unmatched is added after running the budget's rules.
 */
class ActualImport(
    private val writer: ActualWriter,
) {
    private val db get() = writer.db
    private val transactions = ActualTransactions(writer)

    fun reconcile(
        accountId: String,
        rows: List<ImportRow>,
        preview: Boolean = false,
        titleCasePayees: Boolean = true,
        defaultCleared: Boolean = true,
        reimportDeleted: Boolean = true,
        strictIdChecking: Boolean = true,
        updateDates: Boolean = false,
        bankSync: Boolean = false,
        reviewed: Boolean = false,
        tagNewForReview: Boolean = false,
        runRules: Boolean = true,
    ): ImportResult {
        val payees = ImportPayees(titleCasePayees)
        val matched = HashSet<String>()
        val exactParents = HashSet<String>()
        val matching = ImportMatching(reimportDeleted, strictIdChecking, reviewed, runRules)
        val steps =
            transactions.batchRules(preview) {
                rows.mapIndexed { place, given ->
                    // Sent again to a copy that has the first send, a row matches what that added.
                    val row = given.copy(matchId = given.matchId ?: writer.rowIds.imported(place))
                    val (payeeName, payee) = payees.resolve(row.payeeName)
                    importStep(accountId, row, payeeName, payee, matched, matching)
                        .also { step ->
                            step.match?.takeIf { bankSync && truthy(it["is_parent"]) }?.let { exactParents += it["id"] as String }
                        }
                }
            }
        matchFuzzy(steps, matched, exactParents)
        val changes = ImportChanges(ImportOptions(defaultCleared, updateDates, reviewed, tagNewForReview))
        val outcomes = steps.mapIndexed(changes::outcome)
        val added = changes.addedIds.iterator()
        val read =
            rows.indices.mapNotNull { index ->
                val id = if (outcomes[index] == ImportOutcome.ADD) added.next() else steps[index].match?.get("id") as String?
                id?.let { FileRow(it, rows[index].date, rows[index].fileAmount, rows[index].payeeName) }
            }
        val sorted = changes.sortedAdded(writer.nowMillis())
        if (!preview) save(sorted, changes.updated, payees.toCreate)
        return ImportResult(changes.addedIds, changes.updated.map { it["id"] as String }, outcomes, read)
    }

    private fun save(
        added: List<Map<String, Any?>>,
        updated: List<Map<String, Any?>>,
        payeesToCreate: Map<String, Pair<String, String>>,
    ) {
        writer.batch {
            val used = (added + updated).map { it["payee"] }.toSet()
            payeesToCreate.values.filter { it.first in used }.forEach { (id, name) -> transactions.insertPayee(name, id) }
            transactions.batchUpdate(added = added, updated = updated)
        }
    }

    private inner class ImportPayees(
        private val titleCasing: Boolean,
    ) {
        val toCreate = LinkedHashMap<String, Pair<String, String>>()
        private val byName =
            db.query("SELECT id, name FROM payees WHERE tombstone = 0").associate {
                (it["name"] as String?).orEmpty().lowercase() to
                    it["id"] as String
            }

        fun resolve(raw: String?): Pair<String?, String?> {
            val name =
                raw
                    ?.trim()
                    ?.ifEmpty { null }
                    ?.let { if (titleCasing) titleCase(it) else it }
            val id =
                name?.let {
                    toCreate[it.lowercase()]?.first ?: byName[it.lowercase()]
                        ?: writer.rowIds.payee(it).also { id -> toCreate[it.lowercase()] = id to it }
                }
            return name to id
        }
    }

    private class ImportOptions(
        val defaultCleared: Boolean,
        val updateDates: Boolean,
        val reviewed: Boolean,
        val tagNewForReview: Boolean,
    )

    private inner class ImportChanges(
        private val options: ImportOptions,
    ) {
        private val added = mutableListOf<Map<String, Any?>>()
        val addedIds = mutableListOf<String>()
        val updated = mutableListOf<Map<String, Any?>>()

        fun outcome(
            place: Int,
            step: Step,
        ): ImportOutcome {
            val match = step.match
            val trans = step.trans
            return when {
                match == null && (truthy(trans["tombstone"]) || step.missing) -> {
                    ImportOutcome.UNCHANGED
                }

                match == null -> {
                    val tagged = if (options.tagNewForReview) trans + ("notes" to markUnreviewed(trans["notes"] as String?)) else trans
                    val rows = newRows(place, tagged, options.defaultCleared)
                    addedIds += rows.first()["id"] as String
                    added += rows
                    ImportOutcome.ADD
                }

                truthy(match["reconciled"]) -> {
                    ImportOutcome.RECONCILED
                }

                else -> {
                    updateMatch(match, trans, options.updateDates, options.reviewed, updated)
                }
            }
        }

        fun sortedAdded(now: Long): List<Map<String, Any?>> =
            added.mapIndexed { index, t -> t + ("sort_order" to (t["sort_order"] ?: (now - index * SORT_ORDER_STEP))) }
    }

    /** Actual's two fuzzy passes: first a candidate with the same payee, then any unmatched candidate. */
    private fun matchFuzzy(
        steps: List<Step>,
        matched: MutableSet<String>,
        exactParents: Set<String>,
    ) {
        for (pass in 0..1) {
            for (step in steps) {
                if (step.match != null) continue
                step.match =
                    step.fuzzy.firstOrNull {
                        (it["id"] as String) !in matched &&
                            (it["parent_id"] as String?) !in exactParents &&
                            (pass == 1 || it["payee"] == step.trans["payee"])
                    }
                step.match?.let { matched += it["id"] as String }
            }
        }
    }

    /** A new row, or a split parent and its children when a rule split it, as `addTransactions` writes them. */
    private fun newRows(
        place: Int,
        trans: Map<String, Any?>,
        defaultCleared: Boolean,
    ): List<Map<String, Any?>> {
        val id = writer.rowIds.next(RowRole.IMPORTED, "$place")
        val row = trans - "subtransactions" + mapOf("id" to id, "cleared" to (trans["cleared"] ?: defaultCleared))

        @Suppress("UNCHECKED_CAST")
        val split = (trans["subtransactions"] as List<Map<String, Any?>>?)?.map { it - "id" }
        return if (split.isNullOrEmpty()) listOf(row) else transactions.makeSplit(row, split)
    }

    private class Step(
        val trans: Map<String, Any?>,
        var match: Row?,
        val fuzzy: List<Row>,
        val missing: Boolean = false,
    )

    private class ImportMatching(
        val reimportDeleted: Boolean,
        val strictIdChecking: Boolean,
        val reviewed: Boolean,
        val runRules: Boolean,
    )

    /** The account's transactions between two dates, split children excluded, with their payee names. */
    fun ledger(
        accountId: String,
        from: String,
        to: String,
    ): List<LedgerTransaction> {
        TandemFileImports(db)
        return db
            .query(
                "SELECT t.*, p.name AS payee_name, f.date AS file_date, f.amount AS file_amount, f.payee AS file_payee " +
                    "FROM v_transactions t " +
                    "LEFT JOIN payees p ON p.id = t.payee " +
                    "LEFT JOIN tandem_file_imports f ON f.id = t.id AND (t.cleared = 1 OR t.reconciled = 1) " +
                    "WHERE t.account = ? AND t.is_child = 0 AND t.date >= ? AND t.date <= ? ORDER BY t.date, t.id",
                accountId,
                ActualDates.toInt(from),
                ActualDates.toInt(to),
            ).map { row ->
                LedgerTransaction(
                    id = row["id"] as String,
                    date = ActualDates.fromInt((row["date"] as Number).toLong()),
                    amount = (row["amount"] as Number).toLong(),
                    payeeName = row["payee_name"] as String?,
                    importedPayee = row["imported_payee"] as String?,
                    notes = row["notes"] as String?,
                    importedId = row["imported_id"] as String?,
                    cleared = truthy(row["cleared"]),
                    reconciled = truthy(row["reconciled"]),
                    bankSynced = row["raw_synced_data"] != null,
                    fileDate = row["file_date"] as String?,
                    fileAmount = (row["file_amount"] as Number?)?.toLong(),
                    filePayee = row["file_payee"] as String?,
                )
            }
    }

    /** Runs the budget's rules on [row] and finds its exact match by imported id, or the fuzzy candidates. */
    private fun importStep(
        accountId: String,
        row: ImportRow,
        payeeName: String?,
        payee: String?,
        matched: MutableSet<String>,
        matching: ImportMatching,
    ): Step {
        val raw =
            linkedMapOf(
                "date" to row.date,
                "amount" to row.amount,
                "payee" to payee,
                "account" to accountId,
                "notes" to row.notes,
                "imported_id" to row.importedId,
                "imported_payee" to payeeName,
                "category" to row.category,
                "cleared" to row.cleared,
            ).apply { row.rawSyncedData?.let { put("raw_synced_data", it) } }
        val trans = if (matching.runRules) transactions.runRules(raw) else raw
        if (matching.reviewed) {
            val chosen = row.matchId?.let { db.first("SELECT * FROM v_transactions WHERE id = ? AND account = ?", it, accountId) }
            chosen?.let { matched += it["id"] as String }
            return Step(trans, chosen, emptyList(), missing = row.matchId != null && chosen == null)
        }
        var match: Row? = null
        var fuzzy = emptyList<Row>()
        val importedId = trans["imported_id"] as String?
        if (importedId != null) {
            match =
                db.first(
                    "SELECT * FROM ${if (matching.reimportDeleted) "v_transactions" else "v_transactions_internal"} WHERE imported_id = ? AND account = ?",
                    importedId,
                    accountId,
                )
            match?.let { matched += it["id"] as String }
        }
        if (match == null) fuzzy = fuzzyCandidates(accountId, row, trans, importedId, matching.strictIdChecking)
        return Step(trans, match, fuzzy)
    }

    private fun fuzzyCandidates(
        accountId: String,
        row: ImportRow,
        trans: Map<String, Any?>,
        importedId: String?,
        strictIdChecking: Boolean,
    ): List<Row> {
        val date = ActualDates.toInt(row.date)
        return db
            .query(
                "SELECT * FROM v_transactions WHERE date >= ? AND date <= ? AND amount = ? AND account = ?",
                ActualDates.toInt(ActualDates.addDays(row.date, -MATCH_WINDOW_DAYS)),
                ActualDates.toInt(ActualDates.addDays(row.date, MATCH_WINDOW_DAYS)),
                trans["amount"] as Long,
                accountId,
            ).filter { !strictIdChecking || importedId == null || bankId(it["imported_id"]) == null }
            .sortedWith(
                compareBy<Row> {
                    kotlin.math.abs(
                        (it["date"] as Number).toLong().let(ActualDates::dayNumber) - ActualDates.dayNumber(date),
                    )
                }.thenBy { if (bankId(it["imported_id"]) != null) 1 else 0 },
            )
    }

    /** Merges an imported row into its unreconciled [match], queuing the changes (and split children's) in [updated]. */
    private fun updateMatch(
        match: Row,
        trans: Map<String, Any?>,
        updateDates: Boolean,
        keepImportedId: Boolean,
        updated: MutableList<Map<String, Any?>>,
    ): ImportOutcome {
        val updates = mergedFields(match, trans, updateDates, keepImportedId)
        val existing = currentFields(match)
        if (updates.none { (key, value) -> existing[key] != value }) return ImportOutcome.UNCHANGED
        updated += updates + ("id" to match["id"])
        val clearedChanged = existing["cleared"] != updates["cleared"]
        val dateChanged = updates.containsKey("date") && existing["date"] != updates["date"]
        if (truthy(match["is_parent"]) && (clearedChanged || dateChanged)) {
            db.query("SELECT id FROM v_transactions WHERE ${linesOf(1)}", match["id"]).forEach {
                updated +=
                    buildMap {
                        put("id", it["id"])
                        if (clearedChanged) put("cleared", updates["cleared"])
                        if (dateChanged) put("date", updates["date"])
                    }
            }
        }
        return ImportOutcome.UPDATE
    }

    /** The fields an import writes to its match: the match's own values win, the imported row fills the gaps. */
    private fun mergedFields(
        match: Row,
        trans: Map<String, Any?>,
        updateDates: Boolean,
        keepImportedId: Boolean,
    ): Map<String, Any?> =
        linkedMapOf(
            "imported_id" to
                (bankId(match["imported_id"]).takeIf { keepImportedId } ?: trans["imported_id"] ?: match["imported_id"]),
            "payee" to (match["payee"] ?: trans["payee"]),
            "category" to (match["category"] ?: trans["category"]),
            "imported_payee" to trans["imported_payee"],
            "notes" to (match["notes"] ?: trans["notes"]),
            "cleared" to (truthy(match["cleared"]) || truthy(trans["cleared"])),
        ).apply {
            (match["raw_synced_data"] ?: trans["raw_synced_data"])?.let { put("raw_synced_data", it) }
            if (updateDates) put("date", trans["date"] as String)
        }

    private fun currentFields(match: Row): Map<String, Any?> =
        mapOf(
            "imported_id" to match["imported_id"],
            "payee" to match["payee"],
            "category" to match["category"],
            "imported_payee" to match["imported_payee"],
            "notes" to match["notes"],
            "cleared" to truthy(match["cleared"]),
            "raw_synced_data" to match["raw_synced_data"],
            "date" to (match["date"] as Number?)?.let { ActualDates.fromInt(it.toLong()) },
        )

    companion object {
        private val lowerCase =
            (
                "for and nor but or yet so a an the aboard about above across after against along amid among anti around as at " +
                    "before behind below beneath beside besides between beyond but by concerning considering despite down during " +
                    "except excepting excluding following for from in inside into like minus near of off on onto opposite over past " +
                    "per plus regarding round save since than through to toward towards under underneath unlike until up upon " +
                    "versus via with within without"
            ).split(' ').toSet()
        private val specials =
            listOf(
                "CLI",
                "API",
                "HTTP",
                "HTTPS",
                "JSX",
                "DNS",
                "URL",
                "CI",
                "CDN",
                "GitHub",
                "CSS",
                "JS",
                "JavaScript",
                "TypeScript",
                "HTML",
                "WordPress",
                "Next.js",
                "Node.js",
            )
        private const val CHAR = """[\p{L}\p{N}]"""
        private val word = Regex("""(?:(?:(\s?(?:^|[.()!?;:"-])\s*)($CHAR))|($CHAR))($CHAR*[’']*$CHAR*)""")

        /** Actual's `title`: capitalises words but keeps short joining words lowercase unless they start a phrase. */
        fun titleCase(text: String): String {
            var result =
                word.replace(text.lowercase()) { m ->
                    val whole = m.value
                    val lead = m.groups[1]?.value.orEmpty()
                    val forced = m.groups[2]?.value
                    val lower = m.groups[3]?.value
                    val rest = m.groups[4]?.value.orEmpty()
                    val parsed =
                        when {
                            whole[0].isWhitespace() -> whole.substring(1)
                            whole[0] == '(' || whole[0] == ')' -> return@replace whole
                            else -> whole
                        }
                    if (forced == null && lowerCase.contains(lower + rest)) parsed else lead + (lower ?: forced)!!.uppercase() + rest
                }
            for (special in specials) result = result.replace(Regex("\\b${Regex.escape(special)}\\b", RegexOption.IGNORE_CASE), special)
            return result
        }
    }
}

private const val MATCH_WINDOW_DAYS = 7

private fun bankId(importedId: Any?): String? = bankImportedId(importedId as String?)
