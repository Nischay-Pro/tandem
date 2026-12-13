package app.tandemforactual.ui.core.session.budget

/** Outcome of a sent edit, as reported by Actual. */
internal data class BudgetSendOutcome(
    val refreshFailed: Boolean,
    val operationOutcomeUncertain: Boolean,
    val operationResultUnavailable: Boolean,
    val resultRefreshSucceeded: Boolean,
)
