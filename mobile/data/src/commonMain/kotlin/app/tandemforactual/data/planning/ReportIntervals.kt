package app.tandemforactual.data.planning

/** How a custom report splits its period over time; [NONE] gives one total per group. */
enum class ReportInterval { NONE, MONTHLY, QUARTERLY, YEARLY }

/** Calendar buckets for a report, keyed by month (2026-04), a quarter's first month (2026-04) or year (2026). */
object ReportIntervals {
    private const val MAX_INTERVALS = 240

    fun keyOf(
        interval: ReportInterval,
        date: String,
    ): String =
        when (interval) {
            ReportInterval.NONE -> ""
            ReportInterval.MONTHLY -> date.take(7)
            ReportInterval.QUARTERLY -> quarterStart(date.take(7))
            ReportInterval.YEARLY -> date.take(4)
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
            ReportInterval.QUARTERLY -> SpendingInsights.shiftMonth(key, 3)
            else -> SpendingInsights.shiftMonth(key, 1)
        }

    private fun quarterStart(month: String): String {
        val first = (month.substring(5, 7).toInt() - 1) / 3 * 3 + 1
        return "${month.take(4)}-${first.toString().padStart(2, '0')}"
    }
}
