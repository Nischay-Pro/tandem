package app.tandemforactual.data.actual

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray

private const val LINE_QUERY = "SELECT id, category FROM v_transactions WHERE parent_id = ? AND is_parent = 0 AND category IS NOT NULL"

/** The synced preference that turns learning off for the whole budget; learning is on unless it is `false`. */
const val LEARN_CATEGORIES_PREFERENCE = "learn-categories"

/**
 * Actual's `updateCategoryRules`: after entries are saved, a payee whose newest entries mostly share one category gets
 * a rule "payee is X, set category" with that category.
 */
internal class CategoryLearning(
    private val writer: ActualWriter,
) {
    private val db get() = writer.db

    private val switches = CategoryLearningSwitches(writer)

    /**
     * Learns from the entries a save of [rowId] gave a category: the entry itself, or of a split only the lines whose
     * category the save sent, the new ones counting as sent.
     */
    fun categoriesBefore(rowId: String): Map<String, String?> =
        db.query("SELECT id, category FROM v_transactions WHERE id = ? OR parent_id = ?", rowId, rowId).associate {
            it["id"] as String to it["category"] as String?
        }

    fun learnFromSave(
        rowId: String,
        sent: JsonObject,
        before: Map<String, String?>,
    ) {
        val sentLines = (sent["subtransactions"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        val lines = sentLines.filter { it.givesCategory() }
        val given = lines.mapNotNull { it.text("id") }.toSet()
        val known = sentLines.mapNotNull { it.text("id") }.toSet()
        val addsLine = lines.any { it.text("id") == null }
        val changed =
            if (sent.givesCategory()) {
                db.query("SELECT id, category FROM v_transactions WHERE id = ? AND is_parent = 0 AND category IS NOT NULL", rowId)
            } else {
                val rows = db.query(LINE_QUERY, rowId)
                rows.filter { it["id"] in given || (addsLine && it["id"] !in known) }
            }
        learn(changed.filter { it["category"] != before[it["id"]] }.mapTo(mutableSetOf()) { it["id"] as String })
    }

    /** Learns from [changedIds], the entries just saved with a category. */
    fun learn(changedIds: Set<String>) {
        if (changedIds.isEmpty() || !switches.enabled()) return
        val changed = changedIds.mapNotNull { id -> db.first("SELECT id, payee, date FROM v_transactions WHERE id = ?", id) }
        val oldest = changed.minOfOrNull { (it["date"] as Number).toLong() } ?: return
        val from = ActualDates.toInt(ActualDates.addDays(ActualDates.fromInt(oldest), -WINDOW_DAYS))
        val to = ActualDates.toInt(ActualDates.addDays(todayIso(), WINDOW_DAYS))
        val payees = changed.mapNotNull { it["payee"] as String? }.toSet()
        val learned =
            payees.mapNotNull { payee ->
                val newest = newestEntries(payee, from, to)
                probableCategory(newest.map { it["category"] as String? })
                    ?.takeIf { newest.any { entry -> entry["id"] in changedIds } }
                    ?.let { payee to it }
            }
        if (learned.isNotEmpty()) setRules(learned, BudgetRuleSource(db).loadedRules())
    }

    private fun todayIso(): String = isoMillis(writer.nowMillis()).substringBefore('T')

    private fun newestEntries(
        payee: String,
        from: Long,
        to: Long,
    ): List<Row> =
        db.query(
            "SELECT t.id, t.category FROM v_transactions t " +
                "LEFT JOIN accounts a ON a.id = t.account LEFT JOIN payees p ON p.id = t.payee " +
                "WHERE t.payee = ? AND t.date >= ? AND t.date <= ? AND t.is_parent = 0 AND a.closed = 0 AND p.learn_categories = 1 " +
                "ORDER BY t.date DESC, t.starting_balance_flag, t.sort_order DESC, t.id LIMIT $NEWEST_ENTRIES",
            payee,
            from,
            to,
        )

    private fun setRules(
        learned: List<Pair<String, String>>,
        rules: List<JsonObject>,
    ) {
        learned.forEach { (payee, category) ->
            val setters = rules.filter { it.setsCategoryFor(payee) }
            when {
                setters.isNotEmpty() -> setters.forEach { rule -> updateRule(rule, category) }
                rules.none { it.setsCategoryFor(payee, category, oneOf = true) } -> insertRule(payee, category)
            }
        }
    }

    private fun updateRule(
        rule: JsonObject,
        category: String,
    ) {
        val action = rule.getValue("actions").jsonArray.first() as JsonObject
        if ((action["value"] as? JsonPrimitive)?.contentOrNull == category) return
        val actions = JsonArray(listOf(JsonObject(action + ("value" to JsonPrimitive(category)))))
        writer.update(
            "rules",
            (rule.getValue("id") as JsonPrimitive).content,
            linkedMapOf(
                "stage" to rule.text("stage"),
                "conditions_op" to (rule.text("conditionsOp") ?: "and"),
                "conditions" to RuleWire.internal(rule.getValue("conditions").jsonArray),
                "actions" to RuleWire.internal(actions),
            ),
        )
    }

    private fun insertRule(
        payee: String,
        category: String,
    ) {
        val condition = JsonObject(mapOf("op" to text("is"), "field" to text("payee"), "value" to text(payee), "type" to text("id")))
        val action = JsonObject(mapOf("op" to text("set"), "field" to text("category"), "value" to text(category), "type" to text("id")))
        writer.insert(
            "rules",
            linkedMapOf(
                "stage" to null,
                "conditions_op" to "and",
                "conditions" to RuleWire.internal(JsonArray(listOf(condition))),
                "actions" to RuleWire.internal(JsonArray(listOf(action))),
                "tombstone" to 0L,
            ),
        )
    }
}

/**
 * Actual's `getProbableCategory`: the category of the newest entry when at least three of [categories] share it. The
 * first entry with the highest count wins, and a newest entry without a category learns nothing.
 */
internal fun probableCategory(categories: List<String?>): String? {
    categories.firstOrNull() ?: return null
    val winner = categories.filterNotNull().maxByOrNull { category -> categories.count { it == category } }
    return winner?.takeIf { categories.count { it == winner } >= MIN_AGREEING_ENTRIES }
}

private fun JsonObject.setsCategoryFor(
    payee: String,
    category: String? = null,
    oneOf: Boolean = false,
): Boolean {
    val condition = getValue("conditions").jsonArray.singleOrNull() as? JsonObject ?: return false
    val action = getValue("actions").jsonArray.singleOrNull() as? JsonObject ?: return false
    return get("stage") is JsonNull && action.setsCategory(category) && condition.namesPayee(payee, oneOf)
}

private fun JsonObject.setsCategory(category: String?): Boolean =
    text("op") == "set" && text("field") == "category" && (category == null || text("value") == category)

private fun JsonObject.namesPayee(
    payee: String,
    oneOf: Boolean,
): Boolean {
    if (text("field") != "payee") return false
    return if (oneOf) {
        text("op") == "oneOf" && (this["value"] as? JsonArray).orEmpty().any { (it as? JsonPrimitive)?.contentOrNull == payee }
    } else {
        text("op") in setOf("is", "isNot") && text("value") == payee
    }
}

private fun JsonObject.givesCategory(): Boolean = (this["category"] ?: JsonNull) !is JsonNull

private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

private fun text(value: String) = JsonPrimitive(value)

private const val WINDOW_DAYS = 180
private const val NEWEST_ENTRIES = 5
private const val MIN_AGREEING_ENTRIES = 3
