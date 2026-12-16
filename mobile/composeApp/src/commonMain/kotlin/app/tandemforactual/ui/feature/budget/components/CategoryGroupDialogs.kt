@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.core.UNSELECTED_GROUP_DELETE_DESTINATION
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.enqueueBudgetCategoryCreate
import app.tandemforactual.ui.core.session.budget.enqueueBudgetCategoryGroupRename
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.allCategoryGroups
import app.tandemforactual.ui.core.state.categoriesInGroup
import app.tandemforactual.ui.core.state.nameChanged
import app.tandemforactual.ui.core.state.nameClash
import app.tandemforactual.ui.feature.budget.CategoryGroupNameDialog
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_add_category
import app.tandemforactual.ui.generated.resources.budget_category_name_taken
import app.tandemforactual.ui.generated.resources.budget_category_placeholder
import app.tandemforactual.ui.generated.resources.budget_edit_category_group
import app.tandemforactual.ui.generated.resources.budget_group_name_taken
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Tag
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
) {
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
        leadingIcon = Lucide.Pencil,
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
        onDelete = {
            screen.deleteGroupDestinationId = UNSELECTED_GROUP_DELETE_DESTINATION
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
        leadingIcon = Lucide.Tag,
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
