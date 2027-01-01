package app.tandemforactual.data.actual

import app.tandemforactual.data.json.longOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

private const val SCHEDULE_CHANGED = "This schedule changed in Actual. Refresh it before trying again."
private const val NAME_LENGTH = "Schedule names must be between 1 and 100 characters"
internal const val SCHEDULE_MISSING = "Schedule does not exist in this budget"
internal const val SCHEDULE_NAME_TAKEN = "A schedule with this name already exists"

/** Schedule edits with the gateway's checks and Actual's `schedules/app.ts` and `api/schedule-update` behaviour. */
class ActualScheduleEdits(
    internal val writer: ActualWriter,
    internal val today: () -> String,
    internal val transactions: ActualTransactions = ActualTransactions(writer),
    internal val release: () -> ActualRelease = { ActualRelease.newest },
) {
    internal val db get() = writer.db

    internal fun fail(
        message: String,
        code: String? = null,
    ): Nothing = throw ActualEditException(message, code)

    internal fun changed(): Nothing = fail(SCHEDULE_CHANGED, "schedule_changed")

    internal val reader by lazy { ActualBudgetReader(db) }

    internal fun schedules(): List<JsonObject> = reader.schedules()

    fun nextDate(id: String): String? = schedules().firstOrNull { it.value("id") == id }?.value("next_date") as String?

    fun rename(
        id: String,
        name: String,
    ) = writer.batch {
        val clean = name.trim()
        if (clean.length !in 1..MAX_SCHEDULE_NAME_LENGTH) fail(NAME_LENGTH)
        val all = schedules()
        all.active(id) ?: fail("Choose an active schedule in this budget")
        if (all.nameTaken(id, clean)) fail(SCHEDULE_NAME_TAKEN)
        writer.update("schedules", id, mapOf("name" to clean))
    }

    /**
     * [fields] uses the gateway's names: name, accountId, payeeId, amountMinor, amountRangeMinor, amountOp and date, plus
     * categoryId (a "set category" action on the schedule's rule) and postsTransaction.
     */
    fun edit(
        id: String,
        submitted: JsonObject,
    ) = writer.batch {
        val fields = submitted.withoutDateMark()
        validateScheduleFields(fields)
        val name = editedName(fields)
        val all = schedules()
        val schedule = all.active(id) ?: fail("Choose an active schedule in this budget")
        if (!name.isNullOrEmpty() && all.nameTaken(id, name)) fail(SCHEDULE_NAME_TAKEN)
        val accountId = fields.value("accountId") as String?
        val payeeId = fields.value("payeeId") as String?
        requireEditTargets(accountId, payeeId, fields.value("categoryId") as String?)
        val posts = fields.value("postsTransaction") as Boolean? ?: (schedule.value("posts_transaction") == true)
        val ruleId = schedule.value("rule") as String
        val rule =
            ActualRules.load(db.query("SELECT * FROM rules WHERE id = ? AND tombstone = 0", ruleId), emptyMap()).firstOrNull()
                ?: fail("No rule found for schedule")
        val old = rule.getValue("conditions").jsonArray.map { it.jsonObject }
        val conditions = editedConditions(old, fields, payeeId, accountId)
        val oldActions = rule.getValue("actions").jsonArray
        val actions = withCategory(syncAmountActions(conditions, oldActions), fields)
        writer.update("rules", ruleId, changedRuleFields(old, conditions, oldActions, actions))
        if (accountOrDateChanged(old, conditions)) setNextDate(id, conditions, NextDate.RESET)
        writer.update("schedules", id, changedScheduleFields(schedule, posts, name))
        if (posts) allowAutoPostingToRunAgainToday()
    }

    fun skip(
        id: String,
        expectedNextDate: String,
    ) = writer.batch {
        val schedule = schedules().active(id) ?: changed()
        if (schedule["date"] !is JsonObject ||
            (schedule["date"] as JsonObject)["frequency"] == null
        ) {
            fail("A one-time schedule has no next date to skip")
        }
        if (schedule.value("next_date") != expectedNextDate) changed()
        val rule =
            ActualRules
                .load(
                    db.query("SELECT * FROM rules WHERE id = ? AND tombstone = 0", schedule.value("rule")),
                    emptyMap(),
                ).single()
        setNextDate(id, rule.getValue("conditions").jsonArray.map { it.jsonObject }, NextDate.ADVANCE)
    }

    /** `postTransactionForSchedule`'s transaction: the schedule's payee, account and amount on its next date or on [postDate], linked to it. */
    internal fun postNext(
        schedule: JsonObject,
        transactionId: String? = null,
        postDate: String? = null,
    ): String {
        val account = schedule.value("account") as String? ?: fail("Choose an account before posting this schedule")
        val transaction =
            linkedMapOf(
                "payee" to schedule.value("payee"),
                "account" to account,
                "amount" to scheduledAmount(schedule["amount"]),
                "date" to (postDate ?: schedule.value("next_date")),
                "schedule" to schedule.value("id"),
                "cleared" to false,
            )
        transactionId?.let { transaction["id"] = it }
        return writer.rowIds.from(transactionId?.let(::entrySource)) {
            transactions.addTransactions(account, listOf(transaction), runTransfers = true).first()
        }
    }

    fun delete(id: String) =
        writer.batch {
            val schedule = schedules().firstOrNull { it.value("id") == id } ?: fail(SCHEDULE_MISSING)
            writer.delete("rules", schedule.value("rule") as String)
            writer.delete("schedules", id)
        }

    /**
     * `advanceSchedulesService`, which every Actual client runs after a sync: moves paid recurring schedules on,
     * completes paid one-time schedules, and posts due transactions for schedules set to post automatically.
     */
    fun runService(syncSuccess: Boolean) = writer.batch { ScheduleService(this@ActualScheduleEdits).run(syncSuccess) }
}

