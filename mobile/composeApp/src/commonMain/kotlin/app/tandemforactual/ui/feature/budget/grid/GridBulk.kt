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

/** What a category budgeted and spent in one month, spent as a positive number. */
internal data class MonthFigures(
    val budgeted: Long,
    val spent: Long,
)

internal fun monthsBefore(
    monthId: String,
    count: Int,
): String? = (1..count).fold<Int, String?>(monthId) { month, _ -> month?.let(::previousMonthId) }

/**
 * A cell's amount after [fill], moved by [percent]: a set amount is used as typed, a change starts from what's budgeted,
 * last year from the same month a year back, and an average from what was spent in the months before. Null when there's
 * nothing to base it on.
 */
internal fun bulkAmount(
    fill: BulkFill,
    key: GridKey,
    current: Long,
    amount: Long?,
    percent: Long,
    history: (GridKey) -> MonthFigures?,
): Long? {
    if (fill == BulkFill.SET) return amount?.coerceAtLeast(0)

    fun figures(back: Int) = monthsBefore(key.monthId, back)?.let { history(GridKey(key.categoryId, it)) }
    val base =
        when (fill) {
            BulkFill.PERCENT -> current
            BulkFill.LAST_YEAR -> figures(MONTHS_PER_YEAR)?.budgeted
            else -> (1..fill.months).mapNotNull { figures(it)?.spent }.takeIf { it.isNotEmpty() }?.let { it.sum() / it.size }
        } ?: return null
    return (base * (PERCENT + percent) / PERCENT.toDouble()).roundToLong().coerceAtLeast(0)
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

/** Every month a fill over [targets] may look back to. */
internal fun bulkHistoryMonths(targets: Collection<String>): Set<String> =
    targets.flatMap { target -> (1..MONTHS_PER_YEAR).mapNotNull { monthsBefore(target, it) } }.toSet()
