@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.queued.toBudgetCap
import app.tandemforactual.ui.core.TO_BUDGET_ID
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.named
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.format.parseAmountMinorUnits
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.EditIdentity
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budgetActionFeedbackMessage
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.SelectorItem
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.core.ui.AmountTextField
import app.tandemforactual.ui.core.ui.CategoryPickerContent
import app.tandemforactual.ui.core.ui.CategoryPickerDialog
import app.tandemforactual.ui.core.ui.ClosedWhenSubmitted
import app.tandemforactual.ui.core.ui.SelectorBalances
import app.tandemforactual.ui.core.ui.categoryBalances
import app.tandemforactual.ui.core.ui.submitting
import app.tandemforactual.ui.design.buttons.TouchTarget
import app.tandemforactual.ui.design.buttons.TouchTargetAction
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.feedback.TandemHaptics
import app.tandemforactual.ui.design.feedback.rememberTandemHaptics
import app.tandemforactual.ui.design.money.AvailableAmountPill
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowChevron
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.sheets.SheetActions
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.SheetSecondary
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.templates.NumberKeypadSlot
import app.tandemforactual.ui.design.templates.ProvideNumberKeypad
import app.tandemforactual.ui.design.templates.currentNumberKeypad
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_amount
import app.tandemforactual.ui.generated.resources.budget_cancel
import app.tandemforactual.ui.generated.resources.budget_move_all
import app.tandemforactual.ui.generated.resources.budget_move_choose_category
import app.tandemforactual.ui.generated.resources.budget_move_find_category
import app.tandemforactual.ui.generated.resources.budget_move_from
import app.tandemforactual.ui.generated.resources.budget_move_money
import app.tandemforactual.ui.generated.resources.budget_move_no_categories
import app.tandemforactual.ui.generated.resources.budget_move_search_categories
import app.tandemforactual.ui.generated.resources.budget_move_to_budget_capped
import app.tandemforactual.ui.generated.resources.budget_move_to_budget_empty
import app.tandemforactual.ui.generated.resources.budget_move_to_side
import app.tandemforactual.ui.generated.resources.budget_moving
import app.tandemforactual.ui.generated.resources.budget_to_budget
import app.tandemforactual.ui.generated.resources.budget_undo_moved
import app.tandemforactual.ui.generated.resources.budget_undo_moved_hidden
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Minus
import com.composables.icons.lucide.Plus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Sheet for moving money between two categories this month, or to and from To budget. */
@Composable
internal fun MoveMoneySheet(
    visible: Boolean,
    state: AppState,
    mobileSession: TandemMobileSession,
    category: LiveCategorySummary?,
    sheets: CategoryDetailSheetState,
    moveMoneyCategories: List<Pair<String, LiveCategorySummary>>,
    toBudgetMinor: Long?,
    scope: CoroutineScope,
) {
    var picking by rememberSaveable { mutableStateOf<MoveMoneySide?>(null) }
    val haptics = rememberTandemHaptics()
    ClosedWhenSubmitted(state, mobileSession, "move-money") { sheets.showMoveMoneyDialog = false }
    ProvideNumberKeypad(state.budgetDisplaySettings.numberSeparators()) { keypad ->
        TandemTaskSheet(
            visible = visible,
            onDismissRequest = { if (!mobileSession.isPerformingBudgetAction) sheets.showMoveMoneyDialog = false },
            onDismissed = { picking = null },
        ) {
            if (category != null) {
                val toBudgetLabel = stringResource(Res.string.budget_to_budget)
                val choices =
                    remember(moveMoneyCategories, toBudgetMinor, toBudgetLabel) {
                        MoveMoneyChoices(moveMoneyCategories, toBudgetMinor, toBudgetLabel)
                    }
                val balances = state.categoryBalances()
                val amountMinor = state.parseAmountMinorUnits(sheets.moveMoneyAmountDraft)
                val moveFor = { amount: Long? ->
                    choices.move(sheets.moveMoneyFromId, sheets.moveMoneyToId, amount, state.budgetDisplaySettings)
                }
                val canMove =
                    (moveFor(amountMinor) != null || keypad.sumWaiting) && !state.readOnlyMode && !mobileSession.isPerformingBudgetAction
                val submit = {
                    val move = if (canMove && keypad.commit()) moveFor(state.parseAmountMinorUnits(sheets.moveMoneyAmountDraft)) else null
                    if (move != null) submitMove(state, mobileSession, sheets, choices, move, scope, haptics)
                }
                SheetCard(
                    maxWidth = 480.dp,
                    header = {
                        BudgetSheetTitle(
                            stringResource(Res.string.budget_move_money),
                            mobileSession,
                        ) { sheets.showMoveMoneyDialog = false }
                    },
                    actions = {
                        NumberKeypadSlot()
                        MoveMoneyActions(mobileSession, sheets, canMove, submit)
                    },
                ) {
                    MoveMoneyFields(state, sheets, choices, balances, amountMinor) { picking = it }
                    budgetActionFeedbackMessage(mobileSession)
                }
                MoveMoneyPicker(picking, choices, balances, sheets) { picking = null }
            }
        }
    }
}