internal fun List<JsonObject>.active(id: String): JsonObject? = firstOrNull { it.value("id") == id && it.value("completed") != true }

internal fun List<JsonObject>.nameTaken(
    id: String,
    name: String,
) = any { it.value("id") != id && (it.value("name") as String?)?.trim() == name }

/** Only what the edit changed, so it can't take back another device's later change to the rest of the rule. */
private fun changedRuleFields(
    oldConditions: List<JsonObject>,
    conditions: List<JsonObject>,
    oldActions: JsonArray,
    actions: JsonArray,
): Map<String, Any?> =
    buildMap {
        if (withoutTypes(oldConditions) != withoutTypes(conditions)) {
            put("conditions", stringifyJson(JsonArray(conditions.map(::withInternalField))))
        }
        if (withoutTypes(oldActions) !=
            withoutTypes(actions)
        ) {
            put("actions", stringifyJson(JsonArray(actions.map { withInternalField(it.jsonObject) })))
        }
    }

/** Reading a rule adds each part's type, which a part built from the edit doesn't have. */
private fun withoutTypes(parts: List<JsonElement>) = parts.map { it.jsonObject - "type" }

private fun changedScheduleFields(
    schedule: JsonObject,
    posts: Boolean,
    name: String?,
): Map<String, Any?> =
    buildMap {
        if (posts != (schedule.value("posts_transaction") == true)) put("posts_transaction", if (posts) 1L else 0L)
        if (name != null && name != schedule.value("name")) put("name", name)
    }

/** The trimmed name an edit sets, if it sets one; an edit can't clear the name. */
private fun editedName(fields: JsonObject): String? {
    val name = fields.value("name")?.let { (it as String).trim() }
    if (fields["name"] != null && (name == null || name.length !in 1..MAX_SCHEDULE_NAME_LENGTH)) throw ActualEditException(NAME_LENGTH)
    return name
}

internal fun isIsoDate(value: String): Boolean =
    Regex("""^\d{4}-\d{2}-\d{2}$""").matches(value) && parseIsoMillis("${value}T00:00:00.000Z") != null

/** `getScheduledAmount`: a fixed amount, or the rounded midpoint of a range. */
internal fun scheduledAmount(value: JsonElement?): Long =
    when (value) {
        is JsonPrimitive -> {
            value.longOrNull ?: value.contentOrNull?.toDoubleOrNull()?.toLong() ?: 0L
        }

        is JsonObject -> {
            val low = (value["num1"] as? JsonPrimitive)?.longOrNull ?: 0L
            val high = (value["num2"] as? JsonPrimitive)?.longOrNull ?: 0L
            jsMathRound((low + high) / 2.0).toLong()
        }

        else -> {
            0L
        }
    }

internal fun setAction(
    field: String,
    value: String,
): JsonObject =
    JsonObject(
        linkedMapOf(
            "op" to JsonPrimitive("set"),
            "field" to JsonPrimitive(field),
            "value" to JsonPrimitive(value),
        ),
    )
