@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.enqueueBudgetCategoryCreate
import app.tandemforactual.ui.core.session.budget.enqueueBudgetCategoryGroupRename
import app.tandemforactual.ui.core.session.budget.enqueueBudgetCategoryGroupVisibilityChange
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.allCategoryGroups
import app.tandemforactual.ui.core.state.categoriesInGroup
import app.tandemforactual.ui.core.state.categoryCountLabel
import app.tandemforactual.ui.core.state.nameChanged
import app.tandemforactual.ui.core.state.nameClash
import app.tandemforactual.ui.feature.budget.CategoryGroupNameDialog
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_add_category
import app.tandemforactual.ui.generated.resources.budget_category_name_taken
import app.tandemforactual.ui.generated.resources.budget_category_placeholder
import app.tandemforactual.ui.generated.resources.budget_edit_category_group
import app.tandemforactual.ui.generated.resources.budget_group_name_taken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Dialog that renames a category group, with a way into deleting it. */
@Composable
internal fun EditCategoryGroupDialog(
    state: AppState,
    mobileSession: TandemMobileSession,
    group: LiveCategoryGroupSummary,
    groups: List<LiveCategoryGroupSummary>,
    screen: CategoryGroupScreenState,
    scope: CoroutineScope,
    onHidden: () -> Unit,
) {
    var confirmingHide by rememberSaveable(group.id) { mutableStateOf(false) }
    HideGroupConfirmation(confirmingHide, state, mobileSession, group, screen, scope, onHidden) { confirmingHide = false }
    CategoryGroupNameDialog(
        visible = screen.showGroupDialog,
        title = stringResource(Res.string.budget_edit_category_group),
        name = screen.groupNameDraft,
        onNameChange = { screen.groupNameDraft = it },
        busy = mobileSession.isPerformingBudgetAction || state.readOnlyMode,
        message = mobileSession.budgetActionMessage?.resolve(),
        messageKind = mobileSession.feedback.budgetActionMessageKind,
        messageActionLabel = mobileSession.feedback.budgetActionMessageActionLabel?.resolve(),
        onMessageAction =
            if (mobileSession.feedback.budgetActionMessageActionLabel ==
                null
            ) {
                null
            } else {
                mobileSession.feedback::retryBudgetAction
            },
        placeholder = group.name,
        onDismiss = { screen.showGroupDialog = false },
        onSave = {
            scope.launch {
                if (mobileSession.budgetQueue.enqueueBudgetCategoryGroupRename(
                        state.selectedBudgetId,
                        group.id,
                        screen.groupNameDraft,
                        groups.map { it.id },
                        state.encryptedPassword.takeIf { it.isNotBlank() },
                    )
                ) {
                    screen.showGroupDialog = false
                }
            }
        },
        onHide = { confirmingHide = true }.takeUnless { state.readOnlyMode },
        onDelete = {
            screen.deleteGroupDestinationId = ""
            screen.showGroupDialog = false
            screen.showDeleteGroupDialog = true
        },
        extraContent = { GroupIconPickerRow(state, group) },
        nameError =
            nameClash(screen.groupNameDraft, allCategoryGroups(groups, mobileSession.categoryGroupRecords), group.id)
                ?.let { stringResource(Res.string.budget_group_name_taken, it.name) },
        changed = nameChanged(screen.groupNameDraft, group.name),
    )
}

/** Dialog that names a new category in this group. */
@Composable
internal fun AddCategoryDialog(
    state: AppState,
    mobileSession: TandemMobileSession,
    group: LiveCategoryGroupSummary,
    screen: CategoryGroupScreenState,
    scope: CoroutineScope,
) {
    CategoryGroupNameDialog(
        visible = screen.showCreateCategoryDialog,
        title = stringResource(Res.string.budget_add_category),
        name = screen.newCategoryName,
        onNameChange = { screen.newCategoryName = it },
        busy = mobileSession.isPerformingBudgetAction || state.readOnlyMode,
        message = mobileSession.budgetActionMessage?.resolve(),
        messageKind = mobileSession.feedback.budgetActionMessageKind,
        messageActionLabel = mobileSession.feedback.budgetActionMessageActionLabel?.resolve(),
        onMessageAction =
            if (mobileSession.feedback.budgetActionMessageActionLabel ==
                null
            ) {
                null
            } else {
                mobileSession.feedback::retryBudgetAction
            },
        placeholder = stringResource(Res.string.budget_category_placeholder),
        onDismiss = { screen.showCreateCategoryDialog = false },
        nameError =
            nameClash(screen.newCategoryName, categoriesInGroup(group.id, listOf(group), mobileSession.categoryRecords))
                ?.let { stringResource(Res.string.budget_category_name_taken, it.name) },
        onSave = {
            scope.launch {
                if (mobileSession.budgetQueue.enqueueBudgetCategoryCreate(
                        state.selectedBudgetId,
                        group.id,
                        screen.newCategoryName,
                        group.categories.map { it.id },
                        state.encryptedPassword.takeIf { it.isNotBlank() },
                    ) != null
                ) {
                    screen.showCreateCategoryDialog = false
                }
            }
        },
    )
}

@Composable
private fun HideGroupConfirmation(
    visible: Boolean,
    state: AppState,
    mobileSession: TandemMobileSession,
    group: LiveCategoryGroupSummary,
    screen: CategoryGroupScreenState,
    scope: CoroutineScope,
    onHidden: () -> Unit,
    onClose: () -> Unit,
) {
    HideConfirmationDialog(
        visible,
        group.name,
        group = true,
        hint = { categoryCountLabel(group.categories.size).resolve() },
        onDismissRequest = onClose,
    ) {
        onClose()
        scope.launch {
            val saved =
                mobileSession.budgetQueue.enqueueBudgetCategoryGroupVisibilityChange(
                    state.selectedBudgetId,
                    group.id,
                    hidden = true,
                    encryptionPassword = state.encryptedPassword.takeIf { it.isNotBlank() },
                )
            if (saved) {
                screen.showGroupDialog = false
                onHidden()
            }
        }
    }
}
