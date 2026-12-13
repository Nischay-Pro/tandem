package app.tandemforactual.data.actual

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/** A transaction up to this many days before an approximate schedule's next date pays it. */
private const val APPROX_PAID_DAYS = 2L
private const val NO_DATE = "9999"
private val OPEN_STATUSES = setOf("paid", "due", "missed")

/**
 * `advanceSchedulesService`, which every Actual client runs after a sync: moves paid recurring schedules on,
 * completes paid one-time schedules, and posts due transactions for schedules set to post automatically.
 */
internal class ScheduleService(
    private val edits: ActualScheduleEdits,
) {
    private val db get() = edits.db

    fun run(syncSuccess: Boolean) {
        val open =
            edits.schedules().filter { schedule ->
                val account = schedule.value("account") as String?
                schedule.value("completed") != true &&
                    (
                        account == null || db
                            .first(
                                "SELECT closed FROM accounts WHERE id = ?",
                                account,
                            )?.let { !truthy(it["closed"]) } == true
                    )
            }
        for (start in open) edits.transactions.batchRules { advance(start, syncSuccess) }
    }

    private fun advance(
        start: JsonObject,
        syncSuccess: Boolean,
    ) {
        val conditions = lazy { conditionsOf(start) }
        val status = status(start, conditions)
        val posts = start.value("posts_transaction") == true && start.value("account") != null
        val postable = posts && status in OPEN_STATUSES
        when {
            postable && (status != "paid" || isRecurring(start)) -> postDue(start, status, conditions, syncSuccess)
            status == "paid" -> settlePaid(start, conditions)
        }
    }

    /** Posts each due occurrence and moves the schedule on until it is up to date. */
    private fun postDue(
        start: JsonObject,
        firstStatus: String,
        conditions: Lazy<List<JsonObject>>,
        syncSuccess: Boolean,
    ) {
        val id = start.value("id") as String
        var schedule = start
        var current = firstStatus
        while (current in OPEN_STATUSES && keepsAdvancing(schedule, current, syncSuccess)) {
            val previous = schedule.value("next_date")
            edits.setNextDate(id, conditions.value, NextDate.ADVANCE)
            schedule = edits.reader.schedule(id)?.takeIf { it.value("next_date") != previous } ?: break
            current = status(schedule, conditions)
        }
    }

    /** Posts the occurrence when it is due, and says whether the schedule then moves on to its next one. */
    private fun keepsAdvancing(
        schedule: JsonObject,
        status: String,
        syncSuccess: Boolean,
    ): Boolean {
        if (status == "paid") return schedule.value("next_date") != edits.today()
        if (!syncSuccess) return false
        edits.postNext(schedule)
        return status != "due" && isRecurring(schedule)
    }

    private fun settlePaid(
        schedule: JsonObject,
        conditions: Lazy<List<JsonObject>>,
    ) {
        val id = schedule.value("id") as String
        if (isRecurring(schedule)) {
            edits.setNextDate(id, conditions.value, NextDate.REFRESH)
        } else if (((schedule["date"] as? JsonPrimitive)?.contentOrNull ?: NO_DATE) < edits.today()) {
            edits.writer.update("schedules", id, mapOf("completed" to 1L))
        }
    }

    private fun conditionsOf(schedule: JsonObject): List<JsonObject> =
        ActualRules
            .load(db.query("SELECT * FROM rules WHERE id = ? AND tombstone = 0", schedule.value("rule")), emptyMap())
            .firstOrNull()
            ?.getValue("conditions")
            ?.jsonArray
            ?.map { it.jsonObject }
            .orEmpty()

    private fun isRecurring(schedule: JsonObject) = (schedule["date"] as? JsonObject)?.get("frequency") != null

    private fun hasTransaction(
        schedule: JsonObject,
        conditions: Lazy<List<JsonObject>>,
    ): Boolean {
        val next = schedule.value("next_date") as String? ?: return false
        val exactDate = conditions.value.firstOrNull { it.value("field") == "date" }?.value("op") == "is"
        val from =
            if (exactDate ||
                schedule.value("posts_transaction") == true
            ) {
                next
            } else {
                Day.parse(next).plus(-APPROX_PAID_DAYS).toString()
            }
        return db.first(
            "SELECT 1 AS found FROM v_transactions_internal_alive WHERE schedule = ? AND date >= ?",
            schedule.value("id"),
            ActualMonths.dateInt(from),
        ) != null
    }

    private fun status(
        schedule: JsonObject,
        conditions: Lazy<List<JsonObject>>,
    ): String {
        val next = schedule.value("next_date") as String?
        val day = edits.today()
        return when {
            schedule.value("completed") == true -> "completed"
            hasTransaction(schedule, conditions) -> "paid"
            next == day -> "due"
            next != null && next < day -> "missed"
            else -> "scheduled"
        }
    }
}
