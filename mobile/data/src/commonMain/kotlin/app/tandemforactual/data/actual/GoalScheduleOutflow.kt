package app.tandemforactual.data.actual

import kotlin.math.max

/**
 * Actual 26.12's `buildMonthlyOutflow`: what a category's schedules and its own transactions take out of it in each of
 * the next five years' months, starting with the month being budgeted. Linked payments settle the occurrence nearest
 * them, so a bill paid early or late isn't counted twice, and the part of the month that has already happened counts at
 * whichever is larger: what fell due by today or what was really spent.
 */
internal class GoalScheduleOutflow(
    private val budget: GoalTemplateBudget,
    private val category: GoalCategory,
    private val smoothEntries: List<GoalScheduleForecast.Entry>,
    private val fullEntries: List<GoalScheduleForecast.Entry>,
) {
    private class Posted(
        val date: String,
        val schedule: String?,
        val category: String?,
        val amount: Long,
    )

    private val reservedEntries = smoothEntries + fullEntries
    private val outflow = LongArray(FORECAST_MONTHS)
    private val windowStart = "${budget.month}-01"
    private val windowEnd = "${ActualMonths.add(budget.month, FORECAST_MONTHS)}-01"
    private val currentMonthStart = "${ActualMonths.fromIsoDate(budget.today)}-01"
    private val isBudgetingAhead = windowStart > currentMonthStart
    private val tomorrow = GoalMonths.addDays(budget.today, 1)
    private val budgetMonthEnd = "${ActualMonths.add(budget.month, 1)}-01"
    private val postedEnd = minOf(tomorrow, budgetMonthEnd)
    private val sign = if (category.isIncome) 1 else -1
    private val cutoffs = HashMap<String, String>()

    fun monthly(): LongArray {
        completedCutoffs()
        val linkedAnywhere =
            transactions(
                "t.schedule IN (${placeholders(reservedEntries.size)}) AND t.date >= ? AND t.date < ?",
                *reservedEntries.map { it.scheduleId }.toTypedArray(),
                ActualMonths.dateInt("${ActualMonths.add(windowStart, -LINKED_SEARCH_MONTHS)}-01"),
                ActualMonths.dateInt(windowStart),
            )
        val linkedHere = linkedAnywhere.filter { it.category == category.id }
        val posted =
            if (isBudgetingAhead) {
                emptyList()
            } else {
                transactions("t.category = ? AND t.date >= ? AND t.date < ?", category.id, dateInt(windowStart), dateInt(postedEnd))
            }
        if (isBudgetingAhead) reservePending(linkedAnywhere, linkedHere)
        var dueByToday = 0L
        for (entry in smoothEntries) dueByToday += forecast(entry, linkedHere, posted)
        if (!isBudgetingAhead) {
            val fullIds = fullEntries.map { it.scheduleId }.toSet()
            outflow[0] += max(dueByToday, posted.filter { it.schedule !in fullIds }.sumOf { sign * it.amount })
        }
        val unlinkedStart = if (isBudgetingAhead) windowStart else tomorrow
        val unlinked =
            transactions(
                "t.category = ? AND t.schedule IS NULL AND t.date >= ? AND t.date < ?",
                category.id,
                dateInt(unlinkedStart),
                dateInt(windowEnd),
            )
        unlinked.forEach { add(GoalMonths.months(it.date, budget.month), sign * it.amount) }
        return outflow
    }

    /**
     * A completed schedule counts only up to the next date it had when it was completed, or its last payment in this
     * category if that is later; with neither, nothing counts.
     */
    private fun completedCutoffs() {
        val completed = smoothEntries.filter { it.completed }
        if (completed.isEmpty()) return
        val nextDates = completed.map { it.storedNextDate }
        val earliest = if (nextDates.any { it == null }) null else nextDates.filterNotNull().min()
        val ids = completed.map { it.scheduleId }
        val after = if (earliest == null) "" else " AND t.date > ?"
        val args = listOfNotNull<Any>(category.id, *ids.toTypedArray(), earliest?.let(::dateInt))
        val payments = transactions("t.category = ? AND t.schedule IN (${placeholders(ids.size)})$after", *args.toTypedArray())
        for (entry in completed) {
            val nextDate = entry.storedNextDate.orEmpty()
            val paid = payments.filter { it.schedule == entry.scheduleId }.maxOfOrNull { it.date }.orEmpty()
            cutoffs[entry.scheduleId] = if (paid > nextDate) paid else nextDate
        }
    }

    private fun withinCutoff(
        entry: GoalScheduleForecast.Entry,
        dates: List<String>,
    ): List<String> = cutoffs[entry.scheduleId]?.let { cutoff -> dates.filter { it <= cutoff } } ?: dates

    /**
     * Budgeting ahead, occurrences between today's month and the budget month that haven't come out of this category
     * yet still need the carried-over balance: those from the stored next date on, and earlier ones paid from elsewhere.
     */
    private fun reservePending(
        linkedAnywhere: List<Posted>,
        linkedHere: List<Posted>,
    ) {
        for (entry in reservedEntries) {
            val paidAnywhere = settled(entry, linkedAnywhere, currentMonthStart, windowStart)
            val settledHere = settled(entry, linkedHere, currentMonthStart, windowStart)
            val stored = entry.storedNextDate
            val pending =
                withinCutoff(entry, entry.occurrences(currentMonthStart, windowStart)).filter { date ->
                    date !in settledHere && ((stored != null && date >= stored) || date in paidAnywhere)
                }
            outflow[0] += pending.size * entry.perOccurrence
        }
    }

    /** Spreads a smooth schedule's occurrences over the window; returns what of them fell due by today this month. */
    private fun forecast(
        entry: GoalScheduleForecast.Entry,
        linkedHere: List<Posted>,
        posted: List<Posted>,
    ): Long {
        val settledEarly = settled(entry, linkedHere, windowStart, budgetMonthEnd)
        val paidThisMonth =
            if (isBudgetingAhead) 0 else settled(entry, posted, windowStart, budgetMonthEnd).count { it !in settledEarly }
        var indexInBudgetMonth = 0
        var dueByToday = 0L
        for (date in withinCutoff(entry, entry.occurrences(windowStart, windowEnd))) {
            if (date in settledEarly) continue
            val monthIndex = GoalMonths.months(date, budget.month)
            val elapsed = !isBudgetingAhead && monthIndex == 0 && (date < postedEnd || indexInBudgetMonth < paidThisMonth)
            if (monthIndex == 0) indexInBudgetMonth++
            if (elapsed) dueByToday += entry.perOccurrence else add(monthIndex, entry.perOccurrence)
        }
        return dueByToday
    }

    /** `settledOccurrences`: occurrences in [start, end) that a linked payment in [transactions] is nearest to. */
    private fun settled(
        entry: GoalScheduleForecast.Entry,
        transactions: List<Posted>,
        start: String,
        end: String,
    ): Set<String> {
        val linked = transactions.filter { it.schedule == entry.scheduleId }
        if (linked.isEmpty()) return emptySet()
        val nearby =
            entry.occurrences(
                "${ActualMonths.add(start, -LINKED_SEARCH_MONTHS)}-01",
                "${ActualMonths.add(end, LINKED_SEARCH_MONTHS)}-01",
            )
        return linked
            .filter { nearby.isNotEmpty() && !tooEarly(nearby, it.date) }
            .map { nearestOccurrence(nearby, it.date) }
            .filter { it >= start && it < end }
            .toSet()
    }

    /** Whether [date] is over half an interval before the first of [nearby], in a release that ignores such a payment. */
    private fun tooEarly(
        nearby: List<String>,
        date: String,
    ): Boolean =
        budget.tooEarlyPaymentsIgnored && nearby.size > 1 &&
            GoalMonths.daysBetween(nearby[0], date) * 2 > GoalMonths.daysBetween(nearby[1], nearby[0])

    private fun add(
        monthIndex: Int,
        amount: Long,
    ) {
        if (monthIndex in 0 until FORECAST_MONTHS) outflow[monthIndex] += amount
    }

    /** On-budget transactions as Actual's `transactions` query returns them: alive, with split parents left out. */
    private fun transactions(
        where: String,
        vararg args: Any?,
    ): List<Posted> =
        budget.db
            .query(
                "SELECT t.date AS date, t.schedule AS schedule, t.category AS category, t.amount AS amount " +
                    "FROM v_transactions_internal_alive t LEFT JOIN accounts a ON a.id = t.account " +
                    "WHERE t.is_parent = 0 AND a.offbudget = 0 AND $where",
                *args,
            ).map {
                Posted(
                    ActualMonths.dateString((it["date"] as Number).toLong()),
                    it["schedule"] as String?,
                    it["category"] as String?,
                    (it["amount"] as Number?)?.toLong() ?: 0L,
                )
            }

    private fun dateInt(date: String) = ActualMonths.dateInt(date)

    private fun placeholders(count: Int) = List(count) { "?" }.joinToString(",")

    private companion object {
        const val FORECAST_MONTHS = 60
        const val LINKED_SEARCH_MONTHS = 25
    }
}
