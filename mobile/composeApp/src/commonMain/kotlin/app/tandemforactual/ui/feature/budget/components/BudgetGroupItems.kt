@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.budgetReorderMovesFor
import app.tandemforactual.ui.core.session.budget.budgetReorderStatus
import app.tandemforactual.ui.core.session.budgetOrderForScreen
import app.tandemforactual.ui.core.session.dragReorderItemModifier
import app.tandemforactual.ui.core.session.reorderModeConsumesItemTap
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.isBudgetSectionCollapsed
import app.tandemforactual.ui.design.templates.tandemListItemModifier
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.feature.budget.BillsStillDue

/** What a budget group list section needs from the screen. */
@Stable
internal class BudgetGroupListContext(
    val state: AppState,
    val navigation: AppNavigation,
    val mobileSession: TandemMobileSession,
    val reorder: BudgetReorderState,
    val actions: BudgetReorderActions,
    val isLiveBudget: Boolean,
    val isTrackingBudget: Boolean,
    val compact: Boolean,
    /** Scheduled bills still due this month, so what's left to spend can say how much is spoken for. */
    val billsDue: BillsStillDue = BillsStillDue(0, 0),
    /** Categories that spend, for what's left to spend; null until transactions load. */
    val spendingCategoryIds: Set<String>? = null,
)

/** A category group with its categories in the order and selection the budget list shows. */
internal class BudgetGroupSection(
    val group: LiveCategoryGroupSummary,
    val index: Int,
    val categories: List<LiveCategorySummary>,
)

/** One section per group, rebuilt only when that group, its queued moves or the drag change. */
@Composable
internal fun rememberBudgetGroupSections(
    displayGroups: List<LiveCategoryGroupSummary>,
    context: BudgetGroupListContext,
): List<BudgetGroupSection> {
    val sections = displayGroups.mapIndexed { index, group -> key(group.id) { rememberBudgetGroupSection(group, index, context) } }
    return remember(sections) { sections }
}

@Composable
private fun rememberBudgetGroupSection(
    group: LiveCategoryGroupSummary,
    index: Int,
    context: BudgetGroupListContext,
): BudgetGroupSection {
    val state = context.state
    val reorder = context.reorder
    val queue = context.mobileSession.budgetQueue
    val status = queue.budgetReorderStatus(state.selectedBudgetId, group.id)
    val moves = queue.budgetReorderMovesFor(state.selectedBudgetId, group.id)
    val queuedOrder = remember(group.categories, status, moves) { budgetOrderForScreen(group.categories.map { it.id }, status, moves) }
    val isReorderingGroup = reorder.selectedCategoryGroupId == group.id
    val orderIds = if (isReorderingGroup) reorder.categoryDrag.currentOrder(queuedOrder) else queuedOrder
    val hideSpent = state.budgetHideSpentCategories && !isReorderingGroup
    return remember(group, index, orderIds, hideSpent) {
        BudgetGroupSection(group, index, orderedBudgetCategories(group, orderIds, hideSpent))
    }
}

/** The group's categories in [orderIds] order, any not listed after them, leaving out fully spent ones if [hideSpent]. */
internal fun orderedBudgetCategories(
    group: LiveCategoryGroupSummary,
    orderIds: List<String>,
    hideSpent: Boolean,
): List<LiveCategorySummary> {
    val categoriesById = group.categories.associateBy { it.id }
    val listed = orderIds.toSet()
    return (orderIds.mapNotNull(categoriesById::get) + group.categories.filterNot { it.id in listed })
        .filterNot { hideSpent && isFullySpent(group, it) }
}

