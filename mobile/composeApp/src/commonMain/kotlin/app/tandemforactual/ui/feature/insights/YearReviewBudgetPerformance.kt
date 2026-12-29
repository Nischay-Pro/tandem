package app.tandemforactual.ui.feature.insights

import kotlin.math.abs

internal data class YearReviewBudgetPerformance(
    val budgetedMinor: Long,
    val spentMinor: Long,
    val monthsWithBudget: Int,
) {
    val hasUsefulBudget: Boolean get() = monthsWithBudget > 0 && budgetedMinor > 0L
}

/**
 * Only months with both a budget and spending, so months budgeted before anything was recorded don't dilute the share.
 * [budgetedByMonth] is keyed 1 to 12 and [spentByMonth] starts at January.
 */
internal fun yearReviewBudgetPerformance(
    budgetedByMonth: Map<Int, Long>,
    spentByMonth: List<Long>,
): YearReviewBudgetPerformance? {
    val compared =
        spentByMonth
            .mapIndexed { index, spent -> (budgetedByMonth[index + 1] ?: 0L) to spent }
            .filter { (budgeted, spent) -> budgeted != 0L && spent != 0L }
    if (compared.isEmpty()) return null
    return YearReviewBudgetPerformance(
        budgetedMinor = compared.sumOf { abs(it.first) },
        spentMinor = compared.sumOf { it.second }.coerceAtLeast(0L),
        monthsWithBudget = compared.size,
    )
}
