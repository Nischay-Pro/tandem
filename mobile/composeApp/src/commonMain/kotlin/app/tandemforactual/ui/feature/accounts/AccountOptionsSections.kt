@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.CardNetwork
import app.tandemforactual.data.planning.currencyInfo
import app.tandemforactual.ui.core.format.flagCode
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.reopenBudgetAccount
import app.tandemforactual.ui.core.session.budgetActionFeedbackMessage
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.ui.ClosedWhenSubmitted
import app.tandemforactual.ui.core.ui.DebtTermsSheet
import app.tandemforactual.ui.core.ui.debtTermsSummary
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.core.ui.rememberSheetControl
import app.tandemforactual.ui.core.ui.saveDebtTermsWithUndo
import app.tandemforactual.ui.core.ui.submitting
import app.tandemforactual.ui.design.buttons.HeaderEditButton
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.templates.Heading
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_balance
import app.tandemforactual.ui.generated.resources.accounts_budget_status
import app.tandemforactual.ui.generated.resources.accounts_card_terms
import app.tandemforactual.ui.generated.resources.accounts_close_account
import app.tandemforactual.ui.generated.resources.accounts_closed_message
import app.tandemforactual.ui.generated.resources.accounts_currency
import app.tandemforactual.ui.generated.resources.accounts_currency_detail
import app.tandemforactual.ui.generated.resources.accounts_current_balance
import app.tandemforactual.ui.generated.resources.accounts_loan_terms
import app.tandemforactual.ui.generated.resources.accounts_off_budget_detail
import app.tandemforactual.ui.generated.resources.accounts_on_budget_detail
import app.tandemforactual.ui.generated.resources.accounts_rename
import app.tandemforactual.ui.generated.resources.bank_off_budget
import app.tandemforactual.ui.generated.resources.bank_on_budget
import app.tandemforactual.ui.generated.resources.header_account
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_reopen_account
import com.composables.icons.lucide.Coins
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Percent
import com.composables.icons.lucide.WalletCards
import com.composables.icons.lucide.X
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Account name heading with the rename button. */
@Composable
internal fun AccountOptionsHeader(
    accountName: String,
    liveAccount: LiveAccountSummary?,
    state: AppState,
    mobileSession: TandemMobileSession,
    onRename: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { Heading(maskedName(accountName)) }
        if (liveAccount != null) {
            HeaderEditButton(
                stringResource(Res.string.accounts_rename),
                enabled = !state.readOnlyMode && !mobileSession.isPerformingBudgetAction,
                onClick = onRename,
            )
        }
    }
    liveAccount?.let { AccountIconPicker(it, state, mobileSession) }
}

/** The account's type, balance, budget status and currency; type and currency can be changed here. */
@Composable
internal fun AccountOptionsDetails(
    account: LiveAccountSummary,
    accountBalance: String,
    currency: String,
    onKindChange: (AccountKind) -> Unit,
    onNetworkChange: (CardNetwork?) -> Unit,
    editable: Boolean,
    onOpenExchangeRates: () -> Unit,
) {
    SectionCard(stringResource(Res.string.header_account)) {
        AccountKindPicker(account.kind, suggested = !account.kindChosen, enabled = editable, onKindChange = onKindChange)
        DividerLine()
        if (account.kind == AccountKind.CREDIT_CARD) {
            CardNetworkPicker(account.cardNetwork, enabled = editable, onNetworkChange = onNetworkChange)
            DividerLine()
        }
        ListRow(
            stringResource(Res.string.accounts_balance),
            stringResource(Res.string.accounts_current_balance),
            accountBalance,
            leading = RowLeading.Icon(Lucide.WalletCards),
        )
        DividerLine()
        ListRow(
            stringResource(Res.string.accounts_budget_status),
            stringResource(if (account.offBudget) Res.string.accounts_off_budget_detail else Res.string.accounts_on_budget_detail),
            stringResource(if (account.offBudget) Res.string.bank_off_budget else Res.string.bank_on_budget),
            leading = RowLeading.Icon(Lucide.EyeOff),
        )
        DividerLine()
        ListRow(
            stringResource(Res.string.accounts_currency),
            stringResource(Res.string.accounts_currency_detail),
            currency,
            leading = RowLeading.Flag(currencyInfo(currency).flagCode, Lucide.Coins),
            onClick = onOpenExchangeRates,
        )
    }
}

/** Reopen button for a closed account, or close button for an open one, with action feedback. */
@Composable
internal fun AccountOpenCloseActions(
    liveAccount: LiveAccountSummary,
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    scope: CoroutineScope,
    onCloseAccount: () -> Unit,
) {
    val canClose = !liveAccount.closed && liveAccount.balanceMinor != null && !state.readOnlyMode
    if (liveAccount.closed) {
        InlineMessage(stringResource(Res.string.accounts_closed_message), InlineMessageKind.INFO)
        TandemActionButton(
            stringResource(Res.string.sync_mutation_summary_reopen_account),
            TandemActionButtonTone.NEUTRAL,
            Modifier.fillMaxWidth(),
            enabled = !state.readOnlyMode && !mobileSession.isPerformingBudgetAction,
            onClick = {
                scope.launch {
                    if (mobileSession.budgetEdits.reopenBudgetAccount(
                            state.selectedBudgetId,
                            liveAccount.id,
                            state.encryptedPassword.takeIf { it.isNotBlank() },
                        )
                    ) {
                        navigation.selectTab(AppRoute.ACCOUNTS)
                    }
                }
            },
        )
    } else {
        TandemActionButton(
            stringResource(Res.string.accounts_close_account),
            TandemActionButtonTone.DESTRUCTIVE,
            Modifier.fillMaxWidth(),
            icon = Lucide.X,
            enabled = canClose && !mobileSession.isPerformingBudgetAction,
            onClick = onCloseAccount,
        )
    }
    budgetActionFeedbackMessage(mobileSession)
}

/** A card's or loan's APR, minimum payment and due day, set here as well as from debt payoff. */
@Composable
internal fun AccountDebtTermsRow(
    account: LiveAccountSummary,
    state: AppState,
    mobileSession: TandemMobileSession,
    month: LiveBudgetMonthSummary?,
) {
    val scope = rememberCoroutineScope()
    val control = rememberSheetControl(account.id, state.selectedBudgetId, mobileSession.planning.planningRead)
    val opening = control.opening
    val terms = mobileSession.planning.debtTerms.firstOrNull { it.accountId == account.id }
    SurfaceCard {
        ListRow(
            stringResource(if (account.kind == AccountKind.CREDIT_CARD) Res.string.accounts_card_terms else Res.string.accounts_loan_terms),
            debtTermsSummary(terms, state::maskedCurrency),
            leading = RowLeading.Icon(Lucide.Percent),
            onClick =
                if (state.readOnlyMode) {
                    null
                } else {
                    { control.open(null) }
                },
        )
    }
    ClosedWhenSubmitted(state, mobileSession, "debt-terms", opening::close)
    DebtTermsSheet(
        account.takeIf { opening.editing },
        terms,
        mobileSession.budgetDisplaySettings,
        month?.groups.orEmpty().flatMap { it.categories },
        control.restore,
        onSave = { saved ->
            scope.launch {
                state.submitting("debt-terms") {
                    mobileSession.saveDebtTermsWithUndo(state.selectedBudgetId, saved, account.name)
                    true
                }
            }
            opening.close()
        },
        onDismiss = opening::close,
    )
}