@Composable
private fun MoveMoneyFields(
    state: AppState,
    sheets: CategoryDetailSheetState,
    choices: MoveMoneyChoices,
    balances: SelectorBalances,
    amountMinor: Long?,
    onPick: (MoveMoneySide) -> Unit,
) {
    MoveMoneySideRow(
        stringResource(Res.string.budget_move_from),
        Lucide.Minus,
        choices.item(sheets.moveMoneyFromId),
        balances,
    ) { onPick(MoveMoneySide.FROM) }
    MoveMoneySideRow(
        stringResource(Res.string.budget_move_to_side),
        Lucide.Plus,
        choices.item(sheets.moveMoneyToId),
        balances,
    ) { onPick(MoveMoneySide.TO) }
    AmountTextField(
        state.budgetDisplaySettings,
        "move.amount",
        stringResource(Res.string.budget_amount),
        sheets.moveMoneyAmountDraft,
        { sheets.moveMoneyAmountDraft = it },
    )
    MoveAmountHints(state, sheets, choices, amountMinor)
}

/** Move all, and how much a move out of To budget actually moves when it has less than the amount. */
@Composable
private fun MoveAmountHints(
    state: AppState,
    sheets: CategoryDetailSheetState,
    choices: MoveMoneyChoices,
    amountMinor: Long?,
) {
    MoveAllPill(state, sheets, choices, amountMinor)
    val toBudget = choices.item(TO_BUDGET_ID)?.balanceMinor
    if (sheets.moveMoneyFromId == TO_BUDGET_ID && amountMinor != null && amountMinor > 0L) {
        val capped = toBudgetCap(amountMinor, toBudget)
        when {
            capped <= 0L -> {
                InlineMessage(stringResource(Res.string.budget_move_to_budget_empty), InlineMessageKind.INFO)
            }

            capped < amountMinor -> {
                InlineMessage(stringResource(Res.string.budget_move_to_budget_capped, state.maskedCurrency(capped)), InlineMessageKind.INFO)
            }
        }
    }
}

