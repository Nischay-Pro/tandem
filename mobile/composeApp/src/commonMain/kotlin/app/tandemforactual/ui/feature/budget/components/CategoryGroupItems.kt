@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.BudgetReorderStatus
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.retryQueuedBudgetReorders
import app.tandemforactual.ui.core.session.dragReorderItemModifier
import app.tandemforactual.ui.core.session.reorderAccessibilityAction
import app.tandemforactual.ui.core.session.reorderModeConsumesItemTap
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.ui.categoryLeading
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.core.usage.WhereUsedRow
import app.tandemforactual.ui.design.buttons.HeaderEditButton
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.Badge
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.templates.AmountHero
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.feature.budget.BudgetItemReorderActions
import app.tandemforactual.ui.feature.budget.categorySpentMinor
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_add_category
import app.tandemforactual.ui.generated.resources.budget_amount_available
import app.tandemforactual.ui.generated.resources.budget_amount_expected
import app.tandemforactual.ui.generated.resources.budget_amount_remaining
import app.tandemforactual.ui.generated.resources.budget_edit_category_group
import app.tandemforactual.ui.generated.resources.budget_group_empty
import app.tandemforactual.ui.generated.resources.budget_group_empty_detail
import app.tandemforactual.ui.generated.resources.budget_hero_assigned_this_month
import app.tandemforactual.ui.generated.resources.budget_hero_budgeted_this_month
import app.tandemforactual.ui.generated.resources.budget_hero_received_this_month
import app.tandemforactual.ui.generated.resources.budget_row_received
import app.tandemforactual.ui.generated.resources.budget_row_received_of_expected
import app.tandemforactual.ui.generated.resources.budget_try_again
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Month label with edit button, reorder message and the group's amount summary. */
internal fun LazyListScope.categoryGroupHeaderItems(
    group: LiveCategoryGroupSummary,
    categoryMoveStatus: BudgetReorderStatus,
    context: CategoryGroupListContext,
) {
    val state = context.state
    val mobileSession = context.mobileSession
    item(key = "category-group-title:${group.id}") {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        ) {
            GroupIconTile(state, group, editable = context.isLiveBudget && !state.readOnlyMode)
            Box(Modifier.weight(1f)) {
                Badge(state.selectedMonth, tandemPalette.muted)
            }
            if (context.isLiveBudget) {
                HeaderEditButton(
                    stringResource(Res.string.budget_edit_category_group),
                    enabled = !state.readOnlyMode,
                ) {
                    context.screen.groupNameDraft = group.name
                    mobileSession.feedback.clearBudgetActionMessage()
                    context.screen.showGroupDialog = true
                }
            }
        }
    }
    categoryMoveStatus.message?.let { message ->
        item(key = "category-group-reorder-message:${group.id}") {
            CategoryReorderMessage(state, mobileSession, message.resolve(), categoryMoveStatus)
        }
    }
    item(key = "category-group-summary:${group.id}") {
        val hero = categoryGroupHero(group, context.isTrackingBudget) { state.maskedCurrency(it) }
        AmountHero(stringResource(hero.first), state.maskedCurrency(hero.second), hero.third?.resolve())
    }
    if (context.isLiveBudget) {
        item(key = "category-group-note:${group.id}") { CategoryGroupNoteSection(state, mobileSession, group) }
        item(key = "category-group-usage:${group.id}") {
            SurfaceCard { WhereUsedRow { context.screen.showUsageSheet = true } }
        }
    }
}

/** Reorder failure or warning with a retry action while moves are still queued. */
@Composable
internal fun CategoryReorderMessage(
    state: AppState,
    mobileSession: TandemMobileSession,
    message: String,
    status: BudgetReorderStatus,
) {
    InlineMessage(
        message,
        if (status.warning) InlineMessageKind.WARNING else InlineMessageKind.ERROR,
        Modifier.padding(horizontal = TandemSpacing.large),
        actionLabel = stringResource(Res.string.budget_try_again).takeIf { status.pendingCount > 0 },
        onAction =
            {
                mobileSession.budgetQueue.retryQueuedBudgetReorders(
                    state.selectedBudgetId,
                    state.encryptedPassword.takeIf(String::isNotBlank),
                )
            }.takeIf { status.pendingCount > 0 },
    )
}

/** Draggable rows for the group's visible categories, or a way to add the first one when it has none at all. */
internal fun LazyListScope.categoryGroupCategoryItems(
    group: LiveCategoryGroupSummary,
    orderedCategories: List<LiveCategorySummary>,
    context: CategoryGroupListContext,
    hasHiddenCategories: Boolean = false,
) {
    if (orderedCategories.isEmpty() && !hasHiddenCategories) {
        item(key = "category-group-no-categories:${group.id}") {
            EmptyStateCard(
                stringResource(Res.string.budget_group_empty),
                stringResource(Res.string.budget_group_empty_detail),
                actionLabel = stringResource(Res.string.budget_add_category).takeIf { context.isLiveBudget && !context.state.readOnlyMode },
                onAction = context::startAddingCategory,
            )
        }
    }
    items(orderedCategories, key = { "category-group:${group.id}:${it.id}" }) { category ->
        CategoryGroupCategoryCard(group, category, orderedCategories, context)
    }
}

