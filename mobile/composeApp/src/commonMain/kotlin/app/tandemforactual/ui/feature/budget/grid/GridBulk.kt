package app.tandemforactual.ui.feature.budget.grid

import app.tandemforactual.ui.core.HALF_YEAR_MONTHS
import app.tandemforactual.ui.core.MONTHS_PER_YEAR
import app.tandemforactual.ui.core.PERCENT
import app.tandemforactual.ui.core.QUARTER_MONTHS
import app.tandemforactual.ui.feature.budget.previousMonthId
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_amount
import app.tandemforactual.ui.generated.resources.budget_bulk_average_12
import app.tandemforactual.ui.generated.resources.budget_bulk_average_3
import app.tandemforactual.ui.generated.resources.budget_bulk_average_6
import app.tandemforactual.ui.generated.resources.budget_bulk_change_by_percent
import app.tandemforactual.ui.generated.resources.budget_bulk_last_year
import kotlin.math.roundToLong
import org.jetbrains.compose.resources.StringResource

/** Ways to fill a block of budget cells at once; [months] is how far back an average looks. */
internal enum class BulkFill(
    val label: StringResource,
    val months: Int,
) {
    SET(Res.string.budget_amount, 0),
    PERCENT(Res.string.budget_bulk_change_by_percent, 0),
    LAST_YEAR(Res.string.budget_bulk_last_year, 0),
    AVERAGE_3(Res.string.budget_bulk_average_3, QUARTER_MONTHS),
    AVERAGE_6(Res.string.budget_bulk_average_6, HALF_YEAR_MONTHS),
    AVERAGE_12(Res.string.budget_bulk_average_12, MONTHS_PER_YEAR),
}

/** What a category budgeted in one month and its activity there, spending below zero. */
internal data class MonthFigures(
    val budgeted: Long,
    val activity: Long,
)

/**
 * What a fill reads besides the cells: each category's [figures] by month, the [firstActivity] month of each category,
 * the earliest it was budgeted or had activity, and the [currentMonth].
 */
internal class BulkHistory(
    val figures: Map<GridKey, MonthFigures> = emptyMap(),
    val firstActivity: Map<String, String> = emptyMap(),
    val currentMonth: String = "",
    /** False until the months a fill reads were read; a fill before that would propose nothing for earlier months. */
    val loaded: Boolean = true,
)

internal fun monthsBefore(
    monthId: String,
    count: Int,
): String? = (1..count).fold<Int, String?>(monthId) { month, _ -> month?.let(::previousMonthId) }

/**
 * The months an average over [count] months for [monthId] reads, newest first, as Actual picks them: from the month
 * before, or last month when that is this month or later, back to the category's first activity at the latest.
 */
internal fun averageMonths(
    monthId: String,
    count: Int,
    currentMonth: String,
    firstActivity: String?,
): List<String> {
    val before = previousMonthId(monthId)
    val start = if (before != null && before >= currentMonth) previousMonthId(currentMonth) else before
    val cutoff = firstActivity?.takeIf { start != null && it <= start }
    return generateSequence(start, ::previousMonthId).take(count).takeWhile { cutoff == null || it >= cutoff }.toList()
}

/**
 * A cell's amount after [fill], moved by [percent]: a set amount is used as typed, a change starts from what's budgeted,
 * last year from the same month a year back, and an average from the category's activity in [averageMonths], a month
 * without figures counting as nothing, rounded half up as Actual rounds it. Only an average can go below zero, as Actual
 * budgets a category whose refunds outweigh its spending below zero. Null when there's nothing to base it on.
 */
internal fun bulkAmount(
    fill: BulkFill,
    key: GridKey,
    current: Long,
    amount: Long?,
    percent: Long,
    history: BulkHistory,
): Long? {
    if (fill == BulkFill.SET) return amount?.coerceAtLeast(0)
    val base =
        when (fill) {
            BulkFill.PERCENT -> current
            BulkFill.LAST_YEAR -> monthsBefore(key.monthId, MONTHS_PER_YEAR)?.let { history.figures[GridKey(key.categoryId, it)] }?.budgeted
            else -> average(key, fill.months, history)
        } ?: return null
    val moved = (base * (PERCENT + percent) / PERCENT.toDouble()).roundToLong()
    return if (fill.months > 0) moved else moved.coerceAtLeast(0)
}

private fun average(
    key: GridKey,
    count: Int,
    history: BulkHistory,
): Long {
    val months = averageMonths(key.monthId, count, history.currentMonth, history.firstActivity[key.categoryId])
    if (months.isEmpty()) return 0L
    val sum = months.sumOf { history.figures[GridKey(key.categoryId, it)]?.activity ?: 0L }
    return -(2 * sum + months.size).floorDiv(2L * months.size)
}

/** What a cell is filled with: the proposed amount until its field is touched, then what was typed; blank means unchanged. */
internal fun bulkTarget(
    edited: String?,
    parse: (String) -> Long?,
    proposed: () -> Long?,
): Long? =
    when (edited) {
        null -> proposed()
        else -> edited.takeIf { it.isNotBlank() }?.let(parse)
    }

/** Every month a fill over [targets] may look back to in [currentMonth]. */
internal fun bulkHistoryMonths(
    targets: Collection<String>,
    currentMonth: String,
): Set<String> =
    targets
        .flatMap { target ->
            averageMonths(target, MONTHS_PER_YEAR, currentMonth, null) +
                listOfNotNull(monthsBefore(target, MONTHS_PER_YEAR))
        }.toSet()
