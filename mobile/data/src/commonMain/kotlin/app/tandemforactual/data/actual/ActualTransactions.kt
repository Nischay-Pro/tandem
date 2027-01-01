package app.tandemforactual.data.actual

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Actual's transaction mutations (`batchUpdateTransactions`) and transfer bookkeeping (`transfer.ts`). */
class ActualTransactions(
    private val writer: ActualWriter,
) {
    private val db get() = writer.db

    private val rules = ActualRuleEngine(writer.db, ::rulePayee)
    private var previewing = false

    internal fun runRules(transaction: Map<String, Any?>) = rules.run(transaction, writer::uuid)

    /**
     * Runs [block] with the budget's rules and payees loaded once for every transaction it adds. With [preview], a payee
     * a rule names is only remembered for the batch instead of being created.
     */
    internal fun <T> batchRules(
        preview: Boolean = false,
        block: () -> T,
    ): T {
        val outer = previewing
        previewing = outer || preview
        try {
            return rules.batch(block)
        } finally {
            previewing = outer
        }
    }

    private fun rulePayee(name: String): String =
        if (previewing) writer.uuid().also { rules.payeeAdded(name, it) } else insertPayee(name, writer.rowIds.payee(name))

    /** `db.insertPayee`: a payee and the mapping row that points it at itself. */
    fun insertPayee(
        name: String,
        id: String = writer.uuid(),
    ): String {
        writer.insert("payees", linkedMapOf("id" to id, "name" to name))
        writer.insert("payee_mapping", linkedMapOf("id" to id, "targetId" to id))
        rules.payeeAdded(name, id)
        return id
    }

    /**
     * `accounts/sync.addTransactions`: resolves payee names, runs the budget's rules, expands splits and inserts the
     * transactions, as Actual's API does for added and posted transactions. With [keepCategory] a category the caller
     * chose stays, and rules may only fill one in.
     */
    fun addTransactions(
        accountId: String,
        transactions: List<Map<String, Any?>>,
        runTransfers: Boolean,
        keepCategory: Boolean = false,
        runRules: Boolean = true,
    ): List<String> = batchRules { writer.batch { add(accountId, transactions, runTransfers, keepCategory, runRules) } }

    private fun add(
        accountId: String,
        transactions: List<Map<String, Any?>>,
        runTransfers: Boolean,
        keepCategory: Boolean,
        runRules: Boolean,
    ): List<String> {
        val batch = NewTransactions(accountId, keepCategory, runRules)
        transactions.forEach(batch::add)
        val added = batch.added
        val used = added.map { it["payee"] }.toSet()
        batch.payeesToCreate.values
            .filter { it.first in used }
            .forEach { (id, name) -> insertPayee(name, id) }
        val now = writer.nowMillis()
        added.forEachIndexed { index, t -> if (t["sort_order"] == null) t["sort_order"] = now - index * SORT_ORDER_STEP }
        return if (runTransfers) {
            batchUpdate(added = added)
        } else {
            added.map { insert(it) }
        }
    }

    private inner class NewTransactions(
        private val accountId: String,
        private val keepCategory: Boolean,
        private val applyRules: Boolean,
    ) {
        val payeesToCreate = LinkedHashMap<String, Pair<String, String>>()
        val added = mutableListOf<MutableMap<String, Any?>>()

        fun add(input: Map<String, Any?>) {
            require(input["date"] != null) { "`date` is required when adding a transaction" }
            val trans = LinkedHashMap(input - setOf("payee_name", "subtransactions"))
            val payeeName = (input["payee_name"] as String?)?.trim()?.ifEmpty { null }
            trans["imported_payee"] = ((trans["imported_payee"] as String?)?.ifEmpty { null } ?: payeeName)?.trim()
            trans["account"] = accountId
            if (trans["payee"] == null && payeeName != null) trans["payee"] = payeeId(payeeName)
            trans["category"] = trans["category"]
            @Suppress("UNCHECKED_CAST")
            val given = (input["subtransactions"] as List<Map<String, Any?>>?)?.map { it + ("account" to accountId) }
            val chosen = trans["category"]?.takeIf { keepCategory }
            val preSplitPayee = trans["payee"]
            val ruled =
                if (!applyRules) {
                    trans
                } else {
                    runRules(trans).let {
                        if (chosen == null) {
                            it
                        } else {
                            val cleaned = it - setOf("subtransactions", "is_parent", "error") + ("category" to chosen)
                            if (truthy(it["is_parent"]) && cleaned["payee"] == null && preSplitPayee != null) {
                                cleaned + ("payee" to preSplitPayee)
                            } else {
                                cleaned
                            }
                        }
                    }
                }
            val final = LinkedHashMap<String, Any?>()
            final["id"] = writer.uuid()
            final.putAll(ruled)
            final["account"] = accountId
            final["cleared"] = ruled["cleared"] ?: true
            if (!truthy(final["cleared"])) final.remove("reconciled")
            @Suppress("UNCHECKED_CAST")
            val ruledSplit = (final.remove("subtransactions") as List<Map<String, Any?>>?)?.map { it - "id" }
            val subtransactions = given?.takeIf { it.isNotEmpty() } ?: ruledSplit
            if (!subtransactions.isNullOrEmpty()) added += makeSplit(final, subtransactions) else added += final
        }

        private fun payeeId(name: String): String =
            payeesToCreate[name.lowercase()]?.first
                ?: rules.payeeByName(name)
                ?: writer.rowIds.payee(name).also { payeesToCreate[name.lowercase()] = it to name }
    }

    internal fun makeSplit(
        parent: Map<String, Any?>,
        subtransactions: List<Map<String, Any?>>,
    ): List<MutableMap<String, Any?>> {
        val children =
            subtransactions.mapIndexed { index, data ->
                linkedMapOf<String, Any?>("amount" to 0L).apply {
                    putAll(data)
                    this["sort_order"] = -index.toLong()
                    this["category"] = if (data.containsKey("category")) data["category"] else parent["category"]
                    this["payee"] = if (data.containsKey("payee")) data["payee"] else parent["payee"]
                    this["id"] = data["id"] ?: writer.rowIds.next(RowRole.LINE, "${parent["id"]}:$index")
                    this["account"] = parent["account"]
                    this["date"] = parent["date"]
                    this["cleared"] = parent["cleared"]
                    this["reconciled"] = parent["reconciled"]
                    this["starting_balance_flag"] = parent["starting_balance_flag"]
                    this["is_child"] = true
                    this["parent_id"] = parent["id"]
                    this["error"] = null
                }
            }
        val amount = (parent["amount"] as Number?)?.toLong() ?: 0L
        val total = children.sumOf { (it["amount"] as Number?)?.toLong() ?: 0L }
        val head =
            LinkedHashMap(parent).apply {
                this["is_parent"] = true
                this["error"] = splitError(amount - total)
            }
        return listOf(head) + children
    }

    /** A transaction row from `v_transactions_internal` in Actual's public field names. */
    fun get(id: String): Map<String, Any?>? =
        db.first("SELECT * FROM v_transactions_internal WHERE id = ?", id)?.let { row ->
            row.mapValues { (key, value) ->
                when (key) {
                    "date" -> (value as Number?)?.let { ActualMonths.dateString(it.toLong()) }
                    "is_parent", "is_child", "starting_balance_flag", "cleared", "reconciled", "tombstone" -> truthy(value)
                    else -> value
                }
            }
        }

    fun insert(transaction: Map<String, Any?>): String {
        val id = transaction["id"] as String? ?: writer.uuid()
        writer.insert("transactions", TransactionSchema.forInsert(transaction + ("id" to id), writer.nowMillis()) + ("id" to id))
        return id
    }

    fun update(
        id: String,
        fields: Map<String, Any?>,
    ) = writer.update("transactions", id, TransactionSchema.forUpdate(fields))

    fun batchUpdate(
        added: List<Map<String, Any?>> = emptyList(),
        updated: List<Map<String, Any?>> = emptyList(),
        deleted: List<String> = emptyList(),
        runTransfers: Boolean = true,
    ): List<String> =
        batchRules {
            writer.batch {
                val deletedIds = LinkedHashSet(deleted)
                if (deleted.isNotEmpty()) {
                    db
                        .query(
                            "SELECT id FROM v_transactions_internal WHERE ${linesOf(deleted.size)}",
                            *deleted.toTypedArray(),
                        ).forEach { deletedIds += it["id"] as String }
                }
                val accounts = db.query("SELECT * FROM accounts WHERE tombstone = 0").associateBy { it["id"] as String }
                val addedIds =
                    added.map { t ->
                        val offBudget = (accounts[t["account"]]?.get("offbudget") as Number?)?.toLong() == 1L
                        insert(if (truthy(t["is_parent"]) || offBudget) t + ("category" to null) else t)
                    }
                deletedIds.forEach { writer.delete("transactions", it) }
                updated.forEach { t ->
                    val id = t.getValue("id") as String
                    var fields = t - "id"
                    val account =
                        t["account"] ?: t["category"]?.let { db.first("SELECT acct FROM transactions WHERE id = ?", id)?.get("acct") }
                    if (account != null) {
                        val offBudget = (accounts[account]?.get("offbudget") as Number?)?.toLong() == 1L
                        if (truthy(t["is_parent"]) || offBudget) fields = fields + ("category" to null)
                    }
                    update(id, fields)
                }
                if (runTransfers) {
                    val transfers = ActualTransfers(writer, this)
                    addedIds.mapNotNull(::get).forEach(transfers::onInsert)
                    updated.mapNotNull { get(it.getValue("id") as String) }.forEach(transfers::onUpdate)
                    deletedIds.mapNotNull(::get).forEach(transfers::onDelete)
                }
                addedIds
            }
        }
}

/** What Actual keeps on a split whose parts leave [unassigned] of its amount, or null when they add up to it. */
internal fun splitError(unassigned: Long): String? =
    if (unassigned == 0L) {
        null
    } else {
        stringifyJson(
            JsonObject(
                mapOf(
                    "type" to JsonPrimitive("SplitTransactionError"),
                    "version" to JsonPrimitive(1),
                    "difference" to JsonPrimitive(unassigned),
                ),
            ),
        )
    }

/** The gap Actual leaves between the sort orders of transactions added together. */
internal const val SORT_ORDER_STEP = 1024L
