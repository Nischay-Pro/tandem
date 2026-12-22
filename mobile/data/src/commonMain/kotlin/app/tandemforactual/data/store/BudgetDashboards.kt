package app.tandemforactual.data.store

import app.tandemforactual.data.flow.SankeyCardMeta
import app.tandemforactual.data.flow.sankeyCardMeta
import app.tandemforactual.data.json.longOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * A card on a dashboard set up in Actual, with its name and, for text, formula, Sankey, summary, calendar, Age of Money,
 * crossover, Monte Carlo and balance forecast cards, what it holds.
 */
data class BudgetDashboardCard(
    val id: String,
    val type: String,
    val title: String,
    val text: String?,
    val width: Long,
    val formula: FormulaCardMeta?,
    val sankey: SankeyCardMeta?,
    val summary: SummaryCardMeta?,
    val report: DashboardReportMeta?,
    val crossover: CrossoverCardMeta?,
    val monteCarlo: MonteCarloCardMeta?,
    val balanceForecast: BalanceForecastCardMeta?,
)

/** One dashboard page and its cards, top to bottom and left to right as the desktop lays them out. */
data class BudgetDashboardPage(
    val id: String,
    val name: String,
    val cards: List<BudgetDashboardCard>,
)

/** The budget's dashboards by name; cards on no known page go on the first one, and with no pages a single one is made. */
suspend fun LocalBudgetRepository.readDashboards(budgetId: String): List<BudgetDashboardPage> {
    val pages =
        findRecords(budgetId, "dashboard-page")
            .mapNotNull { it.body() }
            .map { (it.string("id") ?: "") to (it.string("name") ?: "Dashboard") }
            .sortedWith(compareBy({ it.second }, { it.first }))
            .ifEmpty { listOf("" to "Dashboard") }
    val cards =
        findRecords(budgetId, "dashboard-card")
            .mapNotNull { it.body() }
            .sortedWith(compareBy({ it.number("y") }, { it.number("x") }, { it.string("id") }))
            .groupBy { card -> card.string("page")?.takeIf { page -> pages.any { it.first == page } } ?: pages.first().first }
    return pages.map { (id, name) -> BudgetDashboardPage(id, name, cards[id].orEmpty().map(::dashboardCard)) }
}

private fun dashboardCard(body: JsonObject): BudgetDashboardCard {
    val type = body.string("type").orEmpty()
    val meta = body.string("meta")?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() }
    return BudgetDashboardCard(
        id = body.string("id").orEmpty(),
        type = type,
        title = meta?.string("name")?.takeIf(String::isNotBlank) ?: DEFAULT_TITLES[type] ?: "Card",
        text = meta?.string("content"),
        width = body.number("width"),
        formula = if (type == FORMULA_CARD) formulaCardMeta(meta) else null,
        sankey = if (type == SANKEY_CARD) sankeyCardMeta(meta) else null,
        summary = if (type == SUMMARY_CARD) summaryCardMeta(meta) else null,
        report = if (type == CALENDAR_CARD || type == AGE_OF_MONEY_CARD) dashboardReportMeta(meta) else null,
        crossover = if (type == CROSSOVER_CARD) crossoverCardMeta(meta) else null,
        monteCarlo = if (type == MONTE_CARLO_CARD) monteCarloCardMeta(meta) else null,
        balanceForecast = if (type == BALANCE_FORECAST_CARD) balanceForecastCardMeta(meta) else null,
    )
}

private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

private fun JsonObject.number(key: String): Long = (this[key] as? JsonPrimitive)?.longOrNull ?: 0L

private val DEFAULT_TITLES =
    mapOf(
        "net-worth-card" to "Net worth",
        "cash-flow-card" to "Cash flow",
        "spending-card" to "Monthly spending",
        "markdown-card" to "Text",
        SUMMARY_CARD to "Summary",
        CALENDAR_CARD to "Calendar",
        CUSTOM_REPORT_CARD to "Custom report",
        FORMULA_CARD to "Formula",
        SANKEY_CARD to "Sankey",
        "budget-analysis-card" to "Budget analysis",
        AGE_OF_MONEY_CARD to "Age of Money",
        CROSSOVER_CARD to "Crossover point",
        MONTE_CARLO_CARD to "Monte Carlo Analysis",
        BALANCE_FORECAST_CARD to "Balance Forecast",
    )

private const val SANKEY_CARD = "sankey-card"
private const val SUMMARY_CARD = "summary-card"

/** Actual's type for a calendar card: each day's money in and out. */
const val CALENDAR_CARD = "calendar-card"

/** Actual's type for an Age of Money card. */
const val AGE_OF_MONEY_CARD = "age-of-money-card"

/** Actual's type for a card that shows one of Actual's custom reports. */
const val CUSTOM_REPORT_CARD = "custom-report"

/** Actual's type for a crossover card: when savings could pay for monthly expenses. */
const val CROSSOVER_CARD = "crossover-card"

/** Actual's type for a Monte Carlo card: the chance a retirement plan's money lasts, from thousands of simulated markets. */
const val MONTE_CARLO_CARD = "monte-carlo-card"

/** Actual's type for a balance forecast card: balances projected from scheduled payments or a tracking budget's plans. */
const val BALANCE_FORECAST_CARD = "balance-forecast-card"
