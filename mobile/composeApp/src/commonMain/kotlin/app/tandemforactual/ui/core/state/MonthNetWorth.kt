package app.tandemforactual.ui.core.state

import app.tandemforactual.data.counting.Counting
import app.tandemforactual.data.counting.periodEnd
import app.tandemforactual.ui.core.MONTHS_PER_YEAR
import app.tandemforactual.ui.core.YEAR_LENGTH
import app.tandemforactual.ui.core.format.parseReportMonth

/** What the accounts held at the end of a month, positive balances as assets and negative ones as debts. */
internal data class MonthNetWorth(
    val monthId: String,
    val assetsMinor: Long,
    val debtsMinor: Long,
    val missingRates: Set<String> = emptySet(),
) {
    val netMinor: Long get() = assetsMinor - debtsMinor
}

/**
 * Each month's closing assets and debts, oldest first, as the counting module counts net worth at the end of the month's
 * period. Months that start after [today] are left out, and the current one closes today.
 */
internal fun AppCounting.netWorthByMonth(
    monthIds: List<String>,
    today: String,
): List<MonthNetWorth> {
    val months = monthIds.filter { monthStart.startOf(it) <= today }.distinct().sorted()
    val ends = months.map { minOf(periodEnd(it, monthStart), today) }
    return Counting.netWorthHistory(book, ends, today, currency, options).zip(months) { worth, monthId ->
        MonthNetWorth(monthId, worth.assets.totalMinor, worth.debts.totalMinor, worth.missingRates)
    }
}

/** The [count] months up to and including [currentMonthId], oldest first. */
internal fun recentMonthIds(
    currentMonthId: String,
    count: Int,
): List<String> {
    val today = parseReportMonth(currentMonthId) ?: return emptyList()
    val current = today.year * MONTHS_PER_YEAR + today.month - 1
    return (count - 1 downTo 0).map { offset ->
        val index = current - offset
        "${(index / MONTHS_PER_YEAR).toString().padStart(YEAR_LENGTH, '0')}-${(index % MONTHS_PER_YEAR + 1).toString().padStart(2, '0')}"
    }
}
