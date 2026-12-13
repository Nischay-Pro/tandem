package app.tandemforactual.data.actual

import kotlinx.serialization.json.JsonObject

/** What the rule engine reads from a budget: its rules, schedules and payees, and transactions as rules see them. */
internal class BudgetRuleSource(
    private val db: ActualDatabase,
) {
    /** The budget's live rules as Actual loads them, with merged payees and categories mapped to what replaced them. */
    fun loadedRules(): List<JsonObject> {
        val mappings =
            (
                db.query("SELECT id, transferId AS target FROM category_mapping") +
                    db.query("SELECT id, targetId AS target FROM payee_mapping")
            ).mapNotNull { row -> (row["target"] as String?)?.let { row["id"] as String to it } }
                .toMap()
        return ActualRules.load(
            db.query("SELECT * FROM rules WHERE conditions IS NOT NULL AND actions IS NOT NULL AND tombstone = 0"),
            mappings,
        )
    }

    /** The rules the engine can read, unranked. */
    fun rules(): List<EngineRule> = loadedRules().mapNotNull { json -> runCatching { EngineRule.parse(json) }.getOrNull() }

    fun schedules(): List<Row> = db.query("SELECT id, rule, completed, tombstone FROM schedules")

    fun payees(): List<Row> = db.query("SELECT id, name FROM payees WHERE tombstone = 0")

    /** The newest [limit] transactions that aren't split parents, in the fields rules read. */
    fun recent(limit: Int): Sequence<Map<String, Any?>> =
        db
            .query("SELECT * FROM v_transactions WHERE is_parent = 0 ORDER BY date DESC, sort_order DESC LIMIT $limit")
            .asSequence()
            .map { row ->
                mapOf(
                    "id" to row["id"],
                    "date" to ActualDates.fromInt((row["date"] as Number).toLong()),
                    "amount" to row["amount"],
                    "payee" to row["payee"],
                    "account" to row["account"],
                    "category" to row["category"],
                    "notes" to row["notes"],
                    "imported_payee" to row["imported_payee"],
                    "cleared" to row["cleared"],
                    "reconciled" to row["reconciled"],
                )
            }

    /** [transaction] with the payee, account and category details rule conditions look at. */
    fun prepare(transaction: Map<String, Any?>): Map<String, Any?> {
        val prepared = LinkedHashMap(transaction)
        (transaction["payee"] as String?)?.let { payee ->
            db.first("SELECT name FROM payees WHERE id = ?", payee)?.let { prepared["payee_name"] = it["name"] }
        }
        prepared["balance"] = 0L
        (transaction["account"] as String?)?.let { account ->
            val row = db.first("SELECT * FROM accounts WHERE id = ?", account)
            prepared["_account"] = row
            prepared["_account_name"] = row?.get("name") ?: ""
        }
        (transaction["category"] as String?)?.let { category ->
            db.first("SELECT name, cat_group FROM categories WHERE id = ?", category)?.let {
                prepared["_category_name"] = it["name"]
                prepared["category_group"] = it["cat_group"]
            }
        }
        return prepared
    }

    /** [transaction] with the group of its new [category], or without one when it has no category. */
    fun withCategoryGroup(
        transaction: Map<String, Any?>,
        category: String?,
    ): Map<String, Any?> =
        LinkedHashMap(transaction).apply {
            if (category != null) {
                this["category_group"] = db.first("SELECT cat_group FROM categories WHERE id = ?", category)?.get("cat_group")
            } else {
                remove("category_group")
            }
        }
}

/**
 * Which rules a run considers: posting a scheduled transaction runs its schedule's rule and skips other schedules' rules,
 * and any other transaction skips the rules of completed schedules.
 */
internal class ScheduleScope(
    schedules: List<Row>,
    scheduleId: String?,
) {
    private val scheduleRule = scheduleId?.let { id -> schedules.firstOrNull { it["id"] == id }?.get("rule") as String? }
    private val otherScheduleRules = schedules.mapNotNull { it["rule"] as String? }.filter { it != scheduleRule }.toSet()
    private val completedRules =
        schedules
            .filter { (it["completed"] as Number?)?.toDouble() == 1.0 && (it["tombstone"] as Number?)?.toDouble() == 0.0 }
            .mapNotNull { it["rule"] as String? }
            .toSet()

    fun considers(rule: EngineRule): Boolean = if (scheduleRule != null) rule.id !in otherScheduleRules else rule.id !in completedRules

    /** Whether a considered [rule] runs: the schedule's own rule always does, any other when it [matches]. */
    fun runs(
        rule: EngineRule,
        matches: () -> Boolean,
    ): Boolean = (scheduleRule != null && rule.id == scheduleRule) || matches()
}
