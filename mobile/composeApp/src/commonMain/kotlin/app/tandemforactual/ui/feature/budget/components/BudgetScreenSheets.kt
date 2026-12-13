@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import kotlinx.coroutines.CoroutineScope

/** Every sheet and dialog the budget screen can open. */
@Composable
internal fun BudgetScreenSheets(
    dialogs: BudgetScreenDialogs,
    hold: HoldSheetState,
    state: AppState,
    mobileSession: TandemMobileSession,
    groups: List<LiveCategoryGroupSummary>,
    displayGroups: List<LiveCategoryGroupSummary>,
    holdFigures: HoldSheetFigures,
    isLiveBudget: Boolean,
    isTrackingBudget: Boolean,
    scope: CoroutineScope,
) {
    CopyLastMonthSheet(
        visible = dialogs.showCopyLastMonth && isLiveBudget,
        state = state,
        mobileSession = mobileSession,
        onDismiss = { dialogs.showCopyLastMonth = false },
    )
    BudgetTemplatesSheet(
        visible = dialogs.showTemplates && isLiveBudget,
        state = state,
        mobileSession = mobileSession,
        groups = groups,
        onDismiss = { dialogs.showTemplates = false },
    )
    if (hold.mounted && isLiveBudget && !isTrackingBudget) {
        HoldForNextMonthSheet(hold, state, mobileSession, holdFigures, scope)
    }
    if (isLiveBudget) {
        CreateCategoryGroupDialog(
            visible = dialogs.showCreateCategoryGroup,
            state = state,
            mobileSession = mobileSession,
            name = dialogs.categoryGroupNameDraft,
            onNameChange = { dialogs.categoryGroupNameDraft = it },
            isIncome = dialogs.newCategoryGroupIsIncome,
            onIncomeChange = { dialogs.newCategoryGroupIsIncome = it },
            groupIds = displayGroups.map { it.id },
            onDismiss = { dialogs.showCreateCategoryGroup = false },
        )
    }
    MonthPickerDialog(
        visible = state.isBudgetMonthPickerOpen,
        state = state,
        onDismiss = { state.isBudgetMonthPickerOpen = false },
    )
}
