@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import app.tandemforactual.ui.core.MONTH_LENGTH
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.format.rememberTodayIsoDate
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.BudgetAssignmentKind
import app.tandemforactual.ui.core.state.BudgetAssignmentPresentation
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.categoryCountLabel
import app.tandemforactual.ui.core.state.currencyFractionDigitsForDisplay
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.state.isBudgetSectionCollapsed
import app.tandemforactual.ui.core.state.toggleBudgetSection
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.money.PrivacyAmountText
import app.tandemforactual.ui.design.rows.CollapsibleSectionCard
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.design.theme.tandemRevealEnter
import app.tandemforactual.ui.design.theme.tandemRevealExit
import app.tandemforactual.ui.feature.budget.BillsStillDue
import app.tandemforactual.ui.feature.budget.stillToSpend
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.bills_still_due
import app.tandemforactual.ui.generated.resources.bills_still_due_overdue
import app.tandemforactual.ui.generated.resources.budget_auto_assign
import app.tandemforactual.ui.generated.resources.budget_auto_assign_detail
import app.tandemforactual.ui.generated.resources.budget_hold_next_month
import app.tandemforactual.ui.generated.resources.budget_month_summary
import app.tandemforactual.ui.generated.resources.budget_over_this_month
import app.tandemforactual.ui.generated.resources.budget_pace_on_track
import app.tandemforactual.ui.generated.resources.budget_still_to_spend
import app.tandemforactual.ui.generated.resources.budget_still_to_spend_per_day
import app.tandemforactual.ui.generated.resources.session_dot_pair
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.Gauge
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.WalletCards
import org.jetbrains.compose.resources.stringResource

/** Collapsible month summary: amount to assign, held money and what can still be spent. */
@Composable
internal fun BudgetMonthSummaryCard(
    state: AppState,
    summaryKey: String,
    groups: List<LiveCategoryGroupSummary>,
    assignmentPresentation: BudgetAssignmentPresentation,
    heldForNextMonthMinor: Long,
    heldPending: Boolean,
    isLiveBudget: Boolean,
    billsDue: BillsStillDue,
    totalBalanceMinor: Long?,
    sectionSpacing: Dp,
    onOpenHold: () -> Unit,
    onAutoAssign: () -> Unit = {},
) {
    val palette = tandemPalette
    val displayedAssignmentMinor = assignmentPresentation.amountMinor
    val readyToAssignColor =
        when (assignmentPresentation.kind) {
            BudgetAssignmentKind.OVERBUDGETED -> palette.negative
            BudgetAssignmentKind.TO_BUDGET -> palette.positive
            BudgetAssignmentKind.ALL_ASSIGNED -> palette.muted
        }
    val summaryExpanded = !state.isBudgetSectionCollapsed(summaryKey)
    Column {
        CollapsibleSectionCard(
            stringResource(Res.string.budget_month_summary, state.selectedMonth),
            stringResource(
                Res.string.session_dot_pair,
                categoryCountLabel(groups.sumOf { it.categories.size }).resolve(),
                stringResource(assignmentPresentation.label),
            ),
            actionContent = {
                PrivacyAmountText(
                    state.formatCurrency(displayedAssignmentMinor),
                    privacyModeEnabled = state.privacyModeEnabled,
                    fractionDigits = state.currencyFractionDigitsForDisplay,
                    animateChanges = true,
                    color = readyToAssignColor,
                    fontSize = TandemTypography.label,
                    fontWeight = FontWeight.SemiBold,
                )
            },
            actionColor = readyToAssignColor,
            expanded = summaryExpanded,
            onToggleExpanded = { state.toggleBudgetSection(summaryKey) },
        ) {}
        AnimatedVisibility(
            visible = summaryExpanded,
            enter = tandemRevealEnter(tandemReduceMotion),
            exit = tandemRevealExit(tandemReduceMotion),
        ) {
            SurfaceCard(Modifier.padding(top = sectionSpacing)) {
                Column {
                    BudgetAssignmentRow(state, assignmentPresentation, readyToAssignColor, isLiveBudget)
                    if (isLiveBudget && assignmentPresentation.kind == BudgetAssignmentKind.TO_BUDGET && !state.readOnlyMode) {
                        DividerLine()
                        ListRow(
                            stringResource(Res.string.budget_auto_assign),
                            stringResource(Res.string.budget_auto_assign_detail),
                            leading = RowLeading.Icon(Lucide.Sparkles),
                            onClick = onAutoAssign,
                        )
                    }
                    if (isLiveBudget) {
                        DividerLine()
                        BudgetHoldRow(state, heldForNextMonthMinor, heldPending, onOpenHold)
                    }
                    BudgetStillToSpendRow(state, isLiveBudget, billsDue, totalBalanceMinor)
                }
            }
        }
    }
}

