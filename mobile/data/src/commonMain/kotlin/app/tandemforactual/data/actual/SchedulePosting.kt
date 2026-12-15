package app.tandemforactual.data.actual

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

internal const val NOTHING_TO_UNPOST = "This scheduled transaction is no longer in Actual"

/**
 * `schedule/post-transaction`: adds the scheduled transaction on its next date, running the budget's rules so the
 * schedule's category and other actions apply, then moves a schedule posted ahead of its date on to the next one.
 * [expectedPosted] is how many transactions already linked on that date the person saw; finding more means this post
 * already went through, so it isn't added twice.
 */
fun ActualScheduleEdits.post(
    id: String,
    expectedNextDate: String,
    expectedPosted: Int,
): String =
    writer.batch {
        val schedule = schedules().active(id) ?: changed()
        if (schedule.value("next_date") != expectedNextDate) changed()
        val linked = linkedOn(id, expectedNextDate)
        if (linked.size > expectedPosted) {
            linked.first()
        } else {
            postNext(schedule).also { advanceEarlyPost(schedule) }
        }
    }

/** Takes back a post: removes the newest transaction linked on [postedDate] and returns the schedule to that date. */
fun ActualScheduleEdits.unpost(
    id: String,
    postedDate: String,
) = writer.batch {
    val schedule = schedules().firstOrNull { it.value("id") == id } ?: fail(SCHEDULE_MISSING)
    val posted = linkedOn(id, postedDate).firstOrNull() ?: fail(NOTHING_TO_UNPOST)
    transactions.batchUpdate(deleted = listOf(posted))
    if (schedule.value("completed") == true) writer.update("schedules", id, mapOf("completed" to 0L))
    if (schedule.value("next_date") != postedDate) setNextDateTo(id, Day.parse(postedDate))
}

private fun ActualScheduleEdits.linkedOn(
    id: String,
    date: String,
): List<String> =
    db
        .query(
            "SELECT id FROM v_transactions WHERE schedule = ? AND date = ? AND is_child = 0 ORDER BY sort_order DESC",
            id,
            ActualDates.toInt(date),
        ).map { it["id"] as String }

/** Actual 26.12: a schedule posted before its date skips to the next one, or completes when it has none. */
private fun ActualScheduleEdits.advanceEarlyPost(schedule: JsonObject) {
    val next = Day.parse(schedule.value("next_date") as String)
    if (next <= Day.parse(today())) return
    val id = schedule.value("id") as String
    val conditions =
        ActualRules
            .load(db.query("SELECT * FROM rules WHERE id = ? AND tombstone = 0", schedule.value("rule")), emptyMap())
            .single()
            .getValue("conditions")
            .jsonArray
            .map { it.jsonObject }
    val dateValue = conditions.firstOrNull(::isDateCondition)?.get("value") ?: return
    if (ActualRecurrence.nextDateAfter(dateValue, next)?.takeIf { it > next } != null) {
        setNextDate(id, conditions, NextDate.ADVANCE)
    } else {
        writer.update("schedules", id, mapOf("completed" to 1L))
    }
}
