package app.tandemforactual.data.formula

import app.tandemforactual.data.actual.ActualAmounts
import app.tandemforactual.data.actual.ActualMonths
import app.tandemforactual.data.calendar.CivilCalendar
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** A formula card's named queries over the budget, read as Actual's formula cards read them. */
internal class FormulaCardData(
    private val budget: FormulaBudget,
    private val queries: JsonObject,
) : FormulaData {
    override val regexFunctions get() = budget.release.formulaRegex

    private val frames = ReportTimeFrame(budget.today)
    private val month = budget.today.take(CivilCalendar.MONTH_TEXT_LENGTH)
    private val categorySelection = FormulaCategorySelection(budget)
    private val budgetTotals = FormulaBudgetTotals(budget)

    private fun query(name: String): JsonObject? = queries[name] as? JsonObject

    private fun matching(query: JsonObject): List<ReportTransaction> {
        val frame = (query["timeFrame"] as? JsonObject)?.takeIf { !it.field("mode").isNullOrEmpty() }
        val days = frame?.let(frames::days)
        val match = ReportConditions.matcher(query["conditions"] as? JsonArray, query.field("conditionsOp"), budget.release)
        return budget.transactions.filter { t -> (days == null || (t.date >= days.first && t.date <= days.second)) && match(t) }
    }

    override fun querySum(name: String): Double =
        query(name)?.let { q -> ActualAmounts.toMajor(matching(q).sumOf { it.amount }.toDouble()) } ?: 0.0

    override fun queryCount(name: String): Double = query(name)?.let { q -> matching(q).size.toDouble() } ?: 0.0

    override fun queryStart(name: String): String = timeFrame(name)?.let { frames.range(it).first } ?: month

    override fun queryEnd(name: String): String = timeFrame(name)?.let { frames.range(it).second } ?: month

    private fun timeFrame(name: String): JsonObject? = query(name)?.get("timeFrame") as? JsonObject

    override fun balanceOf(account: String): Double {
        val found = budget.accounts.firstOrNull { it.field("id") == account } ?: budget.accounts.firstOrNull { it.field("name") == account }
        val id = found?.field("id") ?: return 0.0
        return ActualAmounts.toMajor(
            budget.transactions
                .filter { it.account == id }
                .sumOf { it.amount }
                .toDouble(),
        )
    }

    override fun queryCategories(name: String): List<String> = query(name)?.let(categorySelection::categories).orEmpty()

    override fun budget(
        dimension: String,
        categories: List<String>,
        start: String,
        end: String,
    ): Double {
        require(dimension in DIMENSIONS && MONTH.matches(start) && MONTH.matches(end))
        return ActualAmounts.toMajor(budgetTotals.total(dimension, categories, start, end))
    }
}

private class FormulaCategorySelection(
    private val budget: FormulaBudget,
) {
    fun categories(query: JsonObject): List<String> {
        val conditions =
            (query["conditions"] as? JsonArray)
                .orEmpty()
                .mapNotNull { it as? JsonObject }
                .filter { it.field("customName").isNullOrEmpty() && it.field("field") in setOf("category", "category_group") }
        ReportConditions.requireSupported(conditions)
        if (conditions.isEmpty()) {
            return budget.categories.filter { it.flag("is_income") != true && it.flag("hidden") != true }.mapNotNull { it.field("id") }
        }
        val sets = conditions.map { condition -> budget.categories.filter { matches(condition, it) }.mapNotNull { it.field("id") } }
        return if (query.field("conditionsOp") == "or") {
            sets.flatten().distinct()
        } else {
            sets.first().filter { id -> sets.all { id in it } }
        }
    }

    private fun matches(
        condition: JsonObject,
        category: JsonObject,
    ): Boolean {
        val group = condition.field("field") == "category_group"
        val key = if (group) category.field("group_id") else category.field("id")
        val label = (if (group) budget.groupNames[key] ?: key else category.field("name")).orEmpty().lowercase()
        val value = condition["value"]
        val text = (value as? JsonPrimitive)?.contentOrNull
        val list = (value as? JsonArray).orEmpty().map { (it as? JsonPrimitive)?.contentOrNull }
        return when (condition.field("op")) {
            "is" -> text == key
            "isNot" -> text != key
            "oneOf" -> key in list
            "notOneOf" -> key !in list
            "contains" -> label.contains(text.orEmpty().lowercase())
            "doesNotContain" -> !label.contains(text.orEmpty().lowercase())
            else -> runCatching { Regex(text.orEmpty(), RegexOption.IGNORE_CASE) }.getOrNull()?.containsMatchIn(label) == true
        }
    }
}

/**
 * `BUDGET_QUERY` as Actual reads its month sheet, where an income category only has what it received, even in a tracking
 * budget, and a category's goal is the one its templates last set for the month.
 */
private class FormulaBudgetTotals(
    private val budget: FormulaBudget,
) {
    private val income =
        budget.categories
            .filter { it.flag("is_income") == true }
            .mapNotNull { it.field("id") }
            .toSet()

    fun total(
        dimension: String,
        categories: List<String>,
        start: String,
        end: String,
    ): Double {
        val first = start.take(CivilCalendar.MONTH_TEXT_LENGTH)
        val months = ActualMonths.rangeInclusive(first, end.take(CivilCalendar.MONTH_TEXT_LENGTH)).ifEmpty { listOf(first) }
        SUMMED[dimension]?.let { cell -> return months.sumOf { m -> categories.sumOf { number(m, it, cell) } } }
        var running = carried(ActualMonths.add(first, -1), categories)
        val startBalance = running
        var endBalance = running
        months.forEach { month ->
            endBalance = categories.sumOf { number(month, it, "budget") + number(month, it, "spent") } + running
            running = carried(month, categories)
        }
        return if (dimension == "balance_start") startBalance else endBalance
    }

    private fun number(
        month: String,
        category: String,
        cell: String,
    ): Double = if (category in income && cell != "spent") 0.0 else budget.monthCell(month, category, cell) as? Double ?: 0.0

    private fun carried(
        month: String,
        categories: List<String>,
    ): Double =
        categories.sumOf { category ->
            val leftover = number(month, category, "leftover")
            val carries = budget.monthCell(month, category, "carryover") == true
            if (leftover > 0 || (leftover < 0 && carries)) leftover else 0.0
        }
}

/** The dimensions that add up one sheet cell over the months, with that cell: what was budgeted, spent, or set as a goal. */
private val SUMMED = mapOf("budgeted" to "budget", "spent" to "spent", "goal" to "goal")

private val DIMENSIONS = SUMMED.keys + setOf("balance_start", "balance_end")

private val MONTH = Regex("""\d{4}-\d{2}.*""")
