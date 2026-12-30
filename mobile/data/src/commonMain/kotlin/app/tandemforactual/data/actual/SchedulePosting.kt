package app.tandemforactual.data.actual

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/**
 * `schedule/post-transaction`: adds the scheduled transaction on its next date, running the budget's rules so the
 * schedule's category and other actions apply, then moves a schedule posted ahead of its date on to the next one.
 * The new transaction gets [transactionId] when given, so Undo can remove exactly it, and a retry that finds it, even
 * after the schedule moved on, returns it. [expectedPosted] is how many transactions the person saw already paying that
 * date, whatever day they were made; finding more means it was posted meanwhile, so it isn't added twice. [postDate]
 * dates the transaction instead, as Actual's "Post transaction today" does.
 */
fun ActualScheduleEdits.post(
    id: String,
    expectedNextDate: String,
    expectedPosted: Int,
    transactionId: String?,
    postDate: String = expectedNextDate,
): String =
    writer.batch {
        if (transactionId != null && transactionId in linkedFrom(id, EARLIEST_DATE)) return@batch transactionId
        val schedule = schedules().active(id) ?: changed()
        if (schedule.value("next_date") != expectedNextDate) changed()
        val paying = linkedFrom(id, paidFrom(schedule, expectedNextDate))
        if (paying.size > expectedPosted) return@batch paying.first()
        postNext(schedule, transactionId, postDate).also { if (release() >= ActualRelease.ACTUAL_26_12) advanceEarlyPost(schedule) }
    }

/**
 * Takes back a post: removes the transaction it added, [transactionId], and returns the schedule to [postedDate]. A
 * post that matched a transaction already there added none, so nothing is deleted then.
 */
fun ActualScheduleEdits.unpost(
    id: String,
    postedDate: String,
    transactionId: String?,
) = writer.batch {
    val schedule = schedules().firstOrNull { it.value("id") == id } ?: fail(SCHEDULE_MISSING)
    val posted = transactionId?.takeIf { it in linkedFrom(id, EARLIEST_DATE) }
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

    fun after(shortMonths: ShortMonths) = ActualRecurrence.nextDateAfter(dateValue, Day.parse(skippedDate), shortMonths)
    if (unsure(::after)) changed()
    val skippedTo = after(db.rule)?.toString()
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

/** The first day a linked transaction pays [schedule]'s date [due], as Actual's own service works it out. */
private fun ActualScheduleEdits.paidFrom(
    schedule: JsonObject,
    due: String,
): String {
    val dateOp = ruleConditions(schedule).firstOrNull(::isDateCondition)?.value("op") as String?
    return scheduleMatchStartDate(due, schedule["date"].toString(), dateOp, schedule.value("posts_transaction") == true)
}

/** The transactions linked to schedule [id] dated [from] or later, the newest first. */
private fun ActualScheduleEdits.linkedFrom(
    id: String,
    from: String,
): List<String> =
    db
        .query(
            "SELECT id FROM v_transactions WHERE schedule = ? AND date >= ? AND is_child = 0 ORDER BY date DESC, sort_order DESC",
            id,
            ActualDates.toInt(from),
        ).map { it["id"] as String }

private const val EARLIEST_DATE = "0001-01-01"

/** Actual 26.12 and later: a schedule posted before its date skips to the next one, or completes when it has none; 26.11 leaves it. */
private fun ActualScheduleEdits.advanceEarlyPost(schedule: JsonObject) {
    val next = Day.parse(schedule.value("next_date") as String)
    if (next <= Day.parse(today())) return
    val id = schedule.value("id") as String
    val conditions = ruleConditions(schedule)
    val dateValue = conditions.firstOrNull(::isDateCondition)?.get("value") ?: return

    fun after(shortMonths: ShortMonths) = ActualRecurrence.nextDateAfter(dateValue, next, shortMonths)
    if (unsure(::after)) return
    if (after(db.rule)?.takeIf { it > next } != null) {
        setNextDate(id, conditions, NextDate.ADVANCE)
    } else {
        writer.update("schedules", id, mapOf("completed" to 1L))
    }
}
