@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.ui.core.PERCENT
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.BudgetCategoryStyle
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.categoryIconChoice
import app.tandemforactual.ui.core.state.categoryIconFor
import app.tandemforactual.ui.core.state.currencyFractionDigitsForDisplay
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.ui.SelectedIcon
import app.tandemforactual.ui.core.ui.categoryLeading
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.ProgressBar
import app.tandemforactual.ui.design.feedback.ProgressBarStyle
import app.tandemforactual.ui.design.feedback.ProgressRing
import app.tandemforactual.ui.design.feedback.ProgressRingStyle
import app.tandemforactual.ui.design.money.AvailableAmountPill
import app.tandemforactual.ui.design.money.PrivacyAmountText
import app.tandemforactual.ui.design.money.amountAnnotatedString
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.feature.budget.BudgetItemReorderActions
import app.tandemforactual.ui.feature.budget.categoryActivityShownMinor
import app.tandemforactual.ui.feature.budget.categoryFundsMinor
import app.tandemforactual.ui.feature.budget.categoryProgress
import app.tandemforactual.ui.feature.budget.categorySpentMinor
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_equation_budgeted
import app.tandemforactual.ui.generated.resources.budget_equation_spent
import app.tandemforactual.ui.generated.resources.budget_received_amount
import app.tandemforactual.ui.generated.resources.budget_received_of_expected
import app.tandemforactual.ui.generated.resources.budget_row_spent_available
import app.tandemforactual.ui.generated.resources.budget_row_spent_remaining
import app.tandemforactual.ui.generated.resources.budget_spent_of_funds
import app.tandemforactual.ui.generated.resources.budget_status_over
import app.tandemforactual.ui.generated.resources.budget_status_remaining
import app.tandemforactual.ui.generated.resources.budget_word_assigned
import app.tandemforactual.ui.generated.resources.budget_word_expected
import app.tandemforactual.ui.generated.resources.budget_word_received
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Reorder callbacks shared by both budget category card styles. */
internal class BudgetCategoryReorder(
    val isReordering: Boolean = false,
    val canMoveUp: Boolean = false,
    val canMoveDown: Boolean = false,
    val onMoveUp: () -> Unit = {},
    val onMoveDown: () -> Unit = {},
    val onDragStarted: (() -> Unit)? = null,
    val onDragBy: ((Float) -> Unit)? = null,
    val onDragStopped: (() -> Unit)? = null,
)

/** The words a category row uses: its plan (none for envelope income), what happened, and its spending line. */
internal class BudgetCategoryWords(
    val isIncome: Boolean,
    val plan: StringResource?,
    val actual: StringResource,
    val spentSummary: StringResource = Res.string.budget_row_spent_available,
)

internal fun budgetCategoryWords(
    isIncome: Boolean,
    isTrackingBudget: Boolean,
): BudgetCategoryWords =
    when {
        isIncome -> {
            BudgetCategoryWords(true, Res.string.budget_word_expected.takeIf { isTrackingBudget }, Res.string.budget_word_received)
        }

        isTrackingBudget -> {
            BudgetCategoryWords(
                false,
                Res.string.budget_equation_budgeted,
                Res.string.budget_equation_spent,
                Res.string.budget_row_spent_remaining,
            )
        }

        else -> {
            BudgetCategoryWords(false, Res.string.budget_word_assigned, Res.string.budget_equation_spent)
        }
    }

/** A budget category drawn in the budget screen's [BudgetCategoryStyle]. */
@Composable
internal fun BudgetCategoryCard(
    state: AppState,
    category: LiveCategorySummary,
    compact: Boolean,
    modifier: Modifier = Modifier,
    reorder: BudgetCategoryReorder = BudgetCategoryReorder(),
    words: BudgetCategoryWords = budgetCategoryWords(isIncome = false, isTrackingBudget = false),
    onClick: () -> Unit,
) {
    if (state.budgetCategoryStyle != BudgetCategoryStyle.CARDS) {
        BudgetCategoryListCard(state, category, compact, modifier, reorder, words, onClick)
    } else if (words.isIncome) {
        IncomeCategoryProgressCard(state, category, modifier, reorder, words, onClick)
    } else {
        BudgetCategoryProgressCard(state, category, modifier, reorder, onClick)
    }
}

@Composable
private fun CategoryReorderActions(
    state: AppState,
    category: LiveCategorySummary,
    reorder: BudgetCategoryReorder,
) {
    BudgetItemReorderActions(
        itemName = maskedName(category.name),
        canMoveUp = reorder.canMoveUp,
        canMoveDown = reorder.canMoveDown,
        enabled = !state.readOnlyMode,
        onMoveUp = reorder.onMoveUp,
        onMoveDown = reorder.onMoveDown,
        onDragStarted = reorder.onDragStarted,
        onDragBy = reorder.onDragBy,
        onDragStopped = reorder.onDragStopped,
    )
}

