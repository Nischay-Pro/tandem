package app.tandemforactual.data.actual

private const val EXACT_DATE_OP = "is"
private const val PREVIOUS_OCCURRENCE_LOOKUP = 4

/**
 * Actual's `getScheduleOccurrenceMatchStartDate`: the first date a linked transaction pays the occurrence on
 * [occurrence]. An exact date or a schedule that posts itself needs that date. Otherwise two days early also counts,
 * but never back to the schedule's previous occurrence.
 */
fun scheduleMatchStartDate(
    occurrence: String,
    dateJson: String,
    dateOp: String?,
    postsTransaction: Boolean,
): String {
    if (dateOp == EXACT_DATE_OP || postsTransaction) return occurrence
    val lookback = ActualDates.addDays(occurrence, -EARLY_PAYMENT_DAYS)
    val previous = upcomingScheduleDates(dateJson, lookback, PREVIOUS_OCCURRENCE_LOOKUP).lastOrNull { it < occurrence }
    return previous?.let { ActualDates.addDays(it, 1) } ?: lookback
}

/**
 * The date a schedule is next owed, as Actual's schedule service leaves it once a linked transaction pays [nextDate]:
 * a repeating schedule moves to its next date after the paid one, and no sooner than [today]. Null when a paid
 * schedule has no later date, as Actual completes it.
 */
fun owedScheduleDate(
    nextDate: String,
    dateJson: String,
    dateOp: String?,
    postsTransaction: Boolean,
    linkedDates: List<String>,
    today: String,
): String? {
    val from = scheduleMatchStartDate(nextDate, dateJson, dateOp, postsTransaction)
    if (linkedDates.none { it >= from }) return nextDate
    return upcomingScheduleDates(dateJson, maxOf(ActualDates.addDays(nextDate, 1), today), 1).firstOrNull()
}
