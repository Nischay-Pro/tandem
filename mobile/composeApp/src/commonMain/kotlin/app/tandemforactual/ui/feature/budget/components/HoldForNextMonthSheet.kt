@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.EditIdentity
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.disableAutoHold
import app.tandemforactual.ui.core.session.budget.holdBudgetForNextMonth
import app.tandemforactual.ui.core.session.budget.resetBudgetHold
import app.tandemforactual.ui.core.session.budget.undoEdit
import app.tandemforactual.ui.core.session.budgetActionFeedbackMessage
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.feedback.TandemHaptics
import app.tandemforactual.ui.design.feedback.rememberTandemHaptics
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.templates.AmountKeypadActions
import app.tandemforactual.ui.design.templates.InfoBubble
import app.tandemforactual.ui.design.templates.TransactionAmountField
import app.tandemforactual.ui.design.templates.TransactionAmountKeypad
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.feature.budget.holdableAmount
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.assignment_overbudgeted
import app.tandemforactual.ui.generated.resources.budget_cancel
import app.tandemforactual.ui.generated.resources.budget_disable_auto_hold
import app.tandemforactual.ui.generated.resources.budget_equation_held
import app.tandemforactual.ui.generated.resources.budget_held_next_month
import app.tandemforactual.ui.generated.resources.budget_hold_amount
import app.tandemforactual.ui.generated.resources.budget_hold_automatic_detail
import app.tandemforactual.ui.generated.resources.budget_hold_capped
import app.tandemforactual.ui.generated.resources.budget_hold_next_month
import app.tandemforactual.ui.generated.resources.budget_hold_overbudgeted
import app.tandemforactual.ui.generated.resources.budget_hold_overbudgeted_release
import app.tandemforactual.ui.generated.resources.budget_hold_release_all
import app.tandemforactual.ui.generated.resources.budget_holding
import app.tandemforactual.ui.generated.resources.budget_undo_held
import app.tandemforactual.ui.generated.resources.budget_undo_held_hidden
import app.tandemforactual.ui.generated.resources.budget_undo_released
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.WalletCards
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Sheet with a calculator keypad for holding money for next month. */
@Composable
internal fun HoldForNextMonthSheet(
    hold: HoldSheetState,
    state: AppState,
    mobileSession: TandemMobileSession,
    figures: HoldSheetFigures,
    scope: CoroutineScope,
) {
    val softwareKeyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(hold.keypadVisible) {
        if (hold.keypadVisible) {
            softwareKeyboard?.hide()
        }
    }

    fun closeHoldDialog() {
        hold.keypadVisible = false
        softwareKeyboard?.hide()
        hold.showDialog = false
    }
    TandemTaskSheet(
        visible = hold.showDialog,
        onDismissRequest = { if (!mobileSession.isPerformingBudgetAction) closeHoldDialog() },
        onDismissed = { hold.mounted = false },
    ) {
        SheetCard(
            header = {
                TandemModalHeader(
                    title = stringResource(holdTitle(figures)),
                    onClose = ::closeHoldDialog,
                    enabled = !mobileSession.isPerformingBudgetAction,
                    leadingIcon = Lucide.CalendarDays,
                )
            },
            actions = {
                HoldSheetActions(hold, state, mobileSession, figures, scope, ::closeHoldDialog)
            },
        ) {
            HoldSheetSummary(state, figures)
            if (figures.canHold) {
                HoldAmountEntry(hold, state, figures, onHideKeypad = {
                    hold.keypadVisible = false
                    softwareKeyboard?.hide()
                })
            } else {
                InlineMessage(stringResource(Res.string.budget_hold_automatic_detail), InlineMessageKind.INFO)
            }
            budgetActionFeedbackMessage(mobileSession)
        }
    }
}

/** Actual hides "Hold for next month" while an income category holds money, so the hold is only named then. */
internal fun holdTitle(figures: HoldSheetFigures): StringResource =
    if (figures.canHold) Res.string.budget_hold_next_month else Res.string.budget_held_next_month

@Composable
private fun HoldSheetSummary(
    state: AppState,
    figures: HoldSheetFigures,
) {
    val palette = tandemPalette
    val readyToAssignMinor = figures.readyToAssignMinor
    val heldForNextMonthMinor = figures.heldForNextMonthMinor
    ListRow(
        stringResource(if (readyToAssignMinor < 0) Res.string.assignment_overbudgeted else figures.assignmentPresentation.label),
        trailing = state.maskedCurrency(figures.assignmentPresentation.amountMinor),
        leading = RowLeading.Icon(Lucide.WalletCards),
    )
    ListRow(
        stringResource(Res.string.budget_equation_held),
        leading = RowLeading.Icon(Lucide.CalendarDays),
        trailingContent = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
            ) {
                if (figures.heldPending) PendingBudgetSyncIcon()
                Text(
                    state.maskedCurrency(heldForNextMonthMinor),
                    color = palette.muted,
                    fontSize = TandemTypography.compactBody,
                    fontWeight = FontWeight.SemiBold,
                    style = tabularTextStyle,
                )
            }
        },
    )
    if (readyToAssignMinor < 0) {
        InfoBubble(
            if (figures.heldByHandMinor > 0) {
                stringResource(Res.string.budget_hold_overbudgeted_release, state.maskedCurrency(-readyToAssignMinor))
            } else {
                stringResource(Res.string.budget_hold_overbudgeted)
            },
        )
    }
}

