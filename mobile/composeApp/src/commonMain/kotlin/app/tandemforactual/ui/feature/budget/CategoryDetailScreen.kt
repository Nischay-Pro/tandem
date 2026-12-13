@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.IS_INCOME_COLUMN
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.navigation.openActivityFor
import app.tandemforactual.ui.core.navigation.openRulesUsing
import app.tandemforactual.ui.core.search.ActivitySearchField
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.categoryIconChoice
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.isCategoryPinned
import app.tandemforactual.ui.core.state.isTrackingBudget
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.togglePinnedCategory
import app.tandemforactual.ui.core.usage.UsageLinks
import app.tandemforactual.ui.core.usage.UsageSubject
import app.tandemforactual.ui.core.usage.UsageTarget
import app.tandemforactual.ui.core.usage.WhereUsedRow
import app.tandemforactual.ui.core.usage.WhereUsedSheet
import app.tandemforactual.ui.design.buttons.SecondaryButton
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.Badge
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.templates.AmountHero
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.feature.budget.components.AssignedAmountSheet
import app.tandemforactual.ui.feature.budget.components.CategoryDetailSheetState
import app.tandemforactual.ui.feature.budget.components.CategoryIconTile
import app.tandemforactual.ui.feature.budget.components.CategoryInsightsSection
import app.tandemforactual.ui.feature.budget.components.CategoryNoteSection
import app.tandemforactual.ui.feature.budget.components.CategoryTemplatesSection
import app.tandemforactual.ui.feature.budget.components.CategoryThisMonthSection
import app.tandemforactual.ui.feature.budget.components.DeleteCategoryConfirmation
import app.tandemforactual.ui.feature.budget.components.DeleteCategorySheet
import app.tandemforactual.ui.feature.budget.components.EditCategorySheet
import app.tandemforactual.ui.feature.budget.components.MoveMoneySheet
import app.tandemforactual.ui.feature.budget.components.categoryPlanTitle
import app.tandemforactual.ui.feature.budget.components.moveMoneyPreset
import app.tandemforactual.ui.feature.budget.components.rememberCategoryDetailSheetState
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_search_category
import app.tandemforactual.ui.generated.resources.budget_amount_assigned
import app.tandemforactual.ui.generated.resources.budget_amount_budgeted
import app.tandemforactual.ui.generated.resources.budget_amount_expected
import app.tandemforactual.ui.generated.resources.budget_category_not_in_plan
import app.tandemforactual.ui.generated.resources.budget_category_not_in_plan_detail
import app.tandemforactual.ui.generated.resources.budget_choose_a_budget
import app.tandemforactual.ui.generated.resources.budget_choose_budget
import app.tandemforactual.ui.generated.resources.budget_choose_categories_detail
import app.tandemforactual.ui.generated.resources.budget_edit_category
import app.tandemforactual.ui.generated.resources.budget_equation_available
import app.tandemforactual.ui.generated.resources.budget_for_selected_month
import app.tandemforactual.ui.generated.resources.budget_pin
import app.tandemforactual.ui.generated.resources.budget_unpin
import app.tandemforactual.ui.generated.resources.budget_word_assigned
import app.tandemforactual.ui.generated.resources.budget_word_received
import app.tandemforactual.ui.generated.resources.budget_word_remaining
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import kotlinx.coroutines.CoroutineScope
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun CategoryDetailScreen(
    state: AppState,
    navigation: AppNavigation,
    liveBudgetMonth: LiveBudgetMonthSummary?,
    mobileSession: TandemMobileSession,
) {
    val scope = rememberCoroutineScope()
    val isLiveBudget = state.selectedBudgetId.isNotBlank()
    if (!isLiveBudget) {
        NoBudgetChosen(navigation)
        return
    }
    val isTrackingBudget = state.isTrackingBudget
    val sheets =
        rememberCategoryDetailSheetState(
            state.selectedBudgetId,
            state.selectedCategoryId,
            state.selectedMonthId,
            state.selectedCategoryGroupId,
        )
    val model = categoryDetailModel(state, liveBudgetMonth, mobileSession)
    val category = model.category

    fun openCategoryEditor() = showCategoryEditor(state, mobileSession, sheets, model)
    LaunchedEffect(state.selectedCategoryId, state.categoryEditRequested, category?.id) {
        if (state.categoryEditRequested && category != null) {
            state.categoryEditRequested = false
            openCategoryEditor()
        }
    }
    CategoryMoveMoneyRequestEffect(state, mobileSession, model, sheets, isTrackingBudget)
    PageColumn {
        if (category == null) {
            EmptyStateCard(
                stringResource(Res.string.budget_category_not_in_plan),
                stringResource(Res.string.budget_category_not_in_plan_detail, state.selectedMonth),
            )
        } else {
            CategoryDetailContent(
                state,
                navigation,
                mobileSession,
                model,
                category,
                sheets,
                isLiveBudget,
                isTrackingBudget,
                scope,
                ::openCategoryEditor,
            )
        }
    }
    CategoryDetailSheets(state, navigation, mobileSession, liveBudgetMonth, model, sheets, isLiveBudget, isTrackingBudget, scope)
}

