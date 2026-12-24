package app.tandemforactual.ui.feature.reports
import androidx.compose.ui.graphics.Color
import app.tandemforactual.ui.core.OTHER_CATEGORY_CHART_ID
import app.tandemforactual.ui.core.format.formatReportPercentage
import app.tandemforactual.ui.design.theme.TandemPalette

internal data class CategorySpendingPoint(
    val categoryId: String,
    val category: String,
    val spendingMinor: Long,
)

internal fun categoryChartPoints(categories: List<CategorySpendingPoint>): List<CategorySpendingPoint> {
    val spending = categories.filter { it.spendingMinor > 0L }
    if (spending.size <= 1) return spending
    val total = spending.sumOf(CategorySpendingPoint::spendingMinor)
    val visible =
        spending
            .filter { it.spendingMinor.toDouble() / total.toDouble() >= 0.04 }
            .take(MAX_VISIBLE_SPENDING_CATEGORIES)
            .ifEmpty { spending.take(MAX_VISIBLE_SPENDING_CATEGORIES) }
    val visibleIds = visible.mapTo(mutableSetOf(), CategorySpendingPoint::categoryId)
    val otherAmount =
        spending
            .asSequence()
            .filterNot { it.categoryId in visibleIds }
            .sumOf(CategorySpendingPoint::spendingMinor)
    return if (otherAmount > 0L) {
        visible + CategorySpendingPoint(OTHER_CATEGORY_CHART_ID, "Other", otherAmount)
    } else {
        visible
    }
}

internal fun categoryCardRows(
    categories: List<CategorySpendingPoint>,
    limit: Int = 5,
): List<CategorySpendingPoint> {
    if (categories.size <= limit + 1) return categories
    val otherAmount = categories.drop(limit).sumOf { it.spendingMinor.coerceAtLeast(0L) }
    return categories.take(limit) + CategorySpendingPoint(OTHER_CATEGORY_CHART_ID, "Other", otherAmount)
}

/** A list row's colour: its donut slice, or the muted "Other" colour for Other and for a category the donut doesn't draw. */
internal fun categoryRowColor(
    categoryId: String,
    slices: List<String>,
    palette: TandemPalette,
): Color =
    categorySliceColor(slices.indexOf(categoryId).coerceAtLeast(0), categoryId == OTHER_CATEGORY_CHART_ID || categoryId !in slices, palette)

internal data class MonthlyMoneyPoint(
    val monthId: String,
    val month: String,
    val incomeMinor: Long,
    val spendingMinor: Long,
) {
    val netMinor: Long get() = incomeMinor - spendingMinor
}

internal data class MonthlySpendingAverage(
    val averageMinor: Long,
    val monthCount: Int,
    val isCurrentMonthSoFar: Boolean,
)

internal fun monthlySpendingAverage(
    points: List<MonthlyMoneyPoint>,
    currentMonthId: String,
): MonthlySpendingAverage? {
    val withData = points.dropWhile { it.incomeMinor == 0L && it.spendingMinor == 0L }
    val complete = withData.filter { it.monthId < currentMonthId }
    val counted = complete.ifEmpty { withData.filter { it.monthId == currentMonthId } }
    if (counted.isEmpty()) return null
    return MonthlySpendingAverage(counted.sumOf(MonthlyMoneyPoint::spendingMinor) / counted.size, counted.size, complete.isEmpty())
}

internal data class BudgetedSpentPoint(
    val categoryId: String,
    val category: String,
    val budgetedMinor: Long,
    val spentMinor: Long,
) {
    val isOverBudget: Boolean get() = spentMinor > budgetedMinor
}

internal fun categoryPercentage(
    amount: Long,
    total: Long,
): String = formatReportPercentage(if (total <= 0L || amount <= 0L) 0.0 else amount.toDouble() / total.toDouble())

private const val MAX_VISIBLE_SPENDING_CATEGORIES = 7
