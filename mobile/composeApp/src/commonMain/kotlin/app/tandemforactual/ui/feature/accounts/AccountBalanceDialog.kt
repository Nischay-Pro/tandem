@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.KeyboardType
import app.tandemforactual.data.store.observeAccountBalanceThrough
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.transactions.createTransaction
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.maskAmount
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.core.state.rememberAcrossPanes
import app.tandemforactual.ui.core.ui.rememberSubmitOnce
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.HapticEvent
import app.tandemforactual.ui.design.feedback.rememberTandemHaptics
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_balance_adjustment
import app.tandemforactual.ui.generated.resources.accounts_balance_adjustment_note
import app.tandemforactual.ui.generated.resources.accounts_balance_already
import app.tandemforactual.ui.generated.resources.accounts_balance_enter_number
import app.tandemforactual.ui.generated.resources.accounts_balance_save
import app.tandemforactual.ui.generated.resources.accounts_new_balance
import app.tandemforactual.ui.generated.resources.accounts_update_balance
import app.tandemforactual.ui.generated.resources.reconcile_sign_make_negative
import app.tandemforactual.ui.generated.resources.reconcile_sign_make_positive
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Minus
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Scale
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** The transaction amount that moves [currentMinor] to [targetMinor], or null when nothing needs to change. */
internal fun balanceAdjustmentMinor(
    currentMinor: Long,
    targetMinor: Long,
): Long? = (targetMinor - currentMinor).takeIf { it != 0L }

/**
 * Sets an account's balance to what the bank, lender or valuation says by adding the difference as one cleared
 * adjustment, as Actual's reconcile does. Useful for accounts nothing syncs, such as a car or a loan.
 */
@Composable
internal fun AccountBalanceDialog(
    visible: Boolean,
    state: AppState,
    current: Long,
    saving: Boolean,
    onDismiss: () -> Unit,
    onSave: (adjustmentMinor: Long) -> Unit,
) {
    var draft by state.paneMemory.rememberAcrossPanes("balance-draft", visible) { mutableStateOf(state.formatAmount(current)) }
    val target = state.parseAmountMinorUnits(draft)
    val adjustment = target?.let { balanceAdjustmentMinor(current, it) }
    TandemChoiceDialog(visible = visible, onDismissRequest = onDismiss) {
        SheetCard(
            header = {
                TandemModalHeader(stringResource(Res.string.accounts_update_balance), onClose = onDismiss, leadingIcon = Lucide.Scale)
            },
            actions = {
                TandemActionButton(
                    stringResource(Res.string.accounts_balance_save),
                    TandemActionButtonTone.PRIMARY,
                    Modifier.fillMaxWidth(),
                    enabled = adjustment != null,
                    loading = saving,
                ) {
                    adjustment?.let(onSave)
                }
            },
        ) {
            BalanceDraftField(stringResource(Res.string.accounts_new_balance), draft, saving) { draft = it }
            BalanceAdjustmentText(state, target, adjustment)
        }
    }
}

/** An amount field with a sign button, so a balance owed is easy to enter. */
@Composable
internal fun BalanceDraftField(
    label: String,
    draft: String,
    saving: Boolean,
    onDraftChange: (String) -> Unit,
) {
    val negative = statementBalanceIsNegative(draft)
    val focusManager = LocalFocusManager.current
    val haptics = rememberTandemHaptics()
    val palette = tandemPalette
    val signLabel =
        stringResource(if (negative) Res.string.reconcile_sign_make_positive else Res.string.reconcile_sign_make_negative)
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        Box(Modifier.weight(1f)) {
            TextFieldCard(
                label,
                draft,
                onDraftChange,
                TextFieldOptions(keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)),
            )
        }
        TandemIconButton(
            if (negative) Lucide.Minus else Lucide.Plus,
            signLabel,
            sizeDp = 52,
            iconSizeDp = 20,
            enabled = !saving,
            tint = if (negative) palette.negative else palette.text,
            containerColor = if (negative) palette.negative.copy(alpha = BALANCE_SIGN_WASH) else palette.surface,
            shape = RoundedCornerShape(TandemShapes.medium),
            borderColor = if (negative) palette.negative else palette.outline,
        ) {
            focusManager.clearFocus()
            haptics.perform(HapticEvent.SELECTION)
            onDraftChange(toggleStatementBalanceSign(draft))
        }
    }
}

@Composable
private fun BalanceAdjustmentText(
    state: AppState,
    target: Long?,
    adjustment: Long?,
) {
    Text(
        when {
            target == null -> stringResource(Res.string.accounts_balance_enter_number)
            adjustment == null -> stringResource(Res.string.accounts_balance_already)
            else -> stringResource(Res.string.accounts_balance_adjustment, state.maskAmount(state.formatAmount(adjustment)))
        },
        color = tandemPalette.muted,
        fontSize = TandemTypography.compactBody,
        style = tabularTextStyle,
    )
}

internal suspend fun TandemMobileSession.adjustAccountBalance(
    state: AppState,
    accountId: String,
    adjustmentMinor: Long,
): Boolean =
    transactions.createTransaction(
        budgetId = state.selectedBudgetId,
        accountId = accountId,
        payeeId = null,
        categoryId = null,
        amountText = state.formatAmount(adjustmentMinor),
        dateText = platformTodayIsoDate(),
        notes = getString(Res.string.accounts_balance_adjustment_note),
        encryptionPassword = state.encryptedPassword.takeIf { it.isNotBlank() },
        displaySettings = state.budgetDisplaySettings,
    )

/** [account]'s balance from transactions dated today or earlier, as the device holds it. */
@Composable
internal fun rememberBalanceToday(
    state: AppState,
    mobileSession: TandemMobileSession,
    account: LiveAccountSummary,
): Long {
    val today = platformTodayIsoDate()
    val local =
        remember(state.selectedBudgetId, account.id, today) {
            mobileSession.repository?.observeAccountBalanceThrough(state.selectedBudgetId, account.id, today)
        }?.collectAsState(null)?.value
    return local ?: account.balanceMinor ?: 0L
}

/** The Update balance dialog for [account], saving the adjustment through the transaction outbox. */
@Composable
internal fun AccountBalanceUpdate(
    visible: MutableState<Boolean>,
    state: AppState,
    mobileSession: TandemMobileSession,
    account: LiveAccountSummary,
) {
    val current = rememberBalanceToday(state, mobileSession, account)
    val submit = rememberSubmitOnce()
    AccountBalanceDialog(visible.value, state, current, submit.running, onDismiss = { visible.value = false }) { adjustment ->
        submit.attempt {
            if (mobileSession.adjustAccountBalance(state, account.id, adjustment)) visible.value = false
        }
    }
}

private const val BALANCE_SIGN_WASH = 0.14f
