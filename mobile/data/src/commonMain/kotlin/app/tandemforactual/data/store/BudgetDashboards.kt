package app.tandemforactual.data.store

import app.tandemforactual.data.flow.SankeyCardMeta
import app.tandemforactual.data.flow.sankeyCardMeta
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/** A card on a dashboard set up in Actual, with its name and, for text, formula and Sankey cards, what it holds. */
data class BudgetDashboardCard(
    val id: String,
    val type: String,
    val title: String,
    val text: String?,
    val width: Long,
    val formula: FormulaCardMeta?,
    val sankey: SankeyCardMeta?,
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
        "summary-card" to "Summary",
        "calendar-card" to "Calendar",
        "custom-report" to "Custom report",
        FORMULA_CARD to "Formula",
        SANKEY_CARD to "Sankey",
    )

private const val SANKEY_CARD = "sankey-card"
