@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.parseAmountMinorUnits
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budgetActionFeedbackMessage
import app.tandemforactual.ui.core.session.budgetMonthBody
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.feedback.TandemHaptics
import app.tandemforactual.ui.design.feedback.rememberTandemHaptics
import app.tandemforactual.ui.design.inputs.FilterPills
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.templates.MoneyAmountInput
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemAlloFamily
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.feature.budget.categoryAssignedInMonth
import app.tandemforactual.ui.feature.budget.categorySpendingInMonth
import app.tandemforactual.ui.feature.budget.previousMonthId
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_amount
import app.tandemforactual.ui.generated.resources.budget_cancel
import app.tandemforactual.ui.generated.resources.budget_fill_all_to_budget
import app.tandemforactual.ui.generated.resources.budget_fill_cover_overspending
import app.tandemforactual.ui.generated.resources.budget_fill_last_month
import app.tandemforactual.ui.generated.resources.budget_fill_last_month_spending
import app.tandemforactual.ui.generated.resources.budget_save
import app.tandemforactual.ui.generated.resources.budget_saving
import app.tandemforactual.ui.generated.resources.budget_title_amount
import app.tandemforactual.ui.generated.resources.budget_to_budget_left
import app.tandemforactual.ui.generated.resources.budget_undo_set
import app.tandemforactual.ui.generated.resources.budget_undo_set_hidden
import app.tandemforactual.ui.generated.resources.budget_word_assigned
import app.tandemforactual.ui.generated.resources.common_close
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.WalletCards
import com.composables.icons.lucide.X
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Sheet for changing a category's assigned, budgeted or expected amount this month; [toBudgetMinor] is null on tracking budgets. */
@Composable
internal fun AssignedAmountSheet(
    visible: Boolean,
    state: AppState,
    mobileSession: TandemMobileSession,
    category: LiveCategorySummary?,
    sheets: CategoryDetailSheetState,
    scope: CoroutineScope,
    title: String = stringResource(Res.string.budget_word_assigned),
    toBudgetMinor: Long? = null,
) {
    val haptics = rememberTandemHaptics()
    TandemTaskSheet(
        visible = visible,
        onDismissRequest = { if (!mobileSession.isPerformingBudgetAction) sheets.showAssignedAmountDialog = false },
        onDismissed = {},
    ) {
        if (category != null) {
            val parsedAmount = state.parseAmountMinorUnits(sheets.assignedAmountDraft)
            val canSave =
                !state.readOnlyMode &&
                    !mobileSession.isPerformingBudgetAction &&
                    parsedAmount != null &&
                    parsedAmount >= 0 &&
                    parsedAmount != category.assignedMinor
            val save = {
                if (canSave && parsedAmount != null) {
                    saveAssignedAmount(state, mobileSession, category, parsedAmount, sheets, scope, haptics)
                }
            }
            SheetCard(
                maxWidth = 460.dp,
                header = {
                    BudgetSheetTitle(
                        Lucide.WalletCards,
                        stringResource(Res.string.budget_title_amount, title),
                        mobileSession,
                    ) { sheets.showAssignedAmountDialog = false }
                },
                actions = { AssignedAmountActions(mobileSession, sheets, canSave, save) },
            ) {
                Text("${category.name} · ${state.selectedMonth}", color = tandemPalette.muted, fontSize = TandemTypography.caption)
                MoneyAmountInput(
                    label = stringResource(Res.string.budget_amount),
                    value = sheets.assignedAmountDraft,
                    placeholder = state.formatAmount(0),
                    onValueChange = { sheets.assignedAmountDraft = it },
                    fractionDigits = state.budgetDisplaySettings?.currencyFractionDigits ?: 2,
                    autoFocus = true,
                    onDone = save,
                )
                AssignQuickFillPills(state, mobileSession, category, toBudgetMinor, parsedAmount) {
                    sheets.assignedAmountDraft = state.formatAmount(it)
                }
                toBudgetMinor?.let { ToBudgetLeft(state, toBudgetLeft(it, category.assignedMinor, parsedAmount)) }
                budgetActionFeedbackMessage(mobileSession)
            }
        }
    }
}

@Composable
private fun AssignedAmountActions(
    mobileSession: TandemMobileSession,
    sheets: CategoryDetailSheetState,
    canSave: Boolean,
    onSave: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        TandemActionButton(
            stringResource(Res.string.budget_cancel),
            TandemActionButtonTone.NEUTRAL,
            Modifier.weight(1f),
            enabled = !mobileSession.isPerformingBudgetAction,
        ) { sheets.showAssignedAmountDialog = false }
        TandemActionButton(
            stringResource(if (mobileSession.isPerformingBudgetAction) Res.string.budget_saving else Res.string.budget_save),
            TandemActionButtonTone.PRIMARY,
            Modifier.weight(1f),
            icon = Lucide.Check,
            enabled = canSave,
            loading = mobileSession.isPerformingBudgetAction,
            onClick = onSave,
        )
    }
}

