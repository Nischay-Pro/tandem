@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.enqueueBudgetCategoryDelete
import app.tandemforactual.ui.core.session.budget.undoBudgetCategoryDelete
import app.tandemforactual.ui.core.session.budgetActionFeedbackMessage
import app.tandemforactual.ui.core.session.resolveCategoryId
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.categoryIconChoice
import app.tandemforactual.ui.core.state.setCategoryIconChoice
import app.tandemforactual.ui.core.usage.UsageSubject
import app.tandemforactual.ui.core.usage.UsageSummary
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_cancel
import app.tandemforactual.ui.generated.resources.budget_category_deleted_notice
import app.tandemforactual.ui.generated.resources.budget_delete
import app.tandemforactual.ui.generated.resources.budget_delete_category_in_use
import app.tandemforactual.ui.generated.resources.budget_delete_category_nothing_to_move
import app.tandemforactual.ui.generated.resources.budget_delete_named
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * One step, as in Actual's mobile app: with something to move, the destination is picked in this dialog and Delete
 * deletes. A destination a sync deleted meanwhile is dropped and asked for again.
 */
@Composable
internal fun DeleteCategoryDialog(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    category: LiveCategorySummary,
    flow: DeleteCategoryFlow,
    sheets: CategoryDetailSheetState,
    scope: CoroutineScope,
) {
    var showError by rememberSaveable(category.id) { mutableStateOf(false) }
    val destinationId = liveDestinationId(flow.destinations, sheets.deleteDestinationId).takeIf { flow.needsTransfer }
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.budget_delete_named, category.name),
        message =
            if (flow.needsTransfer) {
                stringResource(Res.string.budget_delete_category_in_use, category.name)
            } else {
                stringResource(Res.string.budget_delete_category_nothing_to_move)
            },
        confirmLabel = stringResource(Res.string.budget_delete),
        dismissLabel = stringResource(Res.string.budget_cancel),
        enabled = !state.readOnlyMode && !mobileSession.isPerformingBudgetAction,
        dismissEnabled = !mobileSession.isPerformingBudgetAction,
        content = {
            UsageSummary(flow.usage, UsageSubject.CATEGORY)
            if (flow.needsTransfer) {
                DeleteDestinationPicker(state, flow.destinations, destinationId, showError) { sheets.deleteDestinationId = it }
            }
            budgetActionFeedbackMessage(mobileSession)
        },
        onDismissRequest = { sheets.showDeleteDialog = false },
        onConfirm = {
            if (flow.needsTransfer && destinationId == null) {
                sheets.deleteDestinationId = null
                showError = true
            } else {
                scope.launch {
                    if (mobileSession.deleteCategoryWithUndo(state, category, destinationId)) {
                        sheets.showDeleteDialog = false
                        navigation.back()
                    }
                }
            }
        },
    )
}

/** Queues the category's delete and offers Undo, which brings it back with its budgets, mappings and icon as they were. */
internal suspend fun TandemMobileSession.deleteCategoryWithUndo(
    state: AppState,
    category: LiveCategorySummary,
    transferId: String?,
): Boolean {
    val budgetId = state.selectedBudgetId
    val password = state.encryptedPassword.takeIf { it.isNotBlank() }
    val icon = state.categoryIconChoice(category.id)
    if (!budgetQueue.enqueueBudgetCategoryDelete(budgetId, category.id, transferId, password)) return false
    state.setCategoryIconChoice(category.id, "Automatic")
    val queue = budgetQueue.budgetReorderQueue
    val itemId = queue.resolveCategoryId(budgetId, category.id)
    val delete =
        queue.moves.lastOrNull { it.kind == BudgetReorderKind.DELETE_CATEGORY && it.budgetId == budgetId && it.itemId == itemId }
            ?: return true
    transactions.showUndoNotice(uiText(Res.string.budget_category_deleted_notice, category.name), budgetId) {
        if (budgetQueue.undoBudgetCategoryDelete(budgetId, category.id, delete.operationId, password) && icon != null) {
            state.setCategoryIconChoice(category.id, icon)
        }
    }
    return true
}