@Composable
private fun LazyItemScope.CategoryGroupCategoryCard(
    group: LiveCategoryGroupSummary,
    category: LiveCategorySummary,
    orderedCategories: List<LiveCategorySummary>,
    context: CategoryGroupListContext,
) {
    val state = context.state
    val screen = context.screen
    val reorder = context.reorder
    val isLiveBudget = context.isLiveBudget
    val isReordering = screen.selectedCategoryOrderId == category.id
    val visibleName = maskedName(category.name)
    val categoryCardModifier =
        dragReorderItemModifier(
            itemId = category.id,
            dragState = reorder.dragReorder,
            reduceMotion = tandemReduceMotion,
            dragEnabled = isLiveBudget && !state.readOnlyMode && orderedCategories.size > 1,
            onDragStarted = { reorder.startDrag(category.id) },
            onDragBy = { reorder.dragBy(category.id, it) },
            onDragStopped = { reorder.dropDrag(category.id) },
        )
    SurfaceCard(
        modifier =
            categoryCardModifier
                .combinedClickable(
                    role = Role.Button,
                    onClickLabel = visibleName,
                    onClick = {
                        if (reorderModeConsumesItemTap(screen.selectedCategoryOrderId)) {
                            screen.selectedCategoryOrderId = null
                        } else {
                            state.selectedCategoryGroupId = group.id
                            state.selectedCategoryId = category.id
                            state.categoryEditRequested = false
                            context.navigation.open(AppRoute.CATEGORY_DETAIL)
                        }
                    },
                ).then(
                    if (isLiveBudget && !state.readOnlyMode && orderedCategories.size > 1) {
                        Modifier.reorderAccessibilityAction(visibleName) {
                            screen.selectedCategoryOrderId = category.id
                        }
                    } else {
                        Modifier
                    },
                ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CategoryGroupCategoryRow(state, category, isReordering, budgetCategoryWords(group.isIncome, context.isTrackingBudget))
            if (isReordering && isLiveBudget) {
                CategoryGroupCategoryReorderActions(category, orderedCategories, context)
            }
        }
    }
}

@Composable
private fun RowScope.CategoryGroupCategoryRow(
    state: AppState,
    category: LiveCategorySummary,
    isReordering: Boolean,
    words: BudgetCategoryWords,
) {
    val palette = tandemPalette
    ListRow(
        maskedName(category.name),
        if (isReordering) null else categoryRowSummary(category, words) { state.maskedCurrency(it) }.resolve(),
        if (isReordering || words.plan == null) null else state.maskedCurrency(category.assignedMinor),
        leading = state.categoryLeading(category.id, category.name),
        options =
            ListRowOptions(
                trailingColor =
                    when {
                        words.isIncome -> palette.text
                        category.balanceMinor >= 0 -> palette.positive
                        else -> palette.warning
                    },
                showChevron = !isReordering,
            ),
        modifier = Modifier.weight(1f),
    )
}

@Composable
private fun CategoryGroupCategoryReorderActions(
    category: LiveCategorySummary,
    orderedCategories: List<LiveCategorySummary>,
    context: CategoryGroupListContext,
) {
    val state = context.state
    val reorder = context.reorder
    val categoryIndex = orderedCategories.indexOfFirst { it.id == category.id }
    val canMoveUp = categoryIndex > 0
    val canMoveDown = categoryIndex >= 0 && categoryIndex < orderedCategories.lastIndex
    val moveCategory: (Int) -> Unit = { direction ->
        reorder.enqueueCategoryMove(category.id, direction)
    }
    BudgetItemReorderActions(
        itemName = maskedName(category.name),
        isHidden = false,
        canMoveUp = canMoveUp,
        canMoveDown = canMoveDown,
        enabled = !state.readOnlyMode,
        toggleEnabled = !state.readOnlyMode,
        dragEnabled = !state.readOnlyMode,
        onToggleHidden = {
            reorder.setCategoryHidden(category.id, reorder.categoryScopeId, hidden = true) {
                context.screen.selectedCategoryOrderId = null
                context.screen.showHidden = true
            }
        },
        onMoveUp = { moveCategory(-1) },
        onMoveDown = { moveCategory(1) },
        onDragStarted = { reorder.startDrag(category.id) },
        onDragBy = { reorder.dragBy(category.id, it) },
        onDragStopped = { reorder.dropDrag(category.id) },
    )
}

/** The group page's headline: what was planned (or received, for income), and what is left of it. */
internal fun categoryGroupHero(
    group: LiveCategoryGroupSummary,
    isTrackingBudget: Boolean,
    format: (Long) -> String,
): Triple<StringResource, Long, UiText?> =
    when {
        group.isIncome -> {
            Triple(
                Res.string.budget_hero_received_this_month,
                group.activityMinor,
                uiText(Res.string.budget_amount_expected, format(group.assignedMinor)).takeIf { isTrackingBudget },
            )
        }

        isTrackingBudget -> {
            Triple(
                Res.string.budget_hero_budgeted_this_month,
                group.assignedMinor,
                uiText(Res.string.budget_amount_remaining, format(group.balanceMinor)),
            )
        }

        else -> {
            Triple(
                Res.string.budget_hero_assigned_this_month,
                group.assignedMinor,
                uiText(Res.string.budget_amount_available, format(group.balanceMinor)),
            )
        }
    }

/** One category's month in a line: spending and what is left, or income received against what was expected. */
internal fun categoryRowSummary(
    category: LiveCategorySummary,
    words: BudgetCategoryWords,
    format: (Long) -> String,
): UiText =
    when {
        words.isIncome && words.plan != null -> {
            uiText(Res.string.budget_row_received_of_expected, format(category.activityMinor), format(category.assignedMinor))
        }

        words.isIncome -> {
            uiText(Res.string.budget_row_received, format(category.activityMinor))
        }

        else -> {
            uiText(words.spentSummary, format(categorySpentMinor(category.activityMinor)), format(category.balanceMinor))
        }
    }
