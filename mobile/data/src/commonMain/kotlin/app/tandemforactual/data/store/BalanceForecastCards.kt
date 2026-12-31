package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.actual.UnsupportedRuleException
import app.tandemforactual.data.calendar.CivilCalendar
import app.tandemforactual.data.formula.FormulaBudget
import app.tandemforactual.data.formula.ReportConditions
import app.tandemforactual.data.formula.UnsupportedFilterException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/**
 * One line on a balance forecast card: its balance at each of the card's dates, null where it has none, and its last and
 * lowest points. [name] is as the card saves it, blank for a line that wasn't named or a card that compares nothing.
 */
data class BalanceForecastLine(
    val name: String,
    val values: List<Long?>,
    val ending: BalanceForecastPoint?,
    val lowest: BalanceForecastPoint?,
)

/**
 * A balance forecast card worked out as Actual's card does. [start] and [end] are the months or days the card shows,
 * days when [fromToday]. [dates] are the chart's days or months, and [lines] one line, or the named lines it [compared].
 * [today] is the day or month Actual marks on the chart. [scheduled] counts the scheduled payments in the first line, and
 * [filtered] says whether the card filters its transactions. [unsupported] is true when the card needs a filter or a rule
 * Tandem can't run, and [missingRates] are the currencies left out for want of a rate.
 */
data class BalanceForecastCardData(
    val start: String,
    val end: String,
    val fromToday: Boolean,
    val dates: List<String>,
    val lines: List<BalanceForecastLine>,
    val compared: Boolean,
    val today: String,
    val zeroBased: Boolean,
    val trackingBudget: Boolean,
    val filtered: Boolean,
    val scheduled: Int,
    val missingRates: Set<String>,
    val unsupported: Boolean,
)

/**
 * Works out balance forecast cards from the budget's [schedules] and [rules] records, following the server's [release].
 * A card set to forecast from the budget's plans does so only in a [trackingBudget], as in Actual.
 */
class BalanceForecastCards(
    private val release: ActualRelease,
    private val trackingBudget: Boolean,
    private val schedules: List<JsonObject>,
    private val rules: List<JsonObject>,
) {
    private val open = forecastSchedules(schedules, rules)

    /** The card for [meta] over this budget, amounts in other currencies converted by the counting module. */
    fun card(
        meta: BalanceForecastCardMeta,
        budget: FormulaBudget,
        currencies: SummaryCurrencies,
    ): BalanceForecastCardData {
        val tracking = meta.trackingBudget && trackingBudget
        val range = forecastRange(meta, tracking, release, budget.today)
        val series = meta.series.takeIf { release.forecastLines && !tracking && it.isNotEmpty() }
        val requests =
            series?.map { ForecastRequest(it.accounts, it.conditions, it.conditionsOp) }
                ?: listOf(ForecastRequest(meta.accounts, meta.conditions, meta.conditionsOp))
        val missingRates = LinkedHashSet<String>()
        val total =
            ForecastTotal { balances, date ->
                val money =
                    currencies.currency.total(
                        balances.map { (account, balance) ->
                            balance to currencies.accountCurrencies[account]
                        },
                        date,
                    )
                missingRates += money.unconverted.keys
                money.totalMinor
            }
        val run = ForecastRun(budget, ForecastWindow(range.startDate, range.endDate, budget.today), total)
        val forecasts =
            try {
                requests.map { if (tracking) run.tracking() else run.schedules(it) }
            } catch (_: UnsupportedFilterException) {
                null
            } catch (_: UnsupportedRuleException) {
                null
            }
        val charts = forecasts.orEmpty().map { forecastChart(it, range.start, range.end, meta.daily, total) }
        val dates = charts.flatMap { chart -> chart.map { it.date } }.distinct().sorted()
        return BalanceForecastCardData(
            start = range.start,
            end = range.end,
            fromToday = range.fromToday,
            dates = dates,
            lines = charts.mapIndexed { index, chart -> forecastLine(series?.get(index)?.name.orEmpty(), chart, dates) },
            compared = series != null,
            today = if (release.forecastLines && meta.daily) budget.today else budget.today.take(CivilCalendar.MONTH_TEXT_LENGTH),
            zeroBased = meta.zeroBased,
            trackingBudget = tracking,
            filtered = !tracking && meta.filtered,
            scheduled = forecasts?.firstOrNull()?.let { forecastScheduledCount(it, range.start, range.end, meta.daily) } ?: 0,
            missingRates = missingRates,
            unsupported = forecasts == null,
        )
    }

    private class ForecastRequest(
        val accounts: List<String>?,
        val conditions: JsonArray,
        val conditionsOp: String?,
    )

    /** `forecast/generate` over one budget and range. */
    private inner class ForecastRun(
        private val budget: FormulaBudget,
        private val window: ForecastWindow,
        private val total: ForecastTotal,
    ) {
        private val balances = budget.transactions.groupBy { it.account }.mapValues { (_, rows) -> rows.sumOf { it.amount } }
        private val simulated by lazy { ForecastRules(rules, schedules, budget, release.percentSplitsAddUp) }

        fun tracking(): List<ForecastDataPoint> {
            val onBudget = forecastAccounts(null, JsonArray(emptyList()), null, budget, balances).filterNot { it.offBudget }
            return trackingForecast(total.of(onBudget.associate { it.id to it.balance }, budget.today), window, budget)
        }

        fun schedules(request: ForecastRequest): List<ForecastDataPoint> {
            ReportConditions.requireSupported(request.conditions)
            val conditions = budget.expandAccountGroups(request.conditions)
            val match = ReportConditions.matcher(conditions, request.conditionsOp, budget.release)
            val picked = forecastAccounts(request.accounts, conditions, request.conditionsOp, budget, balances)
            if (picked.isEmpty()) return emptyList()
            val unassigned = request.accounts == null
            val accounts = if (unassigned) picked + ForecastAccount(UNASSIGNED_ACCOUNT, false, 0L) else picked
            val ids = accounts.mapTo(HashSet()) { it.id }
            val transactions = budget.transactions.filter { it.account in ids && match(it) }
            val kept = transactions.mapNotNullTo(HashSet()) { it.id }
            val links = budget.scheduled.filter { release.forecastScheduleLinks || it.first in kept }.groupBy({ it.second }, { it.third })
            val occurrences =
                ForecastOccurrences(simulated, budget, accounts.associateBy { it.id })
                    .of(open.filter { unassigned || it.account != UNASSIGNED_ACCOUNT }, window.endDate, links)
            return projectForecast(accounts, transactions, occurrences, match, window, release.forecastScheduleLinks)
        }
    }
}

private fun forecastLine(
    name: String,
    chart: List<BalanceForecastPoint>,
    dates: List<String>,
): BalanceForecastLine {
    val byDate = chart.associate { it.date to it.balance }
    return BalanceForecastLine(name, dates.map { byDate[it] }, chart.lastOrNull(), chart.minByOrNull { it.balance })
}
