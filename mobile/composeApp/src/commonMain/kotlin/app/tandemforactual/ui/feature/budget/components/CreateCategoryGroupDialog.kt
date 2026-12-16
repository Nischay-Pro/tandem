@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.enqueueBudgetCategoryGroupCreate
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.allCategoryGroups
import app.tandemforactual.ui.core.state.nameClash
import app.tandemforactual.ui.feature.budget.CategoryGroupNameDialog
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_create_group
import app.tandemforactual.ui.generated.resources.budget_group_description
import app.tandemforactual.ui.generated.resources.budget_group_name
import app.tandemforactual.ui.generated.resources.budget_group_name_taken
import app.tandemforactual.ui.generated.resources.budget_group_placeholder
import app.tandemforactual.ui.generated.resources.budget_new_category_group
import com.composables.icons.lucide.FolderPlus
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Dialog that names a new category group and queues its creation. */
@Composable
internal fun CreateCategoryGroupDialog(
    visible: Boolean,
    state: AppState,
    mobileSession: TandemMobileSession,
    name: String,
    onNameChange: (String) -> Unit,
    isIncome: Boolean,
    onIncomeChange: (Boolean) -> Unit,
    groups: List<LiveCategoryGroupSummary>,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var isCreatingCategoryGroup by rememberSaveable(state.selectedBudgetId) { mutableStateOf(false) }
    val clash = nameClash(name, allCategoryGroups(groups, mobileSession.categoryGroupRecords))
    CategoryGroupNameDialog(
        visible = visible,
        title = stringResource(Res.string.budget_new_category_group),
        name = name,
        onNameChange = onNameChange,
        busy = isCreatingCategoryGroup || mobileSession.budgetQueue.isPersistingBudgetMutation,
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
        placeholder = stringResource(Res.string.budget_group_placeholder),
        nameLabel = stringResource(Res.string.budget_group_name),
        description = stringResource(Res.string.budget_group_description),
        leadingIcon = Lucide.FolderPlus,
        isIncome = isIncome,
        onIncomeChange = onIncomeChange,
        saveLabel = stringResource(Res.string.budget_create_group),
        onDismiss = onDismiss,
        nameError = clash?.let { stringResource(Res.string.budget_group_name_taken, it.name) },
        onSave = {
            if (!isCreatingCategoryGroup) {
                isCreatingCategoryGroup = true
                scope.launch {
                    try {
                        if (mobileSession.budgetQueue.enqueueBudgetCategoryGroupCreate(
                                state.selectedBudgetId,
                                name,
                                isIncome,
                                groups.map { it.id },
                                state.encryptedPassword.takeIf { it.isNotBlank() },
                            ) != null
                        ) {
                            onDismiss()
                        }
                    } finally {
                        isCreatingCategoryGroup = false
                    }
                }
            }
        },
    )
}
