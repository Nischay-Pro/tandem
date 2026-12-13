package app.tandemforactual.ui.core.state

import app.tandemforactual.data.database.AccountDayAggregate
import app.tandemforactual.ui.core.MONTHS_PER_YEAR
import app.tandemforactual.ui.core.YEAR_LENGTH
import app.tandemforactual.ui.core.format.BudgetCurrencyConverter
import app.tandemforactual.ui.core.format.daysInMonth
import app.tandemforactual.ui.core.format.monthIdOf
import app.tandemforactual.ui.core.format.parseReportMonth

/** What the accounts held at the end of a month, positive balances as assets and negative ones as debts. */
internal data class MonthNetWorth(
    val monthId: String,
    val assetsMinor: Long,
    val debtsMinor: Long,
) {
    val netMinor: Long get() = assetsMinor - debtsMinor
}

/**
 * Each month's closing assets and debts, oldest first, found by walking today's balances back through each day's
 * activity. Months after today are left out, and the current month closes today.
 */
internal fun netWorthByMonth(
    accountDays: List<AccountDayAggregate>,
    accounts: List<LiveAccountSummary>,
    monthIds: List<String>,
    todayIsoDate: String,
    converter: BudgetCurrencyConverter,
): List<MonthNetWorth> {
    val todayMonthId = monthIdOf(todayIsoDate)
    val targetMonths = monthIds.filter { it <= todayMonthId }.sortedDescending()
    if (targetMonths.isEmpty()) return emptyList()
    val balances =
        accounts
            .mapNotNull { account -> account.balanceMinor?.let { account.id to it } }
            .toMap(mutableMapOf())
    if (balances.isEmpty()) return emptyList()
    val activityByDate = accountDays.groupBy(AccountDayAggregate::date)
    val activityDates = activityByDate.keys.sortedDescending()
    var activityIndex = 0
    val monthsDescending = mutableListOf<MonthNetWorth>()
    targetMonths.forEach { monthId ->
        val month = parseReportMonth(monthId) ?: return@forEach
        val monthEndDate = "$monthId-${daysInMonth(month.year, month.month).toString().padStart(2, '0')}"
        val cutoffDate = if (monthEndDate > todayIsoDate) todayIsoDate else monthEndDate
        while (activityIndex < activityDates.size && activityDates[activityIndex] > cutoffDate) {
            activityByDate.getValue(activityDates[activityIndex]).forEach { activity ->
                if (activity.accountId in balances) {
                    balances[activity.accountId] = balances.getValue(activity.accountId) - activity.amountMinor
                }
            }
            activityIndex += 1
        }
        val converted = balances.mapNotNull { (id, balance) -> converter.convert(id, balance, monthEndDate) }
        monthsDescending += MonthNetWorth(monthId, converted.filter { it > 0 }.sum(), converted.filter { it < 0 }.sumOf { -it })
    }
    return monthsDescending.asReversed()
}

/** The [count] months up to and including the month of [todayIsoDate], oldest first. */
internal fun recentMonthIds(
    todayIsoDate: String,
    count: Int,
): List<String> {
    val today = parseReportMonth(monthIdOf(todayIsoDate)) ?: return emptyList()
    val current = today.year * MONTHS_PER_YEAR + today.month - 1
    return (count - 1 downTo 0).map { offset ->
        val index = current - offset
        "${(index / MONTHS_PER_YEAR).toString().padStart(YEAR_LENGTH, '0')}-${(index % MONTHS_PER_YEAR + 1).toString().padStart(2, '0')}"
    }
}
