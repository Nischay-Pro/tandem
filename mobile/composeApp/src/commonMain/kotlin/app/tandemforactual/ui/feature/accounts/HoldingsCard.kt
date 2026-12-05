@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.Holding
import app.tandemforactual.data.planning.HoldingValue
import app.tandemforactual.data.planning.HoldingsMath
import app.tandemforactual.data.planning.HoldingsSummary
import app.tandemforactual.ui.core.format.approximateInBudgetCurrency
import app.tandemforactual.ui.core.format.budgetCurrencyCode
import app.tandemforactual.ui.core.format.formatAccountMoney
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.wholePercent
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_holdings
import app.tandemforactual.ui.generated.resources.accounts_holdings_add
import app.tandemforactual.ui.generated.resources.accounts_holdings_at_cost
import app.tandemforactual.ui.generated.resources.accounts_holdings_detail
import app.tandemforactual.ui.generated.resources.accounts_holdings_gain
import app.tandemforactual.ui.generated.resources.accounts_holdings_in_sync
import app.tandemforactual.ui.generated.resources.accounts_holdings_loss
import app.tandemforactual.ui.generated.resources.accounts_holdings_market_value
import app.tandemforactual.ui.generated.resources.accounts_holdings_missing_rates
import app.tandemforactual.ui.generated.resources.accounts_holdings_no_rate
import app.tandemforactual.ui.generated.resources.accounts_holdings_paid
import app.tandemforactual.ui.generated.resources.accounts_holdings_priced
import app.tandemforactual.ui.generated.resources.accounts_holdings_reconcile
import app.tandemforactual.ui.generated.resources.accounts_holdings_reconcile_detail
import app.tandemforactual.ui.generated.resources.accounts_holdings_set_up
import app.tandemforactual.ui.generated.resources.accounts_holdings_set_up_detail
import com.composables.icons.lucide.ChartNoAxesCombined
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Scale
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private const val HIDDEN = "•••"

/** An investment account's holdings: their market value, gain and mix, and a way to bring the balance in line. */
@Composable
internal fun HoldingsCard(
    state: AppState,
    mobileSession: TandemMobileSession,
    account: LiveAccountSummary,
) {
    val planning = mobileSession.planning
    val holdings = planning.holdings.filter { it.accountId == account.id }
    val accountCurrency = planning.accountCurrencies[account.id] ?: state.budgetCurrencyCode
    var editing by remember(account.id) { mutableStateOf(false) }
    var selected by remember(account.id) { mutableStateOf<Holding?>(null) }
    val open = { holding: Holding? ->
        selected = holding
        editing = true
    }
    HoldingSheet(editing, selected, account.id, accountCurrency, state, platformTodayIsoDate(), onDismiss = { editing = false }) { saved ->
        val budgetId = state.selectedBudgetId
        val current = selected
        val done =
            when {
                saved != null -> planning.saveHolding(budgetId, saved)
                current != null -> planning.deleteHolding(budgetId, current.id)
                else -> true
            }
        if (done) editing = false
        done
    }
    if (holdings.isEmpty()) {
        if (account.kind != AccountKind.INVESTMENT || !account.offBudget || state.readOnlyMode) return
        SurfaceCard {
            ListRow(
                stringResource(Res.string.accounts_holdings_set_up),
                stringResource(Res.string.accounts_holdings_set_up_detail),
                leading = RowLeading.Icon(Lucide.ChartNoAxesCombined),
                onClick = { open(null) },
            )
        }
        return
    }
    val summary =
        remember(holdings, accountCurrency, state.budgetCurrencyCode, planning.exchangeRates) {
            HoldingsMath.summary(holdings, accountCurrency, state.budgetCurrencyCode, planning.exchangeRates)
        }
    val money = { minor: Long -> if (state.privacyModeEnabled) HIDDEN else state.formatAccountMoney(minor, accountCurrency) }
    SectionCard(stringResource(Res.string.accounts_holdings), detail = stringResource(Res.string.accounts_holdings_detail)) {
        HoldingsTotals(state, mobileSession, account, summary, money)
        summary.values.forEach { value ->
            DividerLine()
            HoldingRow(state, value, summary, accountCurrency, money) { open(value.holding) }
        }
        if (summary.missingRates.isNotEmpty()) {
            SectionCardBody {
                BodyText(stringResource(Res.string.accounts_holdings_missing_rates, summary.missingRates.sorted().joinToString(", ")))
            }
        }
        if (!state.readOnlyMode) {
            DividerLine()
            HoldingsReconcileRow(state, mobileSession, account, summary, money)
            DividerLine()
            ListRow(stringResource(Res.string.accounts_holdings_add), leading = RowLeading.Icon(Lucide.Plus), onClick = { open(null) })
        }
    }
}