@Composable
private fun HoldAmountEntry(
    hold: HoldSheetState,
    state: AppState,
    figures: HoldSheetFigures,
    onHideKeypad: () -> Unit,
) {
    TransactionAmountField(
        amount = state.formatAmount(hold.amountMinor),
        amountMinorUnits = hold.amountMinor,
        transactionType = "Neutral",
        showCursor = hold.keypadVisible,
        onShowKeypad = { hold.keypadVisible = true },
        amountColorOverride = tandemPalette.accent,
    )
    AnimatedReveal(visible = hold.message != null) {
        InlineMessage(hold.message?.resolve().orEmpty(), InlineMessageKind.ERROR)
    }
    val holdable = holdableAmount(hold.amountMinor, figures.readyToAssignMinor)
    AnimatedReveal(visible = holdable in 1L..<hold.amountMinor) {
        InlineMessage(stringResource(Res.string.budget_hold_capped, state.maskedCurrency(holdable)), InlineMessageKind.INFO)
    }
    if (hold.keypadVisible) {
        TransactionAmountKeypad(
            AmountKeypadActions(
                onDigit = { hold.enterDigit(state, it) },
                onDelete = { hold.deleteDigit(state) },
                onOperator = { hold.chooseOperator(state, it) },
                onEquals = { hold.calculate(state) },
                onDone = onHideKeypad,
                onClear = { hold.clear() },
            ),
        )
    }
}

@Composable
private fun HoldSheetActions(
    hold: HoldSheetState,
    state: AppState,
    mobileSession: TandemMobileSession,
    figures: HoldSheetFigures,
    scope: CoroutineScope,
    closeHoldDialog: () -> Unit,
) {
    val heldByHandMinor = figures.heldByHandMinor
    val holdable = holdableAmount(hold.amountMinor, figures.readyToAssignMinor)
    val haptics = rememberTandemHaptics()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        if (heldByHandMinor > 0) {
            TandemActionButton(
                stringResource(Res.string.budget_hold_release_all),
                TandemActionButtonTone.NEUTRAL,
                Modifier.fillMaxWidth(),
                enabled = !state.readOnlyMode && !mobileSession.isPerformingBudgetAction,
                loading = mobileSession.isPerformingBudgetAction,
            ) {
                changeHold(state, mobileSession, scope, haptics, heldByHandMinor, 0L, closeHoldDialog)
            }
        }
        if (figures.canDisableAutoHold) DisableAutoHoldButton(state, mobileSession, scope, haptics, closeHoldDialog)
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TandemActionButton(
                stringResource(Res.string.budget_cancel),
                TandemActionButtonTone.NEUTRAL,
                Modifier.weight(1f),
                enabled = !mobileSession.isPerformingBudgetAction,
                onClick = closeHoldDialog,
            )
            if (figures.canHold) {
                TandemActionButton(
                    when {
                        mobileSession.isPerformingBudgetAction -> stringResource(Res.string.budget_holding)
                        else -> stringResource(Res.string.budget_hold_amount)
                    },
                    TandemActionButtonTone.PRIMARY,
                    Modifier.weight(1f),
                    icon = Lucide.Check,
                    enabled = !state.readOnlyMode && !mobileSession.isPerformingBudgetAction && holdable > 0L,
                    loading = mobileSession.isPerformingBudgetAction,
                ) {
                    changeHold(state, mobileSession, scope, haptics, heldByHandMinor, holdable, closeHoldDialog)
                }
            }
        }
    }
}

@Composable
private fun DisableAutoHoldButton(
    state: AppState,
    mobileSession: TandemMobileSession,
    scope: CoroutineScope,
    haptics: TandemHaptics,
    onDone: () -> Unit,
) {
    TandemActionButton(
        stringResource(Res.string.budget_disable_auto_hold),
        TandemActionButtonTone.PRIMARY,
        Modifier.fillMaxWidth(),
        enabled = !state.readOnlyMode && !mobileSession.isPerformingBudgetAction,
        loading = mobileSession.isPerformingBudgetAction,
    ) {
        val password = state.encryptedPassword.takeIf { it.isNotBlank() }
        scope.launch {
            val disabled = mobileSession.budgetEdits.disableAutoHold(state.selectedBudgetId, state.selectedMonthId, password)
            haptics.performResult(disabled)
            if (disabled) onDone()
        }
    }
}

/** Holds [heldMinor] for next month, or releases it all at zero, then offers to put back what was held before. */
private fun changeHold(
    state: AppState,
    mobileSession: TandemMobileSession,
    scope: CoroutineScope,
    haptics: TandemHaptics,
    previousMinor: Long,
    heldMinor: Long,
    onDone: () -> Unit,
) {
    val target = BudgetMonthTarget(state.selectedBudgetId, state.selectedMonthId, state.encryptedPassword.takeIf { it.isNotBlank() })
    val message =
        when {
            heldMinor == 0L -> uiText(Res.string.budget_undo_released)
            state.privacyModeEnabled -> uiText(Res.string.budget_undo_held_hidden)
            else -> uiText(Res.string.budget_undo_held, state.formatCurrency(heldMinor))
        }
    val edit = EditIdentity()
    val password = target.encryptionPassword
    scope.launch {
        val changed =
            if (heldMinor == 0L) {
                mobileSession.budgetEdits.resetBudgetHold(target.budgetId, target.month, password, edit)
            } else {
                mobileSession.budgetEdits.holdBudgetForNextMonth(target.budgetId, target.month, heldMinor, password, edit)
            }
        haptics.performResult(changed)
        if (changed) {
            onDone()
            mobileSession.transactions.showUndoNotice(message, target.budgetId) {
                mobileSession.budgetQueue.undoEdit(target.budgetId, edit.operationId) {
                    mobileSession.restoreHeldAmount(target, previousMinor, it.undoes)
                }
            }
        }
    }
}
