package app.tandemforactual.ui.feature.budget.components

import app.tandemforactual.ui.core.state.LiveCategorySummary

internal enum class AssignQuickFill {
    LAST_MONTH,
    LAST_MONTH_SPENDING,
    COVER_OVERSPENDING,
    ALL_TO_BUDGET,
}

/** The amounts the assign sheet fills in with one tap, each as the category's new total for the month. */
internal fun assignQuickFills(
    category: LiveCategorySummary,
    lastMonthAssignedMinor: Long?,
    lastMonthSpentMinor: Long?,
    toBudgetMinor: Long?,
): List<Pair<AssignQuickFill, Long>> =
    buildList {
        lastMonthAssignedMinor?.takeIf { it > 0L }?.let { add(AssignQuickFill.LAST_MONTH to it) }
        lastMonthSpentMinor?.takeIf { it > 0L }?.let { add(AssignQuickFill.LAST_MONTH_SPENDING to it) }
        if (category.balanceMinor < 0L) add(AssignQuickFill.COVER_OVERSPENDING to category.assignedMinor - category.balanceMinor)
        toBudgetMinor?.takeIf { it > 0L }?.let { add(AssignQuickFill.ALL_TO_BUDGET to category.assignedMinor + it) }
    }

/** What's left to budget once the typed amount replaces the category's assigned amount. */
internal fun toBudgetLeft(
    toBudgetMinor: Long,
    assignedMinor: Long,
    draftMinor: Long?,
): Long = toBudgetMinor - ((draftMinor ?: assignedMinor) - assignedMinor)