@Composable
private fun MoveAllPill(
    state: AppState,
    sheets: CategoryDetailSheetState,
    choices: MoveMoneyChoices,
    amountMinor: Long?,
) {
    val keypad = currentNumberKeypad()
    choices.item(sheets.moveMoneyFromId)?.balanceMinor?.takeIf { it > 0L }?.let { all ->
        val palette = tandemPalette
        val action =
            TouchTargetAction(
                onClick = {
                    keypad.close()
                    sheets.moveMoneyAmountDraft = state.formatAmount(all)
                },
                selected = amountMinor == all,
            )
        TouchTarget(action) { pressFeedback ->
            Text(
                stringResource(Res.string.budget_move_all),
                Modifier
                    .clip(RoundedCornerShape(TandemShapes.control))
                    .background(palette.accentSurface)
                    .then(pressFeedback)
                    .padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.small),
                color = palette.accent,
                fontSize = TandemTypography.compactBody,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

private enum class MoveMoneySide { FROM, TO }

@Composable
private fun MoveMoneySideRow(
    label: String,
    icon: ImageVector,
    choice: SelectorItem?,
    balances: SelectorBalances,
    onClick: () -> Unit,
) {
    val balance = choice?.balanceMinor
    ListRow(
        label,
        subtitle = choice?.label ?: stringResource(Res.string.budget_move_choose_category),
        leading = RowLeading.Icon(icon),
        onClick = onClick,
        trailingContent =
            if (balance != null) {
                {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
                        AvailableAmountPill(
                            balances.format(balance),
                            isOverspent = balance < 0L,
                            privacyModeEnabled = balances.privacyModeEnabled,
                            fractionDigits = balances.fractionDigits,
                            statusColors = balances.statusColors,
                        )
                        RowChevron()
                    }
                }
            } else {
                null
            },
    )
}

/** The transaction category picker, choosing one side of the move; the other side's choice isn't offered. */
@Composable
private fun MoveMoneyPicker(
    side: MoveMoneySide?,
    choices: MoveMoneyChoices,
    balances: SelectorBalances,
    sheets: CategoryDetailSheetState,
    onClose: () -> Unit,
) {
    val selectedId = if (side == MoveMoneySide.TO) sheets.moveMoneyToId else sheets.moveMoneyFromId
    val otherId = if (side == MoveMoneySide.TO) sheets.moveMoneyFromId else sheets.moveMoneyToId
    val (values, groups) = remember(choices, otherId) { choices.excluding(otherId) }
    CategoryPickerDialog(
        visible = side != null,
        content =
            CategoryPickerContent(
                title = stringResource(Res.string.budget_move_choose_category),
                searchLabel = stringResource(Res.string.budget_move_search_categories),
                searchPlaceholder = stringResource(Res.string.budget_move_find_category),
                noMatches = stringResource(Res.string.budget_move_no_categories),
                values = values,
                groups = groups,
                balances = balances,
            ),
        selectedId = selectedId,
        onSelect = { item ->
            if (side == MoveMoneySide.TO) {
                sheets.moveMoneyToId = item.id
            } else {
                sheets.moveMoneyFromId = item.id
            }
            onClose()
        },
        onDismiss = onClose,
    )
}

@Composable
private fun MoveMoneyActions(
    mobileSession: TandemMobileSession,
    sheets: CategoryDetailSheetState,
    canMove: Boolean,
    onMove: () -> Unit,
) {
    SheetActions(
        label = stringResource(if (mobileSession.isPerformingBudgetAction) Res.string.budget_moving else Res.string.budget_move_money),
        onClick = onMove,
        enabled = canMove,
        loading = mobileSession.isPerformingBudgetAction,
        icon = Lucide.Check,
        secondary =
            SheetSecondary(
                stringResource(Res.string.budget_cancel),
                { sheets.showMoveMoneyDialog = false },
                !mobileSession.isPerformingBudgetAction,
            ),
    )
}

/** Moves the money, then offers to move it back through the same queue. */
private fun submitMove(
    state: AppState,
    mobileSession: TandemMobileSession,
    sheets: CategoryDetailSheetState,
    choices: MoveMoneyChoices,
    move: MoneyMove.Between,
    scope: CoroutineScope,
    haptics: TandemHaptics,
) {
    val target = BudgetMonthTarget(state.selectedBudgetId, state.selectedMonthId, state.encryptedPassword.takeIf { it.isNotBlank() })
    val from = choices.item(sheets.moveMoneyFromId)?.label.orEmpty()
    val to = choices.item(sheets.moveMoneyToId)?.label.orEmpty()
    val amount = move.amountMinor
    val message =
        if (state.privacyModeEnabled) {
            uiText(Res.string.budget_undo_moved_hidden, named(from), named(to))
        } else {
            uiText(Res.string.budget_undo_moved, state.formatCurrency(amount), named(from), named(to))
        }
    val edit = EditIdentity()
    scope.launch {
        val moved =
            state.submitting("move-money") {
                mobileSession.finishing(target.budgetId) { budget ->
                    mobileSession.applyMoneyMove(target, move, edit).also { moved ->
                        if (moved) {
                            mobileSession.transactions.showUndoNotice(message, budget) {
                                mobileSession.undoMoneyMove(target, move, edit.operationId)
                            }
                        }
                    }
                }
            }
        haptics.performResult(moved)
        if (moved) sheets.showMoveMoneyDialog = false
    }
}