@Composable
private fun BudgetCategoryListCard(
    state: AppState,
    category: LiveCategorySummary,
    compact: Boolean,
    modifier: Modifier,
    reorder: BudgetCategoryReorder,
    words: BudgetCategoryWords,
    onClick: () -> Unit,
) {
    SurfaceCard(modifier = modifier, animateSizeChanges = false) {
        ListRow(
            maskedName(category.name),
            leading = state.categoryLeading(category.id, category.name),
            options = ListRowOptions(dense = compact),
            subtitleContent = {
                Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
                    CategoryAssignedAndSpent(state, category, words)
                    if (!compact && state.budgetCategoryStyle == BudgetCategoryStyle.ROWS) {
                        CategoryInlineProgress(state, category, words)
                    }
                }
            },
            onClick = onClick,
            trailingContent = {
                if (reorder.isReordering) {
                    CategoryReorderActions(state, category, reorder)
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
                    ) {
                        if (category.pendingChanges) PendingBudgetSyncIcon()
                        if (category.targetSnoozed) TargetSnoozedIcon()
                        if (state.budgetCategoryStyle == BudgetCategoryStyle.RINGS) CategoryProgressRing(state, category, words)
                        if (words.isIncome) {
                            PrivacyAmountText(
                                state.formatCurrency(category.activityMinor),
                                privacyModeEnabled = state.privacyModeEnabled,
                                fractionDigits = state.currencyFractionDigitsForDisplay,
                                color = tandemPalette.positive,
                                fontSize = TandemTypography.compactBody,
                                fontWeight = FontWeight.SemiBold,
                            )
                        } else {
                            AvailableAmountPill(
                                state.formatCurrency(category.balanceMinor),
                                isOverspent = category.balanceMinor < 0,
                                privacyModeEnabled = state.privacyModeEnabled,
                                fractionDigits = state.currencyFractionDigitsForDisplay,
                                statusColors = state.budgetStatusColors,
                            )
                        }
                    }
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryAssignedAndSpent(
    state: AppState,
    category: LiveCategorySummary,
    words: BudgetCategoryWords,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall)) {
        words.plan?.let { plan ->
            Row(horizontalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall)) {
                Text(stringResource(plan), color = tandemPalette.muted, fontSize = TandemTypography.caption)
                PrivacyAmountText(
                    state.formatCurrency(category.assignedMinor),
                    privacyModeEnabled = state.privacyModeEnabled,
                    fractionDigits = state.currencyFractionDigitsForDisplay,
                    color = tandemPalette.muted,
                    fontSize = TandemTypography.caption,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall)) {
            Text(
                if (words.plan == null) stringResource(words.actual) else "· ${stringResource(words.actual)}",
                color = tandemPalette.muted,
                fontSize = TandemTypography.caption,
            )
            PrivacyAmountText(
                state.formatCurrency(categoryActivityShownMinor(category.activityMinor, words.isIncome)),
                privacyModeEnabled = state.privacyModeEnabled,
                fractionDigits = state.currencyFractionDigitsForDisplay,
                color = tandemPalette.muted,
                fontSize = TandemTypography.caption,
            )
        }
    }
}

@Composable
private fun CategoryInlineProgress(
    state: AppState,
    category: LiveCategorySummary,
    words: BudgetCategoryWords,
) {
    categoryProgressLook(state, category, words)?.let { look ->
        ProgressBar(look.fraction, look.color, style = ProgressBarStyle(look.track, thickness = TandemSpacing.extraSmall))
    }
}

@Composable
private fun CategoryProgressRing(
    state: AppState,
    category: LiveCategorySummary,
    words: BudgetCategoryWords,
) {
    categoryProgressLook(state, category, words)?.let { look ->
        ProgressRing(
            look.fraction,
            look.color,
            stringResource(look.description, (look.fraction * PERCENT).roundToInt()),
            TandemIconSize.medium,
            ProgressRingStyle(look.track, TandemSpacing.extraSmall, TandemMotion.REVEAL_MILLIS),
        )
    }
}

@Composable
private fun BudgetCategoryProgressCard(
    state: AppState,
    category: LiveCategorySummary,
    modifier: Modifier,
    reorder: BudgetCategoryReorder,
    onClick: () -> Unit,
) {
    val palette = tandemPalette
    val overspent = category.balanceMinor < 0L
    val statusColor =
        when {
            !state.budgetStatusColors -> palette.text
            overspent -> palette.negative
            else -> palette.positive
        }
    SurfaceCard(
        modifier = modifier,
        onClick = onClick,
        animateSizeChanges = false,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = TandemLayout.listRowHorizontalInset, vertical = TandemSpacing.medium),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TandemLayout.listRowGap),
        ) {
            Box(
                Modifier
                    .size(TandemLayout.listRowLeadingSize)
                    .clip(RoundedCornerShape(TandemShapes.medium))
                    .background(palette.raised),
                contentAlignment = Alignment.Center,
            ) {
                SelectedIcon(
                    state.categoryIconChoice(category.id),
                    state.categoryIconFor(category.id, category.name),
                    Modifier.size(TandemLayout.listRowIconSize),
                    palette.accent,
                    palette.raised,
                )
            }
            CategoryProgressDetails(state, category, overspent)
            if (reorder.isReordering) {
                CategoryReorderActions(state, category, reorder)
            } else {
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall)) {
                    PrivacyAmountText(
                        state.formatCurrency(category.balanceMinor),
                        privacyModeEnabled = state.privacyModeEnabled,
                        fractionDigits = state.currencyFractionDigitsForDisplay,
                        color = statusColor,
                        fontSize = TandemTypography.compactBody,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        stringResource(if (overspent) Res.string.budget_status_over else Res.string.budget_status_remaining),
                        color = statusColor,
                        fontSize = TandemTypography.micro,
                    )
                }
            }
        }
    }
}

