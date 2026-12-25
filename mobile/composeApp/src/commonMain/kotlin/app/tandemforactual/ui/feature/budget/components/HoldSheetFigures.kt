package app.tandemforactual.ui.feature.budget.components

import app.tandemforactual.ui.core.state.BudgetAssignmentPresentation
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.presentBudgetAssignment

/**
 * Month figures shown in the hold-for-next-month sheet: [heldForNextMonthMinor] is all that's held, as Actual shows it,
 * [heldByHandMinor] the part held by hand, the only part a reset releases, and [autoHeldMinor] what income categories
 * hold, Actual's `buffered-auto`.
 */
internal class HoldSheetFigures(
    val readyToAssignMinor: Long,
    val assignmentPresentation: BudgetAssignmentPresentation,
    val heldForNextMonthMinor: Long,
    val heldPending: Boolean,
    val heldByHandMinor: Long = heldForNextMonthMinor,
    val autoHeldMinor: Long = 0L,
) {
    /** Actual offers a hold by hand only while no income category holds anything. */
    val canHold: Boolean get() = autoHeldMinor == 0L

    val canDisableAutoHold: Boolean get() = heldForNextMonthMinor > 0L && heldByHandMinor == 0L
}

/** The hold sheet's figures for [liveBudgetMonth], with [readyToAssignMinor] as To budget. */
internal fun holdSheetFigures(
    liveBudgetMonth: LiveBudgetMonthSummary?,
    readyToAssignMinor: Long,
): HoldSheetFigures =
    HoldSheetFigures(
        readyToAssignMinor = readyToAssignMinor,
        assignmentPresentation = presentBudgetAssignment(readyToAssignMinor),
        heldForNextMonthMinor = liveBudgetMonth?.heldForNextMonthMinor?.coerceAtLeast(0) ?: 0L,
        heldPending = liveBudgetMonth?.heldForNextMonthPending == true,
        heldByHandMinor = liveBudgetMonth?.heldByHandMinor?.coerceAtLeast(0) ?: 0L,
        autoHeldMinor = liveBudgetMonth?.autoHeldMinor ?: 0L,
    )
