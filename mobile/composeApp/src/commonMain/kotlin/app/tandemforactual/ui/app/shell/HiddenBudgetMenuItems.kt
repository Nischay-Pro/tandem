package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.app.AppMenuItem
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.categoryGroupVisibilityOverridesFor
import app.tandemforactual.ui.core.session.budget.categoryVisibilityOverridesFor
import app.tandemforactual.ui.core.session.budget.deletedCategoryIdsFor
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.feature.budget.components.categoryGroupId
import app.tandemforactual.ui.feature.budget.components.hiddenCategoriesAmong
import app.tandemforactual.ui.feature.budget.components.hiddenGroupsAmong
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_hidden_category
import app.tandemforactual.ui.generated.resources.budget_hidden_category_group
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.Lucide

/** One entry for each hidden category and category group, found by the menu's search; it opens the page that lists them. */
@Composable
internal fun hiddenBudgetMenuItems(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
): List<AppMenuItem> {
    val budgetId = state.selectedBudgetId
    val queue = mobileSession.budgetQueue
    val hiddenGroups = hiddenGroupsAmong(mobileSession.categoryGroupRecords, queue.categoryGroupVisibilityOverridesFor(budgetId))
    val hiddenGroupIds = hiddenGroups.mapTo(mutableSetOf()) { it.recordId }
    val hiddenCategories =
        hiddenCategoriesAmong(
            mobileSession.categoryRecords,
            queue.categoryVisibilityOverridesFor(budgetId),
            queue.deletedCategoryIdsFor(budgetId),
        ).filter { it.categoryGroupId() !in hiddenGroupIds }
    val categoryHint = uiText(Res.string.budget_hidden_category)
    val groupHint = uiText(Res.string.budget_hidden_category_group)
    val open = { groupId: String ->
        state.selectedCategoryGroupId = groupId
        state.revealHiddenBudgetItems = true
        state.menuOpen = false
        navigation.open(AppRoute.CATEGORY_GROUP)
    }
    val categoryItems =
        hiddenCategories.mapNotNull { record ->
            val name = record.recordName() ?: return@mapNotNull null
            hiddenItem(name, categoryHint) { open(record.categoryGroupId().orEmpty()) }
        }
    val groupItems =
        hiddenGroups.mapNotNull { record ->
            val name = record.recordName() ?: return@mapNotNull null
            hiddenItem(name, groupHint) { open("") }
        }
    return categoryItems + groupItems
}

private fun hiddenItem(
    name: String,
    hint: UiText,
    onClick: () -> Unit,
) = AppMenuItem(Lucide.EyeOff, name.asUiText(), hint, searchWords = name.asUiText(), onClick = onClick)
