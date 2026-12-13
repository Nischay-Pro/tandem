package app.tandemforactual.ui.feature.budget.components

import app.tandemforactual.ui.core.state.BudgetAssignmentPresentation

/** Month figures shown in the hold-for-next-month sheet. */
internal class HoldSheetFigures(
    val readyToAssignMinor: Long,
    val assignmentPresentation: BudgetAssignmentPresentation,
    val heldForNextMonthMinor: Long,
    val heldPending: Boolean,
)
