package app.tandemforactual.data.actual

import kotlinx.serialization.json.JsonObject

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

    fun rules(): List<EngineRule> = engineRules(loadedRules(), db.rule)

    fun schedules(): List<Row> = db.query("SELECT id, rule, completed, tombstone FROM schedules")

    fun payees(): List<Row> = db.query("SELECT id, name FROM payees WHERE tombstone = 0")

    /** With [splitNotes], each part of a split also carries the split's note. */
    fun recent(
        limit: Int,
        splitNotes: Boolean,
    ): Sequence<Map<String, Any?>> =
        db
            .query(
                "SELECT t.*, p.notes AS split_notes FROM v_transactions t LEFT JOIN transactions p ON p.id = t.parent_id " +
                    "WHERE t.is_parent = 0 ORDER BY t.date DESC, t.sort_order DESC LIMIT $limit",
            ).asSequence()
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
                    SPLIT_NOTE_FIELD to row["split_notes"].takeIf { splitNotes },
                )
            }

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
        prepared[ACCOUNT_GROUP_FIELD] = (prepared["_account"] as Map<*, *>?)?.get("account_group_id")
        (transaction["category"] as String?)?.let { category ->
            db.first("SELECT name, cat_group FROM categories WHERE id = ?", category)?.let {
                prepared["_category_name"] = it["name"]
                prepared["category_group"] = it["cat_group"]
            }
        }
        return prepared
    }

    fun withAccountGroup(
        transaction: Map<String, Any?>,
        account: String?,
    ): Map<String, Any?> {
        val group = account?.let { db.first("SELECT account_group_id FROM accounts WHERE id = ?", it)?.get("account_group_id") }
        return transaction + (ACCOUNT_GROUP_FIELD to group)
    }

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

/** The rules the engine can read among [loaded] rules, as Actual loads them; one it can't read is left out. */
internal fun engineRules(
    loaded: List<JsonObject>,
    shortMonths: ShortMonths?,
): List<EngineRule> = loaded.mapNotNull { json -> runCatching { EngineRule.parse(json, shortMonths) }.getOrNull() }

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

    fun runs(
        rule: EngineRule,
        matches: () -> Boolean,
    ): Boolean = (scheduleRule != null && rule.id == scheduleRule) || matches()
}
