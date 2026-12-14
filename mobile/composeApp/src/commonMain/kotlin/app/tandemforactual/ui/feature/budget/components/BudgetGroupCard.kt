@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.dragReorderItemModifier
import app.tandemforactual.ui.core.session.reorderAccessibilityAction
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.BudgetCategoryStyle
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.categoryCountLabel
import app.tandemforactual.ui.core.state.currencyFractionDigitsForDisplay
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.state.toggleBudgetSection
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.feedback.ProgressBar
import app.tandemforactual.ui.design.feedback.ProgressBarStyle
import app.tandemforactual.ui.design.money.PrivacyAmountText
import app.tandemforactual.ui.design.templates.tandemListItemModifier
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.feature.budget.BudgetItemReorderActions
import app.tandemforactual.ui.feature.budget.categorySpentMinor
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_collapse_named
import app.tandemforactual.ui.generated.resources.budget_equation_available
import app.tandemforactual.ui.generated.resources.budget_expand_named
import app.tandemforactual.ui.generated.resources.budget_heading_assigned
import app.tandemforactual.ui.generated.resources.budget_heading_budgeted
import app.tandemforactual.ui.generated.resources.budget_heading_expected
import app.tandemforactual.ui.generated.resources.budget_open_named
import app.tandemforactual.ui.generated.resources.budget_word_received
import app.tandemforactual.ui.generated.resources.budget_word_remaining
import app.tandemforactual.ui.generated.resources.session_dot_pair
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Draggable header card for a budget category group. */
@Composable
internal fun LazyItemScope.BudgetGroupCard(
    group: LiveCategoryGroupSummary,
    groupSectionKey: String,
    groupExpanded: Boolean,
    isReordering: Boolean,
    groupIndex: Int,
    displayGroups: List<LiveCategoryGroupSummary>,
    context: BudgetGroupListContext,
) {
    val state = context.state
    val reorder = context.reorder
    val actions = context.actions
    val isLiveBudget = context.isLiveBudget
    val groupDrag = reorder.groupDrag
    val visibleName = maskedName(group.name)
    val openLabel = stringResource(Res.string.budget_open_named, visibleName)
    val isDragged = groupDrag.draggedItemId == group.id
    val headerShape = RoundedCornerShape(TandemShapes.large)
    val listMotion = if (groupDrag.draggedItemId == null) tandemListItemModifier(tandemReduceMotion) else Modifier
    Row(
        modifier =
            listMotion
                .then(
                    dragReorderItemModifier(
                        itemId = group.id,
                        dragState = groupDrag,
                        reduceMotion = tandemReduceMotion,
                        dragEnabled = isLiveBudget && !state.readOnlyMode && displayGroups.size > 1,
                        onDragStarted = { actions.startGroupDrag(group.id) },
                        onDragBy = { groupDrag.dragBy(it) },
                        onDragStopped = { actions.dropGroupDrag(group.id) },
                    ),
                ).fillMaxWidth()
                .padding(top = if (groupIndex > 0) TandemSpacing.small else TandemSpacing.extraSmall)
                .clip(headerShape)
                .background(if (isDragged || isReordering) tandemPalette.surface else Color.Transparent)
                .combinedClickable(
                    role = Role.Button,
                    onClickLabel = openLabel,
                    onClick = {
                        if (reorder.selectedGroupOrderId != null) {
                            reorder.selectedGroupOrderId = null
                        } else {
                            state.selectedCategoryGroupId = group.id
                            context.navigation.open(AppRoute.CATEGORY_GROUP)
                        }
                    },
                ).then(
                    if (isLiveBudget && !state.readOnlyMode && displayGroups.size > 1) {
                        Modifier.reorderAccessibilityAction(visibleName) { actions.selectGroup(group.id) }
                    } else {
                        Modifier
                    },
                ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GroupIconTile(state, group, Modifier.padding(start = TandemSpacing.extraSmall))
        BudgetGroupHeading(state, group, isReordering, context.isTrackingBudget)
        if (isReordering && isLiveBudget) {
            BudgetGroupReorderActions(group, groupIndex, displayGroups, visibleName, context)
        } else {
            BudgetGroupBalance(state, group, context.isTrackingBudget, groupExpanded, groupSectionKey)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RowScope.BudgetGroupHeading(
    state: AppState,
    group: LiveCategoryGroupSummary,
    isReordering: Boolean,
    isTrackingBudget: Boolean,
) {
    val palette = tandemPalette
    Column(
        Modifier
            .weight(1f)
            .padding(horizontal = TandemSpacing.medium, vertical = TandemSpacing.small),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
    ) {
        Text(
            maskedName(group.name),
            color = palette.text,
            fontSize = TandemTypography.cardTitle,
            fontWeight = FontWeight.Bold,
        )
        val headingAmount = budgetGroupHeadingAmount(group, isTrackingBudget).takeIf { state.budgetGroupTotals }
        when {
            isReordering || headingAmount == null -> {
                Text(
                    categoryCountLabel(group.categories.size).resolve(),
                    color = palette.muted,
                    fontSize = TandemTypography.caption,
                )
            }

            else -> {
                BudgetGroupHeadingTotals(state, group, headingAmount)
            }
        }
        if (state.budgetCategoryStyle == BudgetCategoryStyle.CARDS && !group.isIncome) {
            BudgetGroupProgressBar(group)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BudgetGroupHeadingTotals(
    state: AppState,
    group: LiveCategoryGroupSummary,
    headingAmount: Pair<Long, StringResource>,
) {
    val palette = tandemPalette
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PrivacyAmountText(
                state.formatCurrency(headingAmount.first),
                privacyModeEnabled = state.privacyModeEnabled,
                fractionDigits = state.currencyFractionDigitsForDisplay,
                color = palette.muted,
                fontSize = TandemTypography.caption,
            )
            Text(
                stringResource(headingAmount.second),
                color = palette.muted,
                fontSize = TandemTypography.caption,
            )
        }
        Text(
            stringResource(
                Res.string.session_dot_pair,
                "",
                categoryCountLabel(group.categories.size).resolve(),
            ).trimStart(),
            color = palette.muted,
            fontSize = TandemTypography.caption,
        )
    }
}

@Composable
private fun BudgetGroupReorderActions(
    group: LiveCategoryGroupSummary,
    groupIndex: Int,
    displayGroups: List<LiveCategoryGroupSummary>,
    visibleName: String,
    context: BudgetGroupListContext,
) {
    val actions = context.actions
    BudgetItemReorderActions(
        canMoveUp = groupIndex > 0,
        canMoveDown = groupIndex >= 0 && groupIndex < displayGroups.lastIndex,
        enabled = !context.state.readOnlyMode,
        itemName = visibleName,
        onDragStarted = { actions.startGroupDrag(group.id) },
        onDragBy = { context.reorder.groupDrag.dragBy(it) },
        onDragStopped = { actions.dropGroupDrag(group.id) },
        onMoveUp = { actions.enqueueGroupMove(group.id, -1) },
        onMoveDown = { actions.enqueueGroupMove(group.id, 1) },
    )
}

@Composable
private fun BudgetGroupProgressBar(group: LiveCategoryGroupSummary) {
    val palette = tandemPalette
    val groupSpent = categorySpentMinor(group.activityMinor)
    val groupRemaining = group.balanceMinor.coerceAtLeast(0L)
    val groupTotal = maxOf(group.assignedMinor, groupSpent + groupRemaining, groupSpent)
    val groupProgress =
        if (groupTotal > 0L) {
            (groupSpent.toDouble() / groupTotal.toDouble()).toFloat().coerceIn(0f, 1f)
        } else {
            0f
        }
    ProgressBar(
        groupProgress,
        if (group.balanceMinor < 0L) palette.warning else palette.accent,
        style = ProgressBarStyle(palette.accent.copy(alpha = 0.18f), thickness = TandemSpacing.extraSmall),
    )
}

@Composable
private fun BudgetGroupBalance(
    state: AppState,
    group: LiveCategoryGroupSummary,
    isTrackingBudget: Boolean,
    groupExpanded: Boolean,
    groupSectionKey: String,
) {
    val visibleName = maskedName(group.name)
    val openLabel = stringResource(Res.string.budget_open_named, visibleName)
    if (state.budgetGroupTotals) {
        BudgetGroupTotal(state, group, isTrackingBudget)
    }
    val arrowRotation by
        animateFloatAsState(
            targetValue = if (groupExpanded) 0f else -90f,
            animationSpec = tandemMotionSpec(tandemReduceMotion, TandemMotion.CONTROL_MILLIS),
            label = "group-chevron-${group.id}",
        )
    val toggleLabel =
        stringResource(
            if (groupExpanded) Res.string.budget_collapse_named else Res.string.budget_expand_named,
            visibleName,
        )
    Box(
        modifier =
            Modifier
                .size(MIN_TOUCH_TARGET)
                .clip(CircleShape)
                .clickable(
                    role = Role.Button,
                    onClickLabel = toggleLabel,
                    onClick = { state.toggleBudgetSection(groupSectionKey) },
                ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Lucide.ChevronDown,
            contentDescription = toggleLabel,
            modifier =
                Modifier
                    .size(TandemIconSize.medium)
                    .graphicsLayer { rotationZ = arrowRotation },
            tint = tandemPalette.muted,
        )
    }
}

@Composable
private fun BudgetGroupTotal(
    state: AppState,
    group: LiveCategoryGroupSummary,
    isTrackingBudget: Boolean,
) {
    Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall),
    ) {
        PrivacyAmountText(
            state.formatCurrency(if (group.isIncome) group.activityMinor else group.balanceMinor),
            privacyModeEnabled = state.privacyModeEnabled,
            fractionDigits = state.currencyFractionDigitsForDisplay,
            color =
                when {
                    group.isIncome -> tandemPalette.positive
                    state.budgetStatusColors && group.balanceMinor < 0L -> tandemPalette.negative
                    else -> tandemPalette.accent
                },
            fontSize = TandemTypography.compactBody,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            stringResource(budgetBalanceWord(group.isIncome, isTrackingBudget)),
            color = tandemPalette.muted,
            fontSize = TandemTypography.micro,
        )
    }
}

/** The planned amount a group header shows under its name, and the word for it; envelope income has none. */
internal fun budgetGroupHeadingAmount(
    group: LiveCategoryGroupSummary,
    isTrackingBudget: Boolean,
): Pair<Long, StringResource>? =
    when {
        group.isIncome && !isTrackingBudget -> null
        group.isIncome -> group.assignedMinor to Res.string.budget_heading_expected
        isTrackingBudget -> group.assignedMinor to Res.string.budget_heading_budgeted
        else -> group.assignedMinor to Res.string.budget_heading_assigned
    }

/** What the amount beside a group or category means: money received, left of the plan, or left in the envelope. */
internal fun budgetBalanceWord(
    isIncome: Boolean,
    isTrackingBudget: Boolean,
): StringResource =
    when {
        isIncome -> Res.string.budget_word_received
        isTrackingBudget -> Res.string.budget_word_remaining
        else -> Res.string.budget_equation_available
    }
