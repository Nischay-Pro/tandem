package app.tandemforactual.ui.core.state

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.actual.upcomingScheduleDates
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.DATED_SCHEDULE_ACTIONS
import app.tandemforactual.ui.core.EXPECTED_NEXT_DATE_FIELD
import app.tandemforactual.ui.core.POST_ACTION
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.SKIP_ACTION
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/** Each schedule's next date once the posts, skips and their undos still on their way to Actual have run, in order. */
internal fun List<LiveScheduleSummary>.withQueuedDateMoves(pendingActions: List<OutboxOperationEntity>): List<LiveScheduleSummary> {
    val moves =
        pendingActions
            .filter { it.action in DATED_SCHEDULE_ACTIONS && it.status in setOf(QUEUED_STATUS, SENDING_STATUS, UNCERTAIN_STATUS) }
            .sortedWith(compareBy(OutboxOperationEntity::createdAtEpochMs, OutboxOperationEntity::operationId))
            .groupBy(OutboxOperationEntity::recordId)
    return map { schedule -> moves[schedule.id]?.fold(schedule, LiveScheduleSummary::afterQueued) ?: schedule }
}

private fun LiveScheduleSummary.afterQueued(action: OutboxOperationEntity): LiveScheduleSummary =
    if (action.action == POST_ACTION || action.action == SKIP_ACTION) {
        val next = upcomingScheduleDates(dateValueJson, ActualDates.addDays(nextDate, 1), 1).firstOrNull()
        when {
            next != null -> copy(nextDate = next)
            action.action == POST_ACTION -> copy(completed = true)
            else -> this
        }
    } else {
        Json
            .parseToJsonElement(action.patchJson)
            .jsonObject
            .stringValue(EXPECTED_NEXT_DATE_FIELD)
            ?.let { copy(nextDate = it) } ?: this
    }
