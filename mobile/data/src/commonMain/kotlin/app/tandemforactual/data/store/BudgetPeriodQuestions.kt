package app.tandemforactual.data.store

import app.tandemforactual.data.planning.SpendingInsights
import kotlin.math.roundToLong
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/** One expense category in a budget month; [spentMinor] is positive and refunds make it smaller. */
data class PeriodCategory(
    val id: String,
    val name: String,
    val budgetedMinor: Long,
    val spentMinor: Long,
    val balanceMinor: Long,
)

data class PeriodMonth(
    val month: String,
    val budgetedMinor: Long,
    val spentMinor: Long,
    val categories: List<PeriodCategory>,
)

/** The months a budget question covers, oldest first and never past the current month. */
sealed interface QuestionPeriod {
    val months: List<String>

    data class Month(
        val month: String,
        val current: Boolean,
    ) : QuestionPeriod {
        override val months = listOf(month)
    }

    data class Recent(
        override val months: List<String>,
    ) : QuestionPeriod

    data class Year(
        val year: Int,
        val current: Boolean,
        override val months: List<String>,
    ) : QuestionPeriod
}

/**
 * The period in a question: `this`, `last`, `YYYY-MM`, `last-N` (the N months ending this month), `year` (this year so
 * far), `last-year` or `YYYY`. Anything else, or a time still to come, means this month.
 */
fun questionPeriod(
    text: String?,
    todayIso: String,
): QuestionPeriod {
    val current = todayIso.take(7)
    val year = current.take(4).toInt()
    val words =
        text
            ?.trim()
            ?.lowercase()
            ?.replace(' ', '-')
            .orEmpty()
    val recent =
        RECENT
            .matchEntire(words)
            ?.groupValues
            ?.get(1)
            ?.toInt()
    return when {
        words == "last" -> QuestionPeriod.Month(SpendingInsights.shiftMonth(current, -1), current = false)
        MONTH.matches(words) && words < current -> QuestionPeriod.Month(words, current = false)
        recent != null && recent in 2..MAX_RECENT_MONTHS -> QuestionPeriod.Recent(monthsBefore(current, recent - 1) + current)
        words == "year" || words == "this-year" -> yearPeriod(year, current)
        words == "last-year" -> yearPeriod(year - 1, current)
        YEAR.matches(words) && words.toInt() <= year -> yearPeriod(words.toInt(), current)
        else -> QuestionPeriod.Month(current, current = true)
    }
}

/** The [count] months just before [month], oldest first. */
fun monthsBefore(
    month: String,
    count: Int,
): List<String> = (count downTo 1).map { SpendingInsights.shiftMonth(month, -it) }

private fun yearPeriod(
    year: Int,
    current: String,
): QuestionPeriod.Year {
    val thisYear = year == current.take(4).toInt()
    val last = if (thisYear) current.substring(5, 7).toInt() else MONTHS_IN_YEAR
    return QuestionPeriod.Year(year, thisYear, (1..last).map { "$year-${it.toString().padStart(2, '0')}" })
}

/** One Actual budget month's totals and expense categories; income is left out. Null when it can't be read. */
fun periodMonth(
    month: String,
    budgetMonthJson: String,
): PeriodMonth? {
    val body = runCatching { Json.parseToJsonElement(budgetMonthJson) as? JsonObject }.getOrNull() ?: return null
    val categories =
        (body["categoryGroups"] as? JsonArray)
            .orEmpty()
            .mapNotNull { it as? JsonObject }
            .filterNot { it.flag("is_income") }
            .flatMap { (it["categories"] as? JsonArray).orEmpty().mapNotNull { category -> category as? JsonObject } }
            .filterNot { it.flag("is_income") }
            .mapNotNull { category ->
                val id = category.text("id") ?: return@mapNotNull null
                PeriodCategory(
                    id = id,
                    name = category.text("name") ?: id,
                    budgetedMinor = category.amount("budgeted"),
                    spentMinor = -category.amount("spent"),
                    balanceMinor = category.amount("balance"),
                )
            }
    return PeriodMonth(month, body.amount("totalBudgeted"), -body.amount("totalSpent"), categories)
}

