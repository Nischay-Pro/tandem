package app.tandemforactual.ui.core.state

import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.assignment_all_assigned
import app.tandemforactual.ui.generated.resources.assignment_overbudgeted
import app.tandemforactual.ui.generated.resources.assignment_to_budget
import org.jetbrains.compose.resources.StringResource

internal enum class BudgetAssignmentKind {
    TO_BUDGET,
    OVERBUDGETED,
    ALL_ASSIGNED,
}

internal data class BudgetAssignmentPresentation(
    val label: StringResource,
    val amountMinor: Long,
    val kind: BudgetAssignmentKind,
)

internal fun presentBudgetAssignment(amountMinor: Long): BudgetAssignmentPresentation =
    when {
        amountMinor < 0 -> {
            BudgetAssignmentPresentation(
                label = Res.string.assignment_overbudgeted,
                amountMinor = if (amountMinor == Long.MIN_VALUE) Long.MAX_VALUE else -amountMinor,
                kind = BudgetAssignmentKind.OVERBUDGETED,
            )
        }

        amountMinor > 0 -> {
            BudgetAssignmentPresentation(
                label = Res.string.assignment_to_budget,
                amountMinor = amountMinor,
                kind = BudgetAssignmentKind.TO_BUDGET,
            )
        }

        else -> {
            BudgetAssignmentPresentation(
                label = Res.string.assignment_all_assigned,
                amountMinor = 0,
                kind = BudgetAssignmentKind.ALL_ASSIGNED,
            )
        }
    }
