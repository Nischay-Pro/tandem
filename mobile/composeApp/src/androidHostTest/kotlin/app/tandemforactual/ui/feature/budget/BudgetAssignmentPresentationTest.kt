package app.tandemforactual.ui.feature.budget

import app.tandemforactual.ui.core.state.BudgetAssignmentKind
import app.tandemforactual.ui.core.state.BudgetAssignmentPresentation
import app.tandemforactual.ui.core.state.MainCloudStatus
import app.tandemforactual.ui.core.state.categoryCountLabel
import app.tandemforactual.ui.core.state.mainCloudStatusLabel
import app.tandemforactual.ui.core.state.presentBudgetAssignment
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.assignment_all_assigned
import app.tandemforactual.ui.generated.resources.assignment_overbudgeted
import app.tandemforactual.ui.generated.resources.assignment_to_budget
import org.junit.Assert.assertEquals
import org.junit.Test

class BudgetAssignmentPresentationTest {
    @Test
    fun positiveAmountUsesToBudgetLabelAndMagnitude() {
        assertEquals(
            BudgetAssignmentPresentation(Res.string.assignment_to_budget, 12_400, BudgetAssignmentKind.TO_BUDGET),
            presentBudgetAssignment(12_400),
        )
    }

    @Test
    fun negativeAmountUsesOverbudgetedLabelAndPositiveMagnitude() {
        assertEquals(
            BudgetAssignmentPresentation(Res.string.assignment_overbudgeted, 31_645_554, BudgetAssignmentKind.OVERBUDGETED),
            presentBudgetAssignment(-31_645_554),
        )
    }

    @Test
    fun zeroAmountSaysAllMoneyIsAssigned() {
        assertEquals(
            BudgetAssignmentPresentation(Res.string.assignment_all_assigned, 0, BudgetAssignmentKind.ALL_ASSIGNED),
            presentBudgetAssignment(0),
        )
    }

    @Test
    fun categoryCountsUseTheCorrectSingularAndPluralForms() {
        assertEquals("0 categories", categoryCountLabel(0))
        assertEquals("1 category", categoryCountLabel(1))
        assertEquals("2 categories", categoryCountLabel(2))
    }

    @Test
    fun budgetHeaderUsesWordsThatMatchTheSyncState() {
        assertEquals("Sync off", mainCloudStatusLabel(MainCloudStatus.OFF))
        assertEquals("Synced", mainCloudStatusLabel(MainCloudStatus.SYNCED))
        assertEquals("Syncing", mainCloudStatusLabel(MainCloudStatus.SYNCING))
        assertEquals("Waiting to sync", mainCloudStatusLabel(MainCloudStatus.WAITING))
        assertEquals("Sync needs attention", mainCloudStatusLabel(MainCloudStatus.ERROR))
    }
}