@Composable
private fun RowScope.CategoryProgressDetails(
    state: AppState,
    category: LiveCategorySummary,
    overspent: Boolean,
) {
    val palette = tandemPalette
    val spentMinor = categorySpentMinor(category.activityMinor)
    val progress = categoryProgress(category.balanceMinor, category.activityMinor)
    Column(
        Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
    ) {
        Row {
            Text(
                maskedName(category.name),
                modifier = Modifier.weight(1f),
                color = palette.text,
                fontSize = TandemTypography.body,
                fontWeight = FontWeight.SemiBold,
            )
            if (category.pendingChanges) PendingBudgetSyncIcon()
            if (category.targetSnoozed) TargetSnoozedIcon()
        }
        val funds = categoryFundsMinor(category.balanceMinor, category.activityMinor)
        Text(
            amountAnnotatedString(
                stringResource(Res.string.budget_spent_of_funds, state.maskedCurrency(spentMinor), state.maskedCurrency(funds)),
                state.currencyFractionDigitsForDisplay,
            ),
            style = tabularTextStyle,
            color = palette.muted,
            fontSize = TandemTypography.caption,
        )
        ProgressBar(
            progress,
            categoryBarColor(state, overspent),
            style = ProgressBarStyle(palette.accent.copy(alpha = 0.16f)),
        )
    }
}

@Composable
private fun IncomeCategoryProgressCard(
    state: AppState,
    category: LiveCategorySummary,
    modifier: Modifier,
    reorder: BudgetCategoryReorder,
    words: BudgetCategoryWords,
    onClick: () -> Unit,
) {
    val palette = tandemPalette
    val received = category.activityMinor
    val expected = category.assignedMinor
    val progress = incomeProgress(received, expected)
    SurfaceCard(modifier = modifier, onClick = onClick, animateSizeChanges = false) {
        ListRow(
            maskedName(category.name),
            if (state.privacyModeEnabled) {
                null
            } else if (words.plan == null) {
                stringResource(Res.string.budget_received_amount, state.formatCurrency(received))
            } else {
                stringResource(Res.string.budget_received_of_expected, state.formatCurrency(received), state.formatCurrency(expected))
            },
            leading = state.categoryLeading(category.id, category.name),
            trailingContent = {
                if (reorder.isReordering) {
                    CategoryReorderActions(state, category, reorder)
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
                    ) {
                        if (category.pendingChanges) PendingBudgetSyncIcon()
                        if (category.targetSnoozed) TargetSnoozedIcon()
                        PrivacyAmountText(
                            state.formatCurrency(received),
                            privacyModeEnabled = state.privacyModeEnabled,
                            fractionDigits = state.currencyFractionDigitsForDisplay,
                            color = palette.positive,
                            fontSize = TandemTypography.compactBody,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            },
        )
        if (words.plan != null) {
            Box(
                Modifier.padding(
                    start = TandemLayout.listRowHorizontalInset,
                    end = TandemLayout.listRowHorizontalInset,
                    bottom = TandemSpacing.medium,
                ),
            ) {
                ProgressBar(progress, palette.positive)
            }
        }
    }
}
