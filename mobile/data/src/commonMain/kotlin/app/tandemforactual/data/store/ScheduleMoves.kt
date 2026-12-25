package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ActualRecurrence
import app.tandemforactual.data.actual.Day
import app.tandemforactual.data.actual.ShortMonths
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.queued.parseObject
import app.tandemforactual.data.queued.text
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private const val SKIP_ACTION = "skip"
private const val UNSKIP_ACTION = "unskip"
private const val NEXT_DATE_FIELD = "next_date"
private const val COMPLETED_FIELD = "completed"
private const val EXPECTED_DATE_FIELD = "expectedNextDate"

/** A schedule as its waiting skips, posts and their undos leave it, marked with the last of those operations. */
internal class ScheduleMove(
    val operationId: String,
    val body: JsonObject,
)

/**
 * The schedules whose next date or completion the actions still on their way to Actual change, by schedule id. Every
 * reader of the schedule record sees the moved date, so lists, cards, widgets, the watch and reminders agree. Skips and
 * undos count as a post does ([countsAsPosted]); a post counts when it is among [postedOperations] and moves the
 * schedule only when it comes before its due date, since the transaction of a later one already settles it.
 */
internal suspend fun LocalBudgetRepository.scheduleMoves(
    budgetId: String,
    syncedAtEpochMs: Long?,
    today: Day,
    postedOperations: Set<String>,
): Map<String, ScheduleMove> {
    val actions =
        database
            .outboxDao()
            .findCountableForBudget(budgetId, SCHEDULE_ACTION_RECORD_TYPE)
            .filter { it.countsAsMove(syncedAtEpochMs, postedOperations) }
            .groupBy { it.recordId }
    if (actions.isEmpty()) return emptyMap()
    val records = findRecordsByIds(budgetId, "schedule", actions.keys).associateBy { it.recordId }
    return actions
        .mapNotNull { (id, queued) ->
            val synced = records[id]?.syncedBody() ?: return@mapNotNull null
            val moved = queued.fold(synced) { body, action -> body.after(action, today) }
            if (moved == synced) null else id to ScheduleMove(queued.last().operationId, moved)
        }.toMap()
}

private fun OutboxOperationEntity.countsAsMove(
    syncedAtEpochMs: Long?,
    postedOperations: Set<String>,
): Boolean =
    when (action) {
        POST_ACTION -> operationId in postedOperations
        SKIP_ACTION, UNSKIP_ACTION, UNPOST_ACTION -> countsAsPosted(syncedAtEpochMs)
        else -> false
    }

private fun JsonObject.after(
    action: OutboxOperationEntity,
    today: Day,
): JsonObject {
    val expected = parseObject(action.patchJson)?.text(EXPECTED_DATE_FIELD)
    val current = text(NEXT_DATE_FIELD)
    return when (action.action) {
        SKIP_ACTION -> {
            movedTo(current?.let { following(it) }) ?: this
        }

        POST_ACTION -> {
            val due = expected ?: current
            if (due == null || Day.parse(due) <= today) this else movedTo(following(due)) ?: completed(true)
        }

        else -> {
            expected?.let { completed(false).movedTo(it) } ?: this
        }
    }
}

private fun JsonObject.movedTo(date: String?): JsonObject? = date?.let { JsonObject(this + (NEXT_DATE_FIELD to JsonPrimitive(it))) }

private fun JsonObject.completed(value: Boolean): JsonObject = JsonObject(this + (COMPLETED_FIELD to JsonPrimitive(value)))

private fun JsonObject.following(date: String): String? {
    val after = Day.parse(date)
    return ActualRecurrence.nextDateAfter(this["date"], after, ShortMonths.markedIn(this["date"]))?.takeIf { it > after }?.toString()
}
