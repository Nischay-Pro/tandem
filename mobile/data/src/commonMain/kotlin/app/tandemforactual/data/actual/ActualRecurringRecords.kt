package app.tandemforactual.data.actual

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

fun ActualBudgetReader.schedules(): List<JsonObject> = ActualRecurringRecords(db).let { it.schedules(it.rules()) }

/** Set on a schedule whose rule is missing or uses something Tandem doesn't know, so Tandem doesn't add it automatically. */
const val RULE_UNREADABLE_FIELD = "rule_unreadable"

/**
 * One schedule as [schedules] returns it, without [RULE_UNREADABLE_FIELD], assuming its rule is unchanged since the last
 * [schedules] or read.
 */
fun ActualBudgetReader.schedule(id: String): JsonObject? = ActualRecurringRecords(db).rows(id).firstOrNull()

internal class ActualRecurringRecords(
    private val db: ActualDatabase,
) {
    fun rules(): List<JsonObject> {
        val mappings =
            (
                db.query("SELECT id, transferId AS target FROM category_mapping") +
                    db.query("SELECT id, targetId AS target FROM payee_mapping")
            ).mapNotNull { row -> (row["target"] as String?)?.let { row["id"] as String to it } }
                .toMap()
        return ActualRules
            .load(
                db.query("SELECT * FROM rules WHERE conditions IS NOT NULL AND actions IS NOT NULL AND tombstone = 0"),
                mappings,
            ).map { db.rule.markingRule(it) }
    }

    /** Every schedule, read through the loaded [rules] and marked with [RULE_UNREADABLE_FIELD] when its own isn't one of them. */
    fun schedules(rules: List<JsonObject>): List<JsonObject> {
        refreshJsonPaths(rules)
        val readable = rules.mapTo(HashSet()) { it["id"] }
        return rows().map { if (it["rule"] in readable) it else JsonObject(it + (RULE_UNREADABLE_FIELD to JsonPrimitive(true))) }
    }

    fun rows(id: String? = null): List<JsonObject> =
        (
            if (id == null) {
                db.query("SELECT * FROM v_schedules WHERE tombstone = 0")
            } else {
                db.query("SELECT * FROM v_schedules WHERE tombstone = 0 AND id = ?", id)
            }
        ).map {
            jsonObjectOf(
                "id" to jsonString(it["id"]),
                "name" to jsonString(it["name"]),
                "rule" to jsonString(it["rule"]),
                "next_date" to
                    ((it["next_date"] as? Number)?.let { d -> JsonPrimitive(ActualMonths.dateString(d.toLong())) } ?: JsonNull),
                "completed" to jsonBool(it["completed"]),
                "posts_transaction" to jsonBool(it["posts_transaction"]),
                "payee" to jsonString(it["_payee"]),
                "account" to jsonString(it["_account"]),
                "amount" to jsonFallback(it["_amount"]),
                "amountOp" to jsonString(it["_amountOp"]),
                "date" to db.rule.marking(jsonFallback(it["_date"])),
            ).withCustomUpcomingLength(it[CUSTOM_UPCOMING_LENGTH_FIELD] as? String)
        }

    /** Adds the schedule's own upcoming length only when it has one, so other schedules keep the server reader's fields. */
    private fun JsonObject.withCustomUpcomingLength(length: String?): JsonObject =
        if (length == null) this else JsonObject(this + (CUSTOM_UPCOMING_LENGTH_FIELD to JsonPrimitive(length)))

    /** Actual keeps `schedules_json_paths` locally, rebuilt from the rules each time a budget loads. */
    private fun refreshJsonPaths(rules: List<JsonObject>) {
        db.transaction {
            rules.forEach { rule ->
                val scheduleId =
                    rule
                        .array(
                            "actions",
                        ).firstOrNull { it.text("op") == "link-schedule" }
                        ?.let { (it["value"] as? JsonPrimitive)?.contentOrNull }
                        ?: return@forEach
                val conditions = rule.array("conditions")

                fun path(match: (JsonObject) -> Boolean): String? = conditions.indexOfFirst(match).takeIf { it >= 0 }?.let { "$[$it]" }
                db.execute(
                    "INSERT OR REPLACE INTO schedules_json_paths (schedule_id, payee, account, amount, date) VALUES (?, ?, ?, ?, ?)",
                    scheduleId,
                    path { it.text("op") == "is" && it.text("field") == "payee" },
                    path { it.text("op") == "is" && it.text("field") == "account" },
                    path { it.text("op") in setOf("is", "isapprox", "isbetween") && it.text("field") == "amount" },
                    path { it.text("op") in setOf("is", "isapprox") && it.text("field") == "date" },
                )
            }
        }
    }

    private fun JsonObject.array(key: String): List<JsonObject> = (this[key] as? JsonArray)?.map { it as JsonObject }.orEmpty()

    private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
}
