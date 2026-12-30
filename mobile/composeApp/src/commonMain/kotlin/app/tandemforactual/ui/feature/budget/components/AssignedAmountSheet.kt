@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.named
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.format.parseAmountMinorUnits
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.EditIdentity
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budgetActionFeedbackMessage
import app.tandemforactual.ui.core.session.budgetMonthBody
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.currencyFractionDigitsForDisplay
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.core.ui.AmountTextField
import app.tandemforactual.ui.core.ui.ClosedWhenSubmitted
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.core.ui.submitting
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.TandemHaptics
import app.tandemforactual.ui.design.feedback.rememberTandemHaptics
import app.tandemforactual.ui.design.inputs.PillGrid
import app.tandemforactual.ui.design.money.PrivacyAmountText
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.sheets.SheetActions
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.SheetSecondary
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.templates.NumberKeypadSlot
import app.tandemforactual.ui.design.templates.ProvideNumberKeypad
import app.tandemforactual.ui.design.theme.TandemTypography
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
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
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
    ClosedWhenSubmitted(state, mobileSession, "assign-amount") { sheets.showAssignedAmountDialog = false }
    ProvideNumberKeypad(state.budgetDisplaySettings.numberSeparators()) { keypad ->
        TandemTaskSheet(
            visible = visible,
            onDismissRequest = { if (!mobileSession.isPerformingBudgetAction) sheets.showAssignedAmountDialog = false },
            onDismissed = {},
        ) {
            if (category != null) {
                val parsedAmount = state.parseAmountMinorUnits(sheets.assignedAmountDraft)

                fun savable(amount: Long?) = amount != null && amount >= 0 && amount != category.assignedMinor
                val canSave =
                    !state.readOnlyMode && !mobileSession.isPerformingBudgetAction && (savable(parsedAmount) || keypad.sumWaiting)
                val save = {
                    val amount = if (canSave && keypad.commit()) state.parseAmountMinorUnits(sheets.assignedAmountDraft) else null
                    if (amount != null &&
                        savable(amount)
                    ) {
                        saveAssignedAmount(state, mobileSession, category, amount, sheets, scope, haptics)
                    }
                }
                SheetCard(
                    maxWidth = 460.dp,
                    header = {
                        BudgetSheetTitle(
                            stringResource(Res.string.budget_title_amount, title),
                            mobileSession,
                        ) { sheets.showAssignedAmountDialog = false }
                    },
                    actions = {
                        NumberKeypadSlot()
                        AssignedAmountActions(mobileSession, sheets, canSave, save)
                    },
                ) {
                    Text(
                        "${maskedName(category.name)} · ${state.selectedMonth}",
                        color = tandemPalette.muted,
                        fontSize = TandemTypography.caption,
                    )
                    AmountTextField(
                        state.budgetDisplaySettings,
                        "assigned.amount",
                        stringResource(Res.string.budget_amount),
                        sheets.assignedAmountDraft,
                        { sheets.assignedAmountDraft = it },
                    )
                    AssignQuickFillPills(state, mobileSession, category, toBudgetMinor, parsedAmount) {
                        keypad.close()
                        sheets.assignedAmountDraft = state.formatAmount(it)
                    }
                    toBudgetMinor?.let { ToBudgetLeft(state, toBudgetLeft(it, category.assignedMinor, parsedAmount)) }
                    budgetActionFeedbackMessage(mobileSession)
                }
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
    SheetActions(
        label = stringResource(if (mobileSession.isPerformingBudgetAction) Res.string.budget_saving else Res.string.budget_save),
        onClick = onSave,
        enabled = canSave,
        loading = mobileSession.isPerformingBudgetAction,
        icon = Lucide.Check,
        secondary =
            SheetSecondary(
                stringResource(Res.string.budget_cancel),
                { sheets.showAssignedAmountDialog = false },
                !mobileSession.isPerformingBudgetAction,
            ),
    )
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
            uiText(Res.string.budget_undo_set_hidden, named(category.name))
        } else {
            uiText(Res.string.budget_undo_set, named(category.name), state.formatCurrency(amountMinor))
        }
    val edit = EditIdentity()
    scope.launch {
        val saved =
            state.submitting("assign-amount") {
                mobileSession.finishing(target.budgetId) { budget ->
                    mobileSession.applyMoneyMove(target, move, edit).also { saved ->
                        if (saved) {
                            mobileSession.transactions.showUndoNotice(message, budget) {
                                mobileSession.undoMoneyMove(target, move, edit.operationId)
                            }
                        }
                    }
                }
            }
        haptics.performResult(saved)
        if (saved) sheets.showAssignedAmountDialog = false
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
    PillGrid<AssignQuickFill?>(
        options = fills.map { (fill, _) -> fill to labels.getValue(fill) },
        selected = fills.firstOrNull { it.second == draftMinor }?.first,
        onSelect = { fill -> fills.firstOrNull { it.first == fill }?.let { onFill(it.second) } },
        columns = 2,
    )
}

/** What's left to budget if this amount is saved, in red once it would go below zero. */
@Composable
private fun ToBudgetLeft(
    state: AppState,
    leftMinor: Long,
) {
    ListRow(
        stringResource(Res.string.budget_to_budget_left),
        leading = RowLeading.None,
        options = ListRowOptions(dense = true, showChevron = false),
        trailingContent = {
            PrivacyAmountText(
                state.formatCurrency(leftMinor),
                privacyModeEnabled = state.privacyModeEnabled,
                color = if (leftMinor < 0L) tandemPalette.negative else tandemPalette.text,
                fontSize = TandemTypography.compactBody,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.End,
                fractionDigits = state.currencyFractionDigitsForDisplay,
            )
        },
    )
}

/** Icon, title and close button shared by the category detail money sheets. */
@Composable
internal fun BudgetSheetTitle(
    title: String,
    mobileSession: TandemMobileSession,
    onClose: () -> Unit,
) {
    TandemModalHeader(
        title = title,
        onClose = onClose,
        enabled = !mobileSession.isPerformingBudgetAction,
    )
}
