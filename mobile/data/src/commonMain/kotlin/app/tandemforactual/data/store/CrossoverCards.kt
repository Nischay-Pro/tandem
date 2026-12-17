package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ActualMonths
import app.tandemforactual.data.calendar.CivilCalendar
import app.tandemforactual.data.counting.MoneyTally
import app.tandemforactual.data.formula.FormulaBudget
import app.tandemforactual.data.formula.ReportTimeFrame
import app.tandemforactual.data.formula.ReportTransaction
import app.tandemforactual.data.formula.SLIDING_WINDOW
import app.tandemforactual.data.formula.field
import app.tandemforactual.data.formula.flag
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * One month on a crossover card's chart: what the savings would pay each month at the safe withdrawal rate, the month's
 * expenses, and the savings. Projected months also carry the expenses with the card's adjustment, which the income must reach.
 */
data class CrossoverPoint(
    val month: String,
    val investmentIncome: Long,
    val expenses: Long,
    val nestEgg: Long,
    val adjustedExpenses: Long?,
    val projected: Boolean,
)

/**
 * A crossover card worked out as Actual's card does: [points] over the card's months and then projected, [crossoverMonth]
 * when investment income first covers the adjusted expenses, and [yearsToRetire] until then. Both are null when the
 * projection doesn't get there within 50 years. [missingRates] are the currencies left out for want of a rate.
 */
data class CrossoverCardData(
    val points: List<CrossoverPoint>,
    val crossoverMonth: String?,
    val yearsToRetire: Double?,
    val missingRates: Set<String>,
)

/** A crossover card over this budget: the chosen expense categories against what the chosen accounts' savings would pay. */
fun crossoverCard(
    meta: CrossoverCardMeta,
    budget: FormulaBudget,
    currencies: SummaryCurrencies,
): CrossoverCardData {
    val months = crossoverMonths(meta.timeFrame, budget)
    val accounts = (meta.incomeAccountIds ?: budget.accounts.mapNotNull { it.field("id") }).distinct()
    if (months == null || accounts.isEmpty()) return CrossoverCardData(emptyList(), null, null, emptySet())
    val missingRates = LinkedHashSet<String>()
    val expenses = monthlyExpenses(expenseCategories(meta, budget), budget, months, currencies, missingRates)
    val balances = monthEndBalances(accounts, budget, months, currencies, missingRates)
    return crossoverProjection(meta, CrossoverHistory(months, months.map { expenses[it] ?: 0L }, balances), budget.today)
        .copy(missingRates = missingRates)
}

/** The months a card's history covers, as Actual's card clamps them, or null when nothing before this month is recorded. */
internal fun crossoverMonths(
    frame: JsonObject,
    budget: FormulaBudget,
): List<String>? {
    val month = budget.today.take(CivilCalendar.MONTH_TEXT_LENGTH)
    val latest = ActualMonths.add(month, -1)
    val earliest =
        budget.transactions
            .map { it.date.take(CivilCalendar.MONTH_TEXT_LENGTH) }
            .filter { it.length == CivilCalendar.MONTH_TEXT_LENGTH }
            .minOrNull() ?: latest
    if (earliest > latest) return null
    val bounds =
        mapOf(
            "start" to JsonPrimitive(frame.field("start") ?: ActualMonths.add(month, -DEFAULT_HISTORY_MONTHS)),
            "end" to JsonPrimitive(frame.field("end") ?: latest),
        )
    val timeFrame = ReportTimeFrame(budget.today)

    fun clamp(value: String) = value.take(CivilCalendar.MONTH_TEXT_LENGTH).coerceIn(earliest, latest)

    val (first, last) =
        when (val mode = frame.field("mode") ?: FULL_MODE) {
            FULL_MODE -> {
                earliest to latest
            }

            SLIDING_WINDOW -> {
                timeFrame.range(JsonObject(bounds)).let { (start, end) ->
                    clamp(monthBefore(start)) to clamp(monthBefore(end))
                }
            }

            else -> {
                timeFrame.range(JsonObject(bounds + ("mode" to JsonPrimitive(mode)))).let { (start, end) -> clamp(start) to clamp(end) }
            }
        }
    return ActualMonths.rangeInclusive(first, maxOf(first, last))
}

private fun monthBefore(value: String): String = ActualMonths.add(value.take(CivilCalendar.MONTH_TEXT_LENGTH), -1)

/** The categories a card counts as expenses: the ones it picked, or every expense category, hidden ones only when asked. */
private fun expenseCategories(
    meta: CrossoverCardMeta,
    budget: FormulaBudget,
): Set<String> {
    val picked = meta.expenseCategoryIds
    return budget.categories
        .filter { category -> picked?.contains(category.field("id")) ?: (category.flag("is_income") != true) }
        .filter { meta.showHiddenCategories || it.flag("hidden") != true }
        .mapNotNullTo(HashSet()) { it.field("id") }
}

/** Each month's spending in [categories] as a positive number, refunds netted, converted by the counting module. */
private fun monthlyExpenses(
    categories: Set<String>,
    budget: FormulaBudget,
    months: List<String>,
    currencies: SummaryCurrencies,
    missingRates: MutableSet<String>,
): Map<String, Long> {
    val first = "${months.first()}-01"
    val last = lastDayOfMonth(months.last())
    return budget.transactions
        .filter { it.category in categories && it.date in first..last }
        .groupBy { it.date.take(CivilCalendar.MONTH_TEXT_LENGTH) }
        .mapValues { (_, rows) -> -converted(rows, currencies, missingRates) }
}

private fun converted(
    rows: List<ReportTransaction>,
    currencies: SummaryCurrencies,
    missingRates: MutableSet<String>,
): Long {
    val tally = MoneyTally(currencies.currency)
    rows.forEach { tally.add(it.amount, it.account?.let(currencies.accountCurrencies::get), it.date) }
    missingRates += tally.unconverted.keys
    return tally.money().totalMinor
}

/** The chosen accounts' balance at the end of each month, added up by the counting module at the month's last day. */
private fun monthEndBalances(
    accounts: List<String>,
    budget: FormulaBudget,
    months: List<String>,
    currencies: SummaryCurrencies,
    missingRates: MutableSet<String>,
): List<Long> {
    val last = lastDayOfMonth(months.last())
    val changes =
        budget.transactions
            .filter { it.account in accounts && it.date <= last }
            .groupBy { it.account.orEmpty() }
            .mapValues { (_, rows) ->
                rows
                    .groupBy(
                        { maxOf(it.date.take(CivilCalendar.MONTH_TEXT_LENGTH), months.first()) },
                        { it.amount },
                    ).mapValues { it.value.sum() }
            }
    val running = LongArray(accounts.size)
    return months.map { month ->
        accounts.forEachIndexed { index, account -> running[index] += changes[account]?.get(month) ?: 0L }
        val balances = accounts.mapIndexed { index, account -> running[index] to currencies.accountCurrencies[account] }
        val money = currencies.currency.total(balances, lastDayOfMonth(month))
        missingRates += money.unconverted.keys
        money.totalMinor
    }
}

/** A card's months with their expenses and month-end savings, oldest first. */
internal class CrossoverHistory(
    val months: List<String>,
    val expenses: List<Long>,
    val balances: List<Long>,
)

private const val DEFAULT_HISTORY_MONTHS = 120