/** Header card, then one lazy row per category while the group is expanded. */
internal fun LazyListScope.budgetGroupItems(
    section: BudgetGroupSection,
    displayGroups: List<LiveCategoryGroupSummary>,
    context: BudgetGroupListContext,
    listSpacing: Dp,
) {
    val group = section.group
    val state = context.state
    val reorder = context.reorder
    val groupSectionKey = "live:${state.selectedBudgetId}:group:${group.id}"
    val groupExpanded = reorder.selectedGroupOrderId == null && !state.isBudgetSectionCollapsed(groupSectionKey)
    item(key = "$groupSectionKey:section", contentType = "budget-group") {
        BudgetGroupCard(
            group = group,
            groupSectionKey = groupSectionKey,
            groupExpanded = groupExpanded,
            isReordering = reorder.selectedGroupOrderId == group.id,
            groupIndex = section.index,
            displayGroups = displayGroups,
            context = context,
        )
    }
    if (!groupExpanded) return
    val categories = section.categories
    itemsIndexed(
        categories,
        key = { _, category -> "budget-category:${group.id}:${category.id}" },
        contentType = { _, _ -> "budget-category" },
    ) { index, category ->
        val gap =
            when {
                index == 0 -> TandemSpacing.small
                context.compact -> TandemSpacing.medium
                else -> TandemSpacing.large
            }
        BudgetCategoryItem(group, category, index, categories, context, Modifier.gapAbove(gap, listSpacing))
    }
}

/** Shifts a lazy row so the gap above it is [gap] rather than the list's own [listSpacing]. */
private fun Modifier.gapAbove(
    gap: Dp,
    listSpacing: Dp,
): Modifier =
    layout { measurable, constraints ->
        val shift = gap.roundToPx() - listSpacing.roundToPx()
        val placeable = measurable.measure(constraints)
        layout(placeable.width, (placeable.height + shift).coerceAtLeast(0)) { placeable.place(0, shift) }
    }

/** A spending category whose money this month has all gone, leaving nothing over and nothing overspent. */
internal fun isFullySpent(
    group: LiveCategoryGroupSummary,
    category: LiveCategorySummary,
): Boolean = !group.isIncome && category.balanceMinor == 0L && category.activityMinor != 0L

@Composable
private fun LazyItemScope.BudgetCategoryItem(
    group: LiveCategoryGroupSummary,
    category: LiveCategorySummary,
    categoryIndex: Int,
    orderedCategories: List<LiveCategorySummary>,
    context: BudgetGroupListContext,
    modifier: Modifier,
) {
    val state = context.state
    val reorder = context.reorder
    val actions = context.actions
    val startCategoryDrag = { actions.startCategoryDrag(group, category.id) }
    val dragCategoryBy = { delta: Float -> actions.dragCategoryBy(category.id, delta) }
    val dropCategoryDrag = { actions.dropCategoryDrag(group, category.id) }
    val listMotion = if (reorder.categoryDrag.draggedItemId == null) tandemListItemModifier(tandemReduceMotion) else Modifier
    val categoryCardModifier =
        listMotion.then(modifier).then(
            dragReorderItemModifier(
                itemId = category.id,
                dragState = reorder.categoryDrag,
                reduceMotion = tandemReduceMotion,
                dragEnabled = !state.readOnlyMode && orderedCategories.size > 1,
                onDragStarted = startCategoryDrag,
                onDragBy = dragCategoryBy,
                onDragStopped = dropCategoryDrag,
            ),
        )
    val snoozed = category.id in context.mobileSession.planning.snoozedTargets(state.selectedMonthId)
    BudgetCategoryCard(
        state = state,
        category = if (snoozed) category.copy(targetSnoozed = true) else category,
        compact = context.compact,
        modifier = categoryCardModifier,
        words = budgetCategoryWords(group.isIncome, context.isTrackingBudget),
        reorder =
            BudgetCategoryReorder(
                isReordering = reorder.selectedCategoryOrderId == category.id,
                canMoveUp = categoryIndex > 0,
                canMoveDown = categoryIndex < orderedCategories.lastIndex,
                onMoveUp = { actions.moveCategory(group, category.id, -1) },
                onMoveDown = { actions.moveCategory(group, category.id, 1) },
                onDragStarted = startCategoryDrag,
                onDragBy = dragCategoryBy,
                onDragStopped = dropCategoryDrag,
            ),
        onClick = {
            if (reorderModeConsumesItemTap(reorder.selectedCategoryOrderId)) {
                reorder.selectedCategoryOrderId = null
            } else {
                state.selectedCategoryGroupId = group.id
                state.selectedCategoryId = category.id
                context.navigation.open(AppRoute.CATEGORY_DETAIL)
            }
        },
    )
}
