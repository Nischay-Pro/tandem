@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.data.store.observeAccountBalanceThrough
import app.tandemforactual.ui.core.format.hundredthsText
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.toHundredths
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.session.transactionSaveFailure
import app.tandemforactual.ui.core.session.transactions.createTransaction
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.maskAmount
import app.tandemforactual.ui.core.state.rememberAcrossPanes
import app.tandemforactual.ui.core.ui.rememberSubmitOnce
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.sheets.SheetActions
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.templates.FormNumberField
import app.tandemforactual.ui.design.templates.NumberKeypadSlot
import app.tandemforactual.ui.design.templates.ProvideNumberKeypad
import app.tandemforactual.ui.design.templates.budgetMoneySpec
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_balance_adjustment
import app.tandemforactual.ui.generated.resources.accounts_balance_adjustment_note
import app.tandemforactual.ui.generated.resources.accounts_balance_already
import app.tandemforactual.ui.generated.resources.accounts_balance_enter_number
import app.tandemforactual.ui.generated.resources.accounts_balance_in_credit
import app.tandemforactual.ui.generated.resources.accounts_balance_save
import app.tandemforactual.ui.generated.resources.accounts_new_balance
import app.tandemforactual.ui.generated.resources.accounts_update_balance
import kotlin.uuid.Uuid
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
    owesMoney: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (adjustmentMinor: Long) -> Unit,
) {
    var draft by state.paneMemory.rememberAcrossPanes("balance-draft", visible) { mutableStateOf(current.hundredthsText()) }
    val target = draft.toHundredths()
    val adjustment = target?.let { balanceAdjustmentMinor(current, it) }
    ProvideNumberKeypad(state.budgetDisplaySettings.numberSeparators()) { keypad ->
        TandemChoiceDialog(visible = visible, onDismissRequest = onDismiss) {
            SheetCard(
                header = {
                    TandemModalHeader(stringResource(Res.string.accounts_update_balance), onClose = onDismiss)
                },
                actions = {
                    NumberKeypadSlot()
                    SheetActions(
                        label = stringResource(Res.string.accounts_balance_save),
                        onClick = {
                            if (!keypad.commit()) return@SheetActions
                            draft.toHundredths()?.let { balanceAdjustmentMinor(current, it) }?.let(onSave)
                        },
                        enabled = adjustment != null,
                        loading = saving,
                    )
                },
            ) {
                BalanceDraftField("balance.new", stringResource(Res.string.accounts_new_balance), draft, state.budgetDisplaySettings) {
                    draft =
                        it
                }
                BalanceAdjustmentText(state, target, adjustment)
                CreditBalanceHint(owesMoney, target)
            }
        }
    }
}

/** An amount that may be negative, so a balance owed is typed with the keypad's sign key. */
@Composable
internal fun BalanceDraftField(
    id: String,
    label: String,
    draft: String,
    settings: BudgetDisplaySettings?,
    onDraftChange: (String) -> Unit,
) {
    FormNumberField(
        id,
        label,
        budgetMoneySpec(settings, negative = true, withSymbol = true),
        draft.ifEmpty {
            null
        },
        { onDraftChange(it.orEmpty()) },
    )
}

/** Says that a positive balance on a loan or card is money in credit; the sign typed is never changed. */
@Composable
internal fun CreditBalanceHint(
    owesMoney: Boolean,
    balanceMinor: Long?,
) {
    if (owesMoney && balanceMinor != null && balanceMinor > 0) {
        InlineMessage(stringResource(Res.string.accounts_balance_in_credit))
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
    transactionId: String = Uuid.random().toString(),
    waitsForSend: Boolean = false,
    onSaved: () -> Unit = {},
): Boolean {
    val budgetId = state.selectedBudgetId
    val amount = state.formatAmount(adjustmentMinor)
    val password = state.encryptedPassword.takeIf { it.isNotBlank() }
    val settings = state.budgetDisplaySettings
    return finishing(budgetId, notice = { transactionSaveFailure() }) { budget ->
        val saved =
            transactions.createTransaction(
                budgetId = budget,
                accountId = accountId,
                payeeId = null,
                categoryId = null,
                amountText = amount,
                dateText = platformTodayIsoDate(),
                notes = getString(Res.string.accounts_balance_adjustment_note),
                encryptionPassword = password,
                displaySettings = settings,
                transactionId = transactionId,
                waitsForSend = waitsForSend,
            )
        if (saved) onSaved()
        saved
    }
}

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
    val dismiss = { visible.value = false }
    AccountBalanceDialog(visible.value, state, current, submit.running, account.kind.owesMoney, dismiss) { adjustment ->
        submit.attempt {
            if (mobileSession.adjustAccountBalance(state, account.id, adjustment)) visible.value = false
        }
    }
}

private const val BALANCE_SIGN_WASH = 0.14f
