package app.tandemforactual.data.actual

import kotlinx.serialization.json.JsonObject

/** Deletes, edits and resplits of a transaction that is still there, merged three ways against its [base] snapshot. */
internal class TransactionEdits(
    private val writer: ActualWriter,
    private val transactions: ActualTransactions,
    private val checks: TransactionChecks,
) {
    private val db get() = writer.db

    fun delete(
        result: OperationResult,
        base: JsonObject,
        latest: JsonObject,
        actualId: String,
    ): OperationOutcome {
        if (!sameStructure(base, latest)) return result.conflict("delete-versus-edit", structuredConflicts(base, latest))
        val edited = EDIT_FIELDS.filter { !same(it, base.value(it), latest.value(it)) }
        if (edited.isNotEmpty()) return result.conflict("delete-versus-edit", edited)
        transactions.batchUpdate(updated = listOfNotNull(splitWithout(actualId, latest)), deleted = listOf(actualId))
        return result.committed()
    }

    /**
     * What deleting [part] makes of its split, as Actual does: still a split, with the amount no part has left to assign,
     * or one uncategorized transaction once no part is left. Null when it isn't part of a split.
     */
    private fun splitWithout(
        partId: String,
        part: JsonObject,
    ): Map<String, Any?>? {
        val parentId = part.value("parentId") as String?
        val parent = parentId?.let(transactions::get) ?: return null
        val left = db.query("SELECT amount FROM v_transactions WHERE ${linesOf(1)} AND id != ?", parentId, partId)
        val unassigned = parent.amount() - left.sumOf(Row::amount)
        val changes = if (left.isEmpty()) mapOf("is_parent" to false, "error" to null) else mapOf("error" to splitError(unassigned))
        return changes + ("id" to parentId)
    }

    fun update(
        result: OperationResult,
        patch: Map<String, Any?>,
        base: JsonObject,
        latest: JsonObject,
        actualId: String,
    ): OperationOutcome {
        if (!sameStructure(base, latest)) return result.conflict("same-field-edit", structuredConflicts(base, latest))
        if (base.value("isChild") == true && SPLIT_LINE_FIELDS.any { it in patch && !same(it, patch[it], base.value(it)) }) {
            return result.rejected("split-child-field-not-editable")
        }
        val (applicable, conflicts) = mergeEditFields(patch, base, latest)
        return when {
            conflicts.isNotEmpty() -> result.conflict("same-field-edit", conflicts.distinct())
            applicable.isEmpty() -> result.committed()
            else -> checks.validateUpdate(applicable, latest)?.let(result::rejected) ?: applyUpdate(result, applicable, latest, actualId)
        }
    }

    private fun applyUpdate(
        result: OperationResult,
        applicable: Map<String, Any?>,
        latest: JsonObject,
        actualId: String,
    ): OperationOutcome {
        val lines = if (latest.value("isParent") == true) lineUpdates(actualId, applicable, latest) else emptyList()
        transactions.batchUpdate(updated = listOf(applicable + ("id" to actualId)) + lines)
        return result.committed()
    }

    /**
     * Replaces a transaction's split lines in one go: lines naming an existing line's id update it, the rest are added,
     * and lines left out are removed. No lines turns the split back into one transaction in the patch's category. The
     * parent's amount, payee, category and notes may change alongside; a split changed elsewhere since is a conflict.
     */
    fun resplit(
        result: OperationResult,
        patch: JsonObject,
        base: JsonObject,
        latest: JsonObject,
        actualId: String,
    ): OperationOutcome {
        val others = JsonObject(patch - "subtransactions")
        if (!SPLIT_EDIT_FIELDS.containsAll(others.keys)) invalidRequest("a split edit may only change amount, payee, category and notes")
        return when {
            !sameStructure(
                base,
                latest,
            ) || splitLines(base) != splitLines(latest) -> result.conflict("same-field-edit", listOf("subtransactions"))

            latest.value("isChild") == true || latest.value("transferId") != null -> result.rejected("split-not-editable")

            else -> rewriteSplit(result, patch, others, base, latest, actualId)
        }
    }

    private fun rewriteSplit(
        result: OperationResult,
        patch: JsonObject,
        others: JsonObject,
        base: JsonObject,
        latest: JsonObject,
        actualId: String,
    ): OperationOutcome {
        val requested = if (others.isEmpty()) emptyMap() else parseFields(others)
        val (applicable, conflicts) = mergeEditFields(requested - "category", base, latest)
        if (conflicts.isNotEmpty()) return result.conflict("same-field-edit", listOf("subtransactions"))
        val amount = applicable["amount"] as Long? ?: latest.value("amount") as Long
        val lines = checkNotNull(parseSplit(patch, amount, allowIds = true))
        val existing = latest.splitLineIds().toSet()
        val issue =
            checks.validateUpdate(applicable, latest)
                ?: checks.splitIssue(lines)
                ?: "split-line-not-found".takeIf { lines.any { it["id"] != null && it["id"] !in existing } }
        return when {
            issue != null -> result.rejected(issue)
            lines.isEmpty() -> unsplit(result, applicable, requested["category"] as String?, existing, actualId)
            else -> writeSplit(result, lines, applicable, latest, existing, actualId)
        }
    }

    private fun unsplit(
        result: OperationResult,
        applicable: Map<String, Any?>,
        category: String?,
        existing: Set<String>,
        actualId: String,
    ): OperationOutcome {
        val issue = category?.let(checks::categoryIssue)
        if (issue != null) return result.rejected(issue)
        val parent =
            LinkedHashMap(applicable) + linkedMapOf("id" to actualId, "is_parent" to false, "category" to category) +
                db.clearedSplitError(actualId)
        transactions.batchUpdate(updated = listOf(parent), deleted = existing.toList())
        return result.committed()
    }

    private fun writeSplit(
        result: OperationResult,
        lines: List<Map<String, Any?>>,
        applicable: Map<String, Any?>,
        latest: JsonObject,
        existing: Set<String>,
        actualId: String,
    ): OperationOutcome {
        val parent =
            LinkedHashMap(applicable) + linkedMapOf("id" to actualId, "is_parent" to true, "category" to null) +
                db.clearedSplitError(actualId)
        val (added, updated) = splitLineWrites(lines, parent, applicable, latest, actualId)
        transactions.batchUpdate(
            added = added,
            updated = updated,
            deleted = (existing - lines.mapNotNull { it["id"] as String? }.toSet()).toList(),
        )
        return result.committed()
    }

    /** The new and changed rows for a resplit's [lines], with what each kept line takes from its parent. */
    private fun splitLineWrites(
        lines: List<Map<String, Any?>>,
        parent: Map<String, Any?>,
        applicable: Map<String, Any?>,
        latest: JsonObject,
        actualId: String,
    ): Pair<List<Map<String, Any?>>, List<Map<String, Any?>>> {
        val payee = if ("payee" in applicable) applicable["payee"] else latest.value("payee")
        val following = lineUpdates(actualId, applicable, latest).associateBy { it["id"] }
        val added = mutableListOf<Map<String, Any?>>()
        val updated = mutableListOf(parent)
        lines.forEachIndexed { index, line ->
            val fields =
                mapOf(
                    "amount" to line["amount"],
                    "category" to line["category"],
                    "notes" to line["notes"],
                    "sort_order" to -index.toLong(),
                )
            val id = line["id"] as String?
            if (id != null) {
                updated += fields + following[id].orEmpty() + ("id" to id)
            } else {
                added +=
                    fields +
                    mapOf(
                        "id" to writer.rowIds.next(RowRole.LINE, "$actualId:$index"),
                        "payee" to payee,
                        "account" to latest.value("account"),
                        "date" to latest.value("date"),
                        "cleared" to latest.value("cleared"),
                        "reconciled" to latest.value("reconciled"),
                        "is_child" to true,
                        "parent_id" to actualId,
                    )
            }
        }
        return added to updated
    }

    /**
     * What a split's lines take from a change to their parent, as Actual does: its account, date and cleared and
     * reconciled flags, and its payee on lines that shared the old one.
     */
    private fun lineUpdates(
        parentId: String,
        changes: Map<String, Any?>,
        latest: JsonObject,
    ): List<Map<String, Any?>> {
        val inherited = changes.filterKeys { it in SPLIT_LINE_FIELDS }
        if (inherited.isEmpty() && "payee" !in changes) return emptyList()
        val oldPayee = latest.value("payee")
        return db.query("SELECT id, payee FROM v_transactions WHERE ${linesOf(1)}", parentId).map { line ->
            val payee = if ("payee" in changes && line["payee"] == oldPayee) mapOf("payee" to changes["payee"]) else emptyMap()
            inherited + payee + ("id" to line["id"])
        }
    }
}

/** Drops the amount left to assign that Actual keeps on the split [id], if it has one, as its lines now add up. */
private fun ActualDatabase.clearedSplitError(id: String): Map<String, Any?> =
    query("SELECT id FROM transactions WHERE id = ? AND error IS NOT NULL", id).associate { "error" to null }

private fun Row.amount(): Long = (this["amount"] as Number?)?.toLong() ?: 0L

private val SPLIT_EDIT_FIELDS = setOf("amount", "payee", "category", "notes")

private val SPLIT_LINE_FIELDS = setOf("account", "date", "cleared", "reconciled")
