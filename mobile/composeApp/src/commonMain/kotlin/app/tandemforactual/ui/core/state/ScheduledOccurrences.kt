package app.tandemforactual.ui.core.state

import app.tandemforactual.data.actual.DEFAULT_UPCOMING_LENGTH
import app.tandemforactual.data.actual.scheduleMatchStartDate
import app.tandemforactual.data.actual.upcomingDays
import app.tandemforactual.data.actual.upcomingScheduleDates
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.SCHEDULE_FIELD
import app.tandemforactual.ui.core.format.CalendarDate
import app.tandemforactual.ui.core.format.parseIsoDate

internal enum class OccurrenceStatus { MISSED, DUE, UPCOMING }

/** One date a schedule falls on, as the register shows it before the transaction exists. */
internal data class ScheduledOccurrence(
    val schedule: LiveScheduleSummary,
    val date: String,
    val status: OccurrenceStatus,
)

/**
 * The account's unpaid scheduled transactions: a missed or due next date, then every date within the upcoming length, the
 * schedule's own or else the budget's [upcomingLength], as Actual's `getUpcomingDays` counts it. A schedule
 * already paid by a linked transaction on or after its next date (two days early for an approximate date) is left out,
 * as Actual hides paid schedules.
 */
internal fun scheduledOccurrences(
    schedules: List<LiveScheduleSummary>,
    transactionRecords: List<BudgetRecordEntity>,
    accountId: String,
    today: String,
    upcomingLength: String = DEFAULT_UPCOMING_LENGTH,
): List<ScheduledOccurrence> {
    val todayNumber = dayNumber(today) ?: return emptyList()
    val paidFrom = linkedTransactionDates(transactionRecords)
    return schedules
        .filter { it.accountId == accountId }
        .flatMap { schedule ->
            val next = dayNumber(schedule.nextDate) ?: return@flatMap emptyList()
            if (schedule.isPaidBy(paidFrom[schedule.id].orEmpty())) return@flatMap emptyList()
            val days = upcomingDays(schedule.customUpcomingLength ?: upcomingLength, today)
            val later =
                upcomingScheduleDates(schedule.dateValueJson, maxOf(schedule.nextDate, today), days + 1)
                    .mapNotNull { date -> dayNumber(date)?.takeIf { it in (next + 1)..(todayNumber + days) }?.let { date to it } }
            val first =
                when {
                    next < todayNumber -> OccurrenceStatus.MISSED
                    next == todayNumber -> OccurrenceStatus.DUE
                    next <= todayNumber + days -> OccurrenceStatus.UPCOMING
                    else -> null
                }
            listOfNotNull(first?.let { ScheduledOccurrence(schedule, schedule.nextDate, it) }) +
                later.map { (date, number) ->
                    val status = if (number == todayNumber) OccurrenceStatus.DUE else OccurrenceStatus.UPCOMING
                    ScheduledOccurrence(schedule, date, status)
                }
        }.sortedWith(compareBy({ it.date }, { it.schedule.name.lowercase() }))
}

/** Whether a linked transaction already pays the schedule's next date, with Actual's window for early payments. */
internal fun LiveScheduleSummary.isPaidBy(linkedDates: List<String>): Boolean {
    if (parseIsoDate(nextDate) == null) return false
    val from = scheduleMatchStartDate(nextDate, dateValueJson, dateOp, postsTransaction)
    return linkedDates.any { it >= from }
}

/** The dates of the transactions linked to [scheduleId]. */
internal fun linkedScheduleDates(
    records: List<BudgetRecordEntity>,
    scheduleId: String,
): List<String> = linkedTransactionDates(records)[scheduleId].orEmpty()

private fun dayNumber(iso: String): Long? =
    parseIsoDate(iso)?.let { (year, month, day) -> calendarDayNumber(CalendarDate(year, month, day)) }

private fun linkedTransactionDates(records: List<BudgetRecordEntity>): Map<String, List<String>> =
    records
        .mapNotNull { record ->
            if (record.localDeleted || record.remoteDeleted) return@mapNotNull null
            val body = record.recordBody() ?: return@mapNotNull null
            val schedule = body.stringValue(SCHEDULE_FIELD) ?: return@mapNotNull null
            body.stringValue(DATE_FIELD)?.let { schedule to it }
        }.groupBy({ it.first }, { it.second })