/** The months of [months] this device has, oldest first; ones not synced yet are left out. */
suspend fun readPeriodMonths(
    repository: LocalBudgetRepository,
    budgetId: String,
    months: List<String>,
): List<PeriodMonth> =
    months.mapNotNull { month ->
        repository.findRecord(budgetId, "budget-month", month)?.let { it.localJson ?: it.remoteJson }?.let { periodMonth(month, it) }
    }

/** The category [text] names, by ID or by name ignoring case, as the newest month knows it. */
fun findPeriodCategory(
    months: List<PeriodMonth>,
    text: String,
): PeriodCategory? {
    val wanted = text.trim()
    val categories = months.reversed().flatMap { it.categories }
    return categories.firstOrNull { it.id == wanted } ?: categories.firstOrNull { it.name.trim().equals(wanted, ignoreCase = true) }
}

data class PeriodTotal(
    val spentMinor: Long,
    val budgetedMinor: Long,
    val months: Int,
)

/** What was spent and budgeted over [months], in [categoryId] or across the budget. */
fun periodTotal(
    months: List<PeriodMonth>,
    categoryId: String?,
): PeriodTotal {
    val figures = months.map { month -> month.figures(categoryId) }
    return PeriodTotal(figures.sumOf { it.first }, figures.sumOf { it.second }, months.size)
}

/** One month's spending against the average of the months before it; [differenceMinor] is negative when less was spent. */
data class AverageComparison(
    val spentMinor: Long,
    val averageMinor: Long,
    val months: Int,
) {
    val differenceMinor: Long get() = spentMinor - averageMinor
}

/** [month] against the average of [earlier], in [categoryId] or across the budget; null without earlier months. */
fun averageComparison(
    month: PeriodMonth,
    earlier: List<PeriodMonth>,
    categoryId: String?,
): AverageComparison? {
    if (earlier.isEmpty()) return null
    val average = (earlier.sumOf { it.figures(categoryId).first }.toDouble() / earlier.size).roundToLong()
    return AverageComparison(month.figures(categoryId).first, average, earlier.size)
}

data class PeriodSpending(
    val id: String,
    val name: String,
    val spentMinor: Long,
)

/** The categories that took the most spending over [months], biggest first; ones refunds left at zero or less don't count. */
fun topSpending(
    months: List<PeriodMonth>,
    limit: Int,
): List<PeriodSpending> =
    months
        .flatMap { it.categories }
        .groupBy { it.id }
        .map { (id, entries) -> PeriodSpending(id, entries.last().name, entries.sumOf { it.spentMinor }) }
        .filter { it.spentMinor > 0 }
        .sortedByDescending { it.spentMinor }
        .take(limit)

/** A category that ended [months] of the period over budget, by [overMinor] in all. */
data class PeriodOverBudget(
    val id: String,
    val name: String,
    val months: Int,
    val overMinor: Long,
)

/** Categories that ended any of [months] over budget, the ones over most often first, then by how far over they went. */
fun overBudgetCategories(months: List<PeriodMonth>): List<PeriodOverBudget> =
    months
        .flatMap { it.categories }
        .filter { it.balanceMinor < 0 }
        .groupBy { it.id }
        .map { (id, entries) -> PeriodOverBudget(id, entries.last().name, entries.size, -entries.sumOf { it.balanceMinor }) }
        .sortedWith(compareByDescending<PeriodOverBudget> { it.months }.thenByDescending { it.overMinor })

private fun PeriodMonth.figures(categoryId: String?): Pair<Long, Long> {
    if (categoryId == null) return spentMinor to budgetedMinor
    val category = categories.firstOrNull { it.id == categoryId }
    return (category?.spentMinor ?: 0L) to (category?.budgetedMinor ?: 0L)
}

private fun JsonObject.flag(name: String): Boolean = (this[name] as? JsonPrimitive)?.booleanOrNull == true

private fun JsonObject.text(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull

private fun JsonObject.amount(name: String): Long = (this[name] as? JsonPrimitive)?.longOrNull ?: 0L

private val MONTH = Regex("^[0-9]{4}-(0[1-9]|1[0-2])$")
private val YEAR = Regex("^[0-9]{4}$")
private val RECENT = Regex("^last-([0-9]{1,2})(-months?)?$")
private const val MAX_RECENT_MONTHS = 24
private const val MONTHS_IN_YEAR = 12
