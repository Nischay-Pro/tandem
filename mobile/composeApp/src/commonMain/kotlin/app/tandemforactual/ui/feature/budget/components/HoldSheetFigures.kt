package app.tandemforactual.ui.feature.budget.components

import app.tandemforactual.ui.core.state.BudgetAssignmentPresentation

/**
 * Month figures shown in the hold-for-next-month sheet: [heldForNextMonthMinor] is all that's held, as Actual shows it,
 * and [heldByHandMinor] the part held by hand, the only part a reset releases.
 */
internal class HoldSheetFigures(
    val readyToAssignMinor: Long,
    val assignmentPresentation: BudgetAssignmentPresentation,
    val heldForNextMonthMinor: Long,
    val heldPending: Boolean,
    val heldByHandMinor: Long = heldForNextMonthMinor,
)