@Composable
private fun BudgetAssignmentRow(
    state: AppState,
    assignmentPresentation: BudgetAssignmentPresentation,
    readyToAssignColor: Color,
    isLiveBudget: Boolean,
) {
    ListRow(
        stringResource(assignmentPresentation.label),
        if (isLiveBudget) state.selectedMonth else stringResource(Res.string.budget_pace_on_track),
        leading = RowLeading.Icon(Lucide.WalletCards),
        options = ListRowOptions(trailingColor = readyToAssignColor),
        trailingContent = {
            PrivacyAmountText(
                state.formatCurrency(assignmentPresentation.amountMinor),
                privacyModeEnabled = state.privacyModeEnabled,
                fractionDigits = state.currencyFractionDigitsForDisplay,
                animateChanges = true,
                color = readyToAssignColor,
                fontSize = TandemTypography.compactBody,
                fontWeight = FontWeight.SemiBold,
            )
        },
    )
}

@Composable
private fun BudgetHoldRow(
    state: AppState,
    heldForNextMonthMinor: Long,
    heldPending: Boolean,
    onOpenHold: () -> Unit,
) {
    ListRow(
        stringResource(Res.string.budget_hold_next_month),
        leading = RowLeading.Icon(Lucide.CalendarDays),
        trailingContent = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
            ) {
                if (heldPending) PendingBudgetSyncIcon()
                PrivacyAmountText(
                    state.formatCurrency(heldForNextMonthMinor),
                    privacyModeEnabled = state.privacyModeEnabled,
                    fractionDigits = state.currencyFractionDigitsForDisplay,
                    animateChanges = true,
                    color = tandemPalette.muted,
                    fontSize = TandemTypography.compactBody,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        onClick = onOpenHold,
    )
}

@Composable
internal fun BudgetStillToSpendRow(
    state: AppState,
    isLiveBudget: Boolean,
    billsDue: BillsStillDue,
    totalBalanceMinor: Long?,
) {
    val today = rememberTodayIsoDate()
    val left =
        totalBalanceMinor
            ?.takeIf { isLiveBudget && state.selectedMonthId == today.take(MONTH_LENGTH) }
            ?.let { stillToSpend(it, today, state.monthStart) }
    if (left != null) {
        val over = left.totalMinor < 0
        val bills = billsStillDueLabel(state, billsDue)
        DividerLine()
        ListRow(
            stringResource(if (over) Res.string.budget_over_this_month else Res.string.budget_still_to_spend),
            when {
                state.privacyModeEnabled -> {
                    null
                }

                over -> {
                    bills
                }

                else -> {
                    val perDay = stringResource(Res.string.budget_still_to_spend_per_day, state.formatCurrency(left.perDayMinor))
                    bills?.let { stringResource(Res.string.session_dot_pair, perDay, it) } ?: perDay
                }
            },
            leading = RowLeading.Icon(Lucide.Gauge),
            trailingContent = {
                PrivacyAmountText(
                    state.formatCurrency(left.totalMinor),
                    privacyModeEnabled = state.privacyModeEnabled,
                    fractionDigits = state.currencyFractionDigitsForDisplay,
                    animateChanges = true,
                    color = if (over) tandemPalette.negative else tandemPalette.text,
                    fontSize = TandemTypography.compactBody,
                    fontWeight = FontWeight.SemiBold,
                )
            },
        )
    }
}

@Composable
private fun billsStillDueLabel(
    state: AppState,
    billsDue: BillsStillDue,
): String? =
    when {
        billsDue.totalMinor <= 0 -> {
            null
        }

        billsDue.overdueMinor > 0 -> {
            stringResource(
                Res.string.bills_still_due_overdue,
                state.formatCurrency(billsDue.totalMinor),
                state.formatCurrency(billsDue.overdueMinor),
            )
        }

        else -> {
            stringResource(Res.string.bills_still_due, state.formatCurrency(billsDue.totalMinor))
        }
    }
