package app.tandemforactual.data.planning

/** How a custom report splits its period over time; [NONE] gives one total per group. */
enum class ReportInterval { NONE, MONTHLY, QUARTERLY, YEARLY }

/** Calendar buckets for a report, keyed by month (2026-04), a quarter's first month (2026-04) or year (2026). */
object ReportIntervals {
    private const val MAX_INTERVALS = 240
    private const val MONTHS_PER_QUARTER = 3

    fun keyOf(
        interval: ReportInterval,
        date: String,
    ): String =
        when (interval) {
            ReportInterval.NONE -> ""
            ReportInterval.MONTHLY -> IsoText.month(date)
            ReportInterval.QUARTERLY -> quarterStart(IsoText.month(date))
            ReportInterval.YEARLY -> date.take(IsoText.YEAR_LENGTH)
        }

    /** Every bucket from [from]'s to [to]'s, both included, even when the period only covers part of the first or last. */
    fun between(
        interval: ReportInterval,
        from: String,
        to: String,
    ): List<String> {
        if (interval == ReportInterval.NONE) return emptyList()
        val last = keyOf(interval, to)
        return generateSequence(keyOf(interval, from)) { next(interval, it) }
            .takeWhile { it <= last }
            .take(MAX_INTERVALS)
            .toList()
    }

    private fun next(
        interval: ReportInterval,
        key: String,
    ): String =
        when (interval) {
            ReportInterval.YEARLY -> (key.toInt() + 1).toString()
            ReportInterval.QUARTERLY -> SpendingInsights.shiftMonth(key, MONTHS_PER_QUARTER)
            else -> SpendingInsights.shiftMonth(key, 1)
        }

    private fun quarterStart(month: String): String {
        val first = (IsoText.monthNumber(month) - 1) / MONTHS_PER_QUARTER * MONTHS_PER_QUARTER + 1
        return "${month.take(IsoText.YEAR_LENGTH)}-${first.toString().padStart(2, '0')}"
    }
}
