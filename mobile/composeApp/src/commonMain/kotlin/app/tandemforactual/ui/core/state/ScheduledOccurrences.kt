package app.tandemforactual.ui.core.state

import app.tandemforactual.data.actual.DEFAULT_UPCOMING_LENGTH
import app.tandemforactual.data.actual.scheduleMatchStartDate
import app.tandemforactual.data.actual.schedulePreviewDates
import app.tandemforactual.data.actual.upcomingDays
import app.tandemforactual.data.actual.upcomingThrough
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.SCHEDULE_FIELD
import app.tandemforactual.ui.core.format.parseIsoDate

internal enum class OccurrenceStatus { MISSED, DUE, UPCOMING, PAID }

/** One date a schedule falls on, as the register shows it before the transaction exists. */
internal data class ScheduledOccurrence(
    val schedule: LiveScheduleSummary,
    val date: String,
    val status: OccurrenceStatus,
)

/**
 * The account's scheduled transactions as Actual's `computeSchedulePreviewTransactions` lists them: each date from the
 * schedule's next date through the end of its upcoming length (the schedule's own or else the budget's [upcomingLength]),
 * missed dates included. A schedule further off than that is left out. One already paid by a linked transaction on or
 * after its next date (two days early for an approximate date) drops only that date and keeps the later ones.
 */
internal fun scheduledOccurrences(
    schedules: List<LiveScheduleSummary>,
    transactionRecords: List<BudgetRecordEntity>,
    accountId: String,
    today: String,
    upcomingLength: String = DEFAULT_UPCOMING_LENGTH,
): List<ScheduledOccurrence> {
    if (parseIsoDate(today) == null) return emptyList()
    val paidFrom = linkedTransactionDates(transactionRecords)
    return schedules
        .filter { it.accountId == accountId && parseIsoDate(it.nextDate) != null }
        .flatMap { schedule ->
            val through = upcomingThrough(today, upcomingDays(schedule.customUpcomingLength ?: upcomingLength, today))
            val paid = schedule.isPaidBy(paidFrom[schedule.id].orEmpty())
            if (!paid && schedule.nextDate > through) return@flatMap emptyList()
            schedulePreviewDates(schedule.dateValueJson, schedule.nextDate, through)
                .drop(if (paid) 1 else 0)
                .map { date -> ScheduledOccurrence(schedule, date, occurrenceStatus(date, schedule.nextDate, today, paid)) }
        }.sortedWith(compareBy({ it.date }, { it.schedule.name.lowercase() }))
}

/**
 * A date's status as Actual's register shows it: a date from today on reads as upcoming unless it's the unpaid next
 * date (`forceUpcoming`). Other dates take the schedule's `getStatus`: paid, due today, or missed.
 */
private fun occurrenceStatus(
    date: String,
    nextDate: String,
    today: String,
    paid: Boolean,
) = when {
    date >= today && (date != nextDate || paid) -> OccurrenceStatus.UPCOMING
    paid -> OccurrenceStatus.PAID
    nextDate == today -> OccurrenceStatus.DUE
    nextDate < today -> OccurrenceStatus.MISSED
    else -> OccurrenceStatus.UPCOMING
}

/** Whether a linked transaction already pays the schedule's next date, with Actual's window for early payments. */
internal fun LiveScheduleSummary.isPaidBy(linkedDates: List<String>): Boolean = paymentsIn(linkedDates) > 0

/** How many of the linked transactions pay the schedule's next date, whatever day in that window they were made. */
internal fun LiveScheduleSummary.paymentsIn(linkedDates: List<String>): Int {
    if (parseIsoDate(nextDate) == null) return 0
    val from = scheduleMatchStartDate(nextDate, dateValueJson, dateOp, postsTransaction)
    return linkedDates.count { it >= from }
}

/** The dates of the transactions linked to [scheduleId]. */
internal fun linkedScheduleDates(
    records: List<BudgetRecordEntity>,
    scheduleId: String,
): List<String> = linkedTransactionDates(records)[scheduleId].orEmpty()

private fun linkedTransactionDates(records: List<BudgetRecordEntity>): Map<String, List<String>> =
    records
        .mapNotNull { record ->
            if (record.localDeleted || record.remoteDeleted) return@mapNotNull null
            val body = record.recordBody() ?: return@mapNotNull null
            val schedule = body.stringValue(SCHEDULE_FIELD) ?: return@mapNotNull null
            body.stringValue(DATE_FIELD)?.let { schedule to it }
        }.groupBy({ it.first }, { it.second })
