package app.tandemforactual.data.actual

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/**
 * `schedule/post-transaction`: adds the scheduled transaction on its next date, running the budget's rules so the
 * schedule's category and other actions apply, then moves a schedule posted ahead of its date on to the next one.
 * The new transaction gets [transactionId] when given, so Undo can remove exactly it, and a retry that finds it, even
 * after the schedule moved on, returns it. [expectedPosted] is how many transactions already linked on that date the
 * person saw; finding more means this post already went through, so it isn't added twice. [postDate] dates the
 * transaction instead, as Actual's "Post transaction today" does.
 */
fun ActualScheduleEdits.post(
    id: String,
    expectedNextDate: String,
    expectedPosted: Int,
    transactionId: String?,
    postDate: String = expectedNextDate,
): String =
    writer.batch {
        if (transactionId != null && transactionId in linkedOn(id, postDate)) return@batch transactionId
        val schedule = schedules().active(id) ?: changed()
        if (schedule.value("next_date") != expectedNextDate) changed()
        val linked = linkedOn(id, postDate)
        if (linked.size > expectedPosted) return@batch linked.first()
        postNext(schedule, transactionId, postDate).also { advanceEarlyPost(schedule) }
    }

/**
 * Takes back a post: removes the transaction it added on [postDate], [transactionId], and returns the schedule to [postedDate]. A
 * post that matched a transaction already there added none, so nothing is deleted then.
 */
fun ActualScheduleEdits.unpost(
    id: String,
    postedDate: String,
    transactionId: String?,
    postDate: String = postedDate,
) = writer.batch {
    val schedule = schedules().firstOrNull { it.value("id") == id } ?: fail(SCHEDULE_MISSING)
    val posted = transactionId?.takeIf { it in linkedOn(id, postDate) }
    if (posted != null) transactions.batchUpdate(deleted = listOf(posted))
    if (schedule.value("completed") == true) writer.update("schedules", id, mapOf("completed" to 0L))
    if (schedule.value("next_date") != postedDate) setNextDateTo(id, Day.parse(postedDate))
}

/**
 * Takes back a skip: returns the schedule to [skippedDate], the date the skip moved it past. A schedule already back on
 * that date is left as it is. One that has moved on since, by a post, a payment or a changed date, is refused as
 * changed, so a paid date never comes back as due.
 */
fun ActualScheduleEdits.unskip(
    id: String,
    skippedDate: String,
) = writer.batch {
    val schedule = schedules().active(id) ?: changed()
    val current = schedule.value("next_date")
    if (current == skippedDate) return@batch
    val dateValue = ruleConditions(schedule).firstOrNull(::isDateCondition)?.get("value")
    val skippedTo = ActualRecurrence.nextDateAfter(dateValue, Day.parse(skippedDate))?.toString()
    if (current != skippedTo) changed()
    setNextDateTo(id, Day.parse(skippedDate))
}

/** `schedule/update` with only `completed`, as Actual's Complete and Restart send it. The next date stays as it was. */
fun ActualScheduleEdits.setCompleted(
    id: String,
    completed: Boolean,
) = writer.batch {
    val schedule = schedules().firstOrNull { it.value("id") == id } ?: fail(SCHEDULE_MISSING)
    if ((schedule.value("completed") == true) != completed) {
        writer.update("schedules", id, mapOf("completed" to if (completed) 1L else 0L))
    }
    if (schedule.value("posts_transaction") == true) allowAutoPostingToRunAgainToday()
}

/** The conditions of [schedule]'s own rule, where its date pattern lives. */
private fun ActualScheduleEdits.ruleConditions(schedule: JsonObject): List<JsonObject> =
    ActualRules
        .load(db.query("SELECT * FROM rules WHERE id = ? AND tombstone = 0", schedule.value("rule")), emptyMap())
        .single()
        .getValue("conditions")
        .jsonArray
        .map { it.jsonObject }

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
    val conditions = ruleConditions(schedule)
    val dateValue = conditions.firstOrNull(::isDateCondition)?.get("value") ?: return
    if (ActualRecurrence.nextDateAfter(dateValue, next)?.takeIf { it > next } != null) {
        setNextDate(id, conditions, NextDate.ADVANCE)
    } else {
        writer.update("schedules", id, mapOf("completed" to 1L))
    }
}