@Composable
private fun HoldingsTotals(
    state: AppState,
    mobileSession: TandemMobileSession,
    account: LiveAccountSummary,
    summary: HoldingsSummary,
    money: (Long) -> String,
) {
    val palette = tandemPalette
    ListRow(
        stringResource(Res.string.accounts_holdings_market_value),
        mobileSession.approximateInBudgetCurrency(state, account.id, summary.totalMinor).takeUnless { state.privacyModeEnabled },
        trailing = money(summary.totalMinor),
        options = ListRowOptions(showChevron = false),
    )
    val gain = summary.gainMinor
    val percent = summary.gainBasisPoints?.let { " (${if (it < 0) "−" else "+"}${wholePercent(it)})" }.orEmpty()
    ListRow(
        stringResource(if (gain < 0) Res.string.accounts_holdings_loss else Res.string.accounts_holdings_gain),
        stringResource(Res.string.accounts_holdings_paid, money(summary.costMinor)),
        trailing = signed(gain, money) + percent,
        options =
            ListRowOptions(
                showChevron = false,
                trailingColor =
                    when {
                        gain > 0 -> palette.positive
                        gain < 0 -> palette.negative
                        else -> null
                    },
            ),
    )
}

@Composable
private fun HoldingRow(
    state: AppState,
    value: HoldingValue,
    summary: HoldingsSummary,
    accountCurrency: String,
    money: (Long) -> String,
    onEdit: () -> Unit,
) {
    val holding = value.holding
    val share = wholePercent(summary.allocationBasisPoints(value))
    val price = holding.priceMinor
    val subtitle =
        if (value.atCost || price == null) {
            stringResource(Res.string.accounts_holdings_at_cost, holding.units, share)
        } else {
            val priceLabel = if (state.privacyModeEnabled) HIDDEN else state.formatAccountMoney(price, holding.currency ?: accountCurrency)
            stringResource(Res.string.accounts_holdings_priced, holding.units, priceLabel, share)
        }
    ListRow(
        holding.name,
        subtitle,
        trailing = value.valueMinor?.let(money) ?: stringResource(Res.string.accounts_holdings_no_rate),
        options = ListRowOptions(showChevron = !state.readOnlyMode, muted = value.valueMinor == null),
        onClick = onEdit.takeUnless { state.readOnlyMode },
    )
}

/** One tap adds the difference between the balance and the holdings' value as a transaction in Actual. */
@Composable
private fun HoldingsReconcileRow(
    state: AppState,
    mobileSession: TandemMobileSession,
    account: LiveAccountSummary,
    summary: HoldingsSummary,
    money: (Long) -> String,
) {
    val balance = rememberBalanceToday(state, mobileSession, account)
    val adjustment = summary.reconciliationMinor(balance)
    val scope = rememberCoroutineScope()
    var saving by remember(account.id) { mutableStateOf(false) }
    if (adjustment == null) {
        if (summary.missingRates.isEmpty()) {
            ListRow(
                stringResource(Res.string.accounts_holdings_in_sync),
                leading = RowLeading.Icon(Lucide.Scale),
                options = ListRowOptions(showChevron = false, muted = true),
            )
        }
        return
    }
    val reconcile = {
        saving = true
        scope.launch {
            try {
                mobileSession.adjustAccountBalance(state, account.id, adjustment)
            } finally {
                saving = false
            }
        }
        Unit
    }
    ListRow(
        stringResource(Res.string.accounts_holdings_reconcile),
        stringResource(Res.string.accounts_holdings_reconcile_detail, signed(adjustment, money)),
        leading = RowLeading.Icon(Lucide.Scale),
        options = ListRowOptions(muted = saving),
        onClick = reconcile.takeUnless { saving || account.closed || mobileSession.isPerformingBudgetAction },
    )
}

private fun signed(
    minor: Long,
    money: (Long) -> String,
): String = money(minor).let { if (minor > 0 && it != HIDDEN) "+$it" else it }