@Composable
private fun NoBudgetChosen(navigation: AppNavigation) {
    PageColumn {
        EmptyStateCard(
            stringResource(Res.string.budget_choose_a_budget),
            stringResource(Res.string.budget_choose_categories_detail),
            actionLabel = stringResource(Res.string.budget_choose_budget),
            onAction = { navigation.open(AppRoute.SWITCH_BUDGET) },
        )
    }
}

@Composable
private fun CategoryMoveMoneyRequestEffect(
    state: AppState,
    mobileSession: TandemMobileSession,
    model: CategoryDetailModel,
    sheets: CategoryDetailSheetState,
    isTrackingBudget: Boolean,
) {
    val category = model.category
    LaunchedEffect(state.categoryMoveMoneyRequest, category?.id) {
        val request = state.categoryMoveMoneyRequest ?: return@LaunchedEffect
        if (category == null || isTrackingBudget) return@LaunchedEffect
        state.categoryMoveMoneyRequest = null
        val preset = moveMoneyPreset(request, category, model.moveMoneyCategories.map { it.second })
        sheets.moveMoneyFromId = preset.fromId
        sheets.moveMoneyToId = preset.toId
        sheets.moveMoneyAmountDraft = preset.amountMinor?.let { state.formatAmount(it) }.orEmpty()
        mobileSession.feedback.clearBudgetActionMessage()
        sheets.showMoveMoneyDialog = true
    }
}

private class CategoryDetailModel(
    val category: LiveCategorySummary?,
    val currentIncomeType: Boolean,
    val deleteDestinations: List<LiveCategorySummary>,
    val moveMoneyCategories: List<Pair<String, LiveCategorySummary>>,
    val selectedGroup: LiveCategoryGroupSummary?,
)

@Composable
private fun categoryDetailModel(
    state: AppState,
    liveBudgetMonth: LiveBudgetMonthSummary?,
    mobileSession: TandemMobileSession,
): CategoryDetailModel {
    val categoryRecords = mobileSession.categoryRecords
    val incomeById =
        remember(categoryRecords) {
            HashMap<String, Boolean>().apply {
                categoryRecords.forEach { record ->
                    getOrPut(record.recordId) { record.recordBody()?.booleanValue(IS_INCOME_COLUMN) ?: false }
                }
            }
        }
    val selectedCategoryId = state.selectedCategoryId
    return remember(liveBudgetMonth, incomeById, selectedCategoryId) {
        val groups = liveBudgetMonth?.groups.orEmpty()
        val currentIncomeType = incomeById[selectedCategoryId] ?: false

        fun sameType(candidate: LiveCategorySummary) = (incomeById[candidate.id] ?: false) == currentIncomeType
        CategoryDetailModel(
            category = groups.asSequence().flatMap { it.categories.asSequence() }.firstOrNull { it.id == selectedCategoryId },
            currentIncomeType = currentIncomeType,
            deleteDestinations = groups.flatMap { it.categories }.filter { it.id != selectedCategoryId && sameType(it) },
            moveMoneyCategories = groups.flatMap { group -> group.categories.filter(::sameType).map { group.name to it } },
            selectedGroup = groups.firstOrNull { group -> group.categories.any { it.id == selectedCategoryId } },
        )
    }
}

private fun showCategoryEditor(
    state: AppState,
    mobileSession: TandemMobileSession,
    sheets: CategoryDetailSheetState,
    model: CategoryDetailModel,
) {
    val selectedCategory = model.category ?: return
    sheets.editName = selectedCategory.name
    sheets.editCategoryGroupId = model.selectedGroup?.id ?: state.selectedCategoryGroupId
    sheets.selectedIconChoice =
        when (state.categoryIconChoice(selectedCategory.id)) {
            "Food" -> "Groceries"
            "Transport" -> "Car"
            else -> state.categoryIconChoice(selectedCategory.id) ?: "Automatic"
        }
    sheets.iconSearch = ""
    mobileSession.feedback.clearBudgetActionMessage()
    sheets.showEditDialog = true
}

