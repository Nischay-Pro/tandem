package app.tandemforactual.ui.feature.budget.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/** Which budget screen sheets are open, and the new category group draft. */
@Stable
internal class BudgetScreenDialogs(
    showCopyLastMonth: MutableState<Boolean>,
    showTemplates: MutableState<Boolean>,
    showAutoAssign: MutableState<Boolean>,
    showCreateCategoryGroup: MutableState<Boolean>,
    categoryGroupNameDraft: MutableState<String>,
    newCategoryGroupIsIncome: MutableState<Boolean>,
) {
    var showCopyLastMonth by showCopyLastMonth
    var showTemplates by showTemplates
    var showCreateCategoryGroup by showCreateCategoryGroup
    var categoryGroupNameDraft by categoryGroupNameDraft
    var newCategoryGroupIsIncome by newCategoryGroupIsIncome
    var showAutoAssign by showAutoAssign

    fun openCreateCategoryGroup() {
        categoryGroupNameDraft = ""
        newCategoryGroupIsIncome = false
        showCreateCategoryGroup = true
    }
}

@Composable
internal fun rememberBudgetScreenDialogs(
    budgetId: String,
    monthId: String,
): BudgetScreenDialogs {
    val showCopyLastMonth = rememberSaveable(budgetId, monthId) { mutableStateOf(false) }
    val showTemplates = rememberSaveable(budgetId, monthId) { mutableStateOf(false) }
    val showAutoAssign = rememberSaveable(budgetId, monthId) { mutableStateOf(false) }
    val showCreateCategoryGroup = rememberSaveable(budgetId) { mutableStateOf(false) }
    val categoryGroupNameDraft = rememberSaveable(budgetId) { mutableStateOf("") }
    val newCategoryGroupIsIncome = rememberSaveable(budgetId) { mutableStateOf(false) }
    return remember(showCopyLastMonth, showTemplates, showAutoAssign, showCreateCategoryGroup, categoryGroupNameDraft) {
        BudgetScreenDialogs(
            showCopyLastMonth,
            showTemplates,
            showAutoAssign,
            showCreateCategoryGroup,
            categoryGroupNameDraft,
            newCategoryGroupIsIncome,
        )
    }
}