/** Saves the amount, then offers to put back what was there before through the same queue. */
private fun saveAssignedAmount(
    state: AppState,
    mobileSession: TandemMobileSession,
    category: LiveCategorySummary,
    amountMinor: Long,
    sheets: CategoryDetailSheetState,
    scope: CoroutineScope,
    haptics: TandemHaptics,
) {
    val target = BudgetMonthTarget(state.selectedBudgetId, state.selectedMonthId, state.encryptedPassword.takeIf { it.isNotBlank() })
    val move = MoneyMove.SetAssigned(category.id, amountMinor, category.assignedMinor)
    val message =
        if (state.privacyModeEnabled) {
            uiText(Res.string.budget_undo_set_hidden, category.name)
        } else {
            uiText(Res.string.budget_undo_set, category.name, state.formatCurrency(amountMinor))
        }
    scope.launch {
        val saved = mobileSession.applyMoneyMove(target, move)
        haptics.performResult(saved)
        if (saved) {
            sheets.showAssignedAmountDialog = false
            mobileSession.transactions.showUndoNotice(message, target.budgetId) { mobileSession.applyMoneyMove(target, move.reversed()) }
        }
    }
}

/** One-tap amounts: last month's plan or spending, covering overspending, or everything left to budget. */
@Composable
private fun AssignQuickFillPills(
    state: AppState,
    mobileSession: TandemMobileSession,
    category: LiveCategorySummary,
    toBudgetMinor: Long?,
    draftMinor: Long?,
    onFill: (Long) -> Unit,
) {
    val monthId = state.selectedMonthId
    var lastMonth by remember(state.selectedBudgetId, monthId, category.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(state.selectedBudgetId, monthId, category.id) {
        lastMonth = previousMonthId(monthId)?.let { mobileSession.budgetMonthBody(state.selectedBudgetId, it) }
    }
    val fills =
        assignQuickFills(
            category,
            categoryAssignedInMonth(lastMonth, category.id),
            categorySpendingInMonth(lastMonth, category.id),
            toBudgetMinor,
        )
    if (fills.isEmpty()) return
    val labels =
        mapOf(
            AssignQuickFill.LAST_MONTH to stringResource(Res.string.budget_fill_last_month),
            AssignQuickFill.LAST_MONTH_SPENDING to stringResource(Res.string.budget_fill_last_month_spending),
            AssignQuickFill.COVER_OVERSPENDING to stringResource(Res.string.budget_fill_cover_overspending),
            AssignQuickFill.ALL_TO_BUDGET to stringResource(Res.string.budget_fill_all_to_budget),
        )
    FilterPills<AssignQuickFill?>(
        options = fills.map { (fill, _) -> fill to labels.getValue(fill) },
        selected = fills.firstOrNull { it.second == draftMinor }?.first,
        onSelect = { fill -> fills.firstOrNull { it.first == fill }?.let { onFill(it.second) } },
    )
}

/** What's left to budget if this amount is saved, in red once it would go below zero. */
@Composable
private fun ToBudgetLeft(
    state: AppState,
    leftMinor: Long,
) {
    val palette = tandemPalette
    Text(
        stringResource(Res.string.budget_to_budget_left, state.maskedCurrency(leftMinor)),
        color = if (leftMinor < 0L) palette.negative else palette.muted,
        fontSize = TandemTypography.caption,
        fontWeight = FontWeight.SemiBold,
    )
}

/** Icon, title and close button shared by the category detail money sheets. */
@Composable
internal fun BudgetSheetTitle(
    icon: ImageVector,
    title: String,
    mobileSession: TandemMobileSession,
    onClose: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(TandemIconSize.large), tint = tandemPalette.accent)
        Text(
            title,
            modifier = Modifier.weight(1f),
            color = tandemPalette.text,
            fontSize = TandemTypography.sectionTitle,
            fontFamily = tandemAlloFamily(),
            fontWeight = FontWeight.Bold,
        )
        TandemIconButton(
            Lucide.X,
            stringResource(Res.string.common_close),
            sizeDp = 40,
            iconSizeDp = 18,
            enabled = !mobileSession.isPerformingBudgetAction,
        ) { onClose() }
    }
}