@Composable
private fun CategoryDetailContent(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    model: CategoryDetailModel,
    category: LiveCategorySummary,
    sheets: CategoryDetailSheetState,
    isLiveBudget: Boolean,
    isTrackingBudget: Boolean,
    scope: CoroutineScope,
    onEdit: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        CategoryIconTile(state, category, editable = isLiveBudget && !state.readOnlyMode)
        Box(Modifier.weight(1f)) { Badge(state.selectedMonth, tandemPalette.muted) }
        if (isLiveBudget) {
            TandemIconButton(
                Lucide.Pencil,
                stringResource(Res.string.budget_edit_category),
                enabled = !state.readOnlyMode,
            ) { onEdit() }
        }
    }
    val hero = categoryHero(category, model.currentIncomeType, isTrackingBudget) { state.maskedCurrency(it) }
    AmountHero(stringResource(hero.first), state.maskedCurrency(hero.second), hero.third.resolve())
    CategoryInsightsSection(state, mobileSession, category, isTrackingBudget, model.currentIncomeType)
    CategoryThisMonthSection(
        state,
        navigation,
        mobileSession,
        category,
        sheets,
        model.moveMoneyCategories,
        isLiveBudget,
        isTrackingBudget,
        scope,
        model.currentIncomeType,
    )
    if (isLiveBudget) CategoryTemplatesSection(state, mobileSession, category, scope)
    if (isLiveBudget) CategoryNoteSection(state, mobileSession, category)
    if (isLiveBudget) SurfaceCard { WhereUsedRow { sheets.showUsageSheet = true } }
    if (isLiveBudget) {
        SecondaryButton(
            stringResource(if (state.isCategoryPinned(category.id)) Res.string.budget_unpin else Res.string.budget_pin),
        ) { state.togglePinnedCategory(category.id) }
    }
}

@Composable
private fun CategoryDetailSheets(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    liveBudgetMonth: LiveBudgetMonthSummary?,
    model: CategoryDetailModel,
    sheets: CategoryDetailSheetState,
    isLiveBudget: Boolean,
    isTrackingBudget: Boolean,
    scope: CoroutineScope,
) {
    val category = model.category
    AssignedAmountSheet(
        visible = sheets.showAssignedAmountDialog && category != null && isLiveBudget,
        state = state,
        mobileSession = mobileSession,
        category = category,
        sheets = sheets,
        scope = scope,
        title = stringResource(categoryPlanTitle(model.currentIncomeType, isTrackingBudget) ?: Res.string.budget_word_assigned),
        toBudgetMinor = liveBudgetMonth?.toBudgetMinor?.takeUnless { isTrackingBudget || model.currentIncomeType },
    )
    MoveMoneySheet(
        visible = sheets.showMoveMoneyDialog && category != null && isLiveBudget && !isTrackingBudget,
        state = state,
        mobileSession = mobileSession,
        category = category,
        sheets = sheets,
        moveMoneyCategories = model.moveMoneyCategories,
        toBudgetMinor = liveBudgetMonth?.toBudgetMinor,
        scope = scope,
    )
    EditCategorySheet(
        visible = sheets.showEditDialog && category != null,
        state = state,
        mobileSession = mobileSession,
        liveBudgetMonth = liveBudgetMonth,
        category = category,
        selectedGroup = model.selectedGroup,
        currentIncomeType = model.currentIncomeType,
        sheets = sheets,
        scope = scope,
    )
    DeleteCategorySheet(
        visible = sheets.showDeleteDialog && category != null,
        state = state,
        mobileSession = mobileSession,
        category = category,
        deleteDestinations = model.deleteDestinations,
        sheets = sheets,
    )
    if (sheets.confirmCategoryDelete && category != null) {
        DeleteCategoryConfirmation(state, navigation, mobileSession, category, model.deleteDestinations, sheets, scope)
    }
    if (category != null) CategoryUsageSheet(state, navigation, mobileSession, category, sheets)
}

@Composable
private fun CategoryUsageSheet(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    category: LiveCategorySummary,
    sheets: CategoryDetailSheetState,
) {
    WhereUsedSheet(
        visible = sheets.showUsageSheet,
        mobileSession = mobileSession,
        target = UsageTarget(state.selectedBudgetId, UsageSubject.CATEGORY, category.id, category.name),
        links =
            UsageLinks(
                transactions = {
                    sheets.showUsageSheet = false
                    openActivityFor(
                        state,
                        navigation,
                        ActivitySearchField.CATEGORY,
                        category.id,
                        uiText(Res.string.activity_search_category, category.name),
                    )
                },
                rules = {
                    sheets.showUsageSheet = false
                    openRulesUsing(state, navigation, listOf(category.id), category.name)
                },
            ),
        onDismiss = { sheets.showUsageSheet = false },
    )
}

/** The category page's headline: what's left of the plan, or for income what came in. */
internal fun categoryHero(
    category: LiveCategorySummary,
    isIncome: Boolean,
    isTrackingBudget: Boolean,
    format: (Long) -> String,
): Triple<StringResource, Long, UiText> {
    val planned = format(category.assignedMinor)
    val received = Res.string.budget_word_received
    val remaining = Res.string.budget_word_remaining
    return when {
        isIncome && isTrackingBudget -> Triple(received, category.activityMinor, uiText(Res.string.budget_amount_expected, planned))
        isIncome -> Triple(received, category.activityMinor, uiText(Res.string.budget_for_selected_month))
        isTrackingBudget -> Triple(remaining, category.balanceMinor, uiText(Res.string.budget_amount_budgeted, planned))
        else -> Triple(Res.string.budget_equation_available, category.balanceMinor, uiText(Res.string.budget_amount_assigned, planned))
    }
}
