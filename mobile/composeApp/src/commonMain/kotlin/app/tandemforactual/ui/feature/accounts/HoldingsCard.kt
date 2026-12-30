@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.YahooPriceSource
import app.tandemforactual.data.planning.Holding
import app.tandemforactual.data.planning.HoldingValue
import app.tandemforactual.data.planning.HoldingsMath
import app.tandemforactual.data.planning.HoldingsSummary
import app.tandemforactual.ui.core.HIDDEN_AMOUNT
import app.tandemforactual.ui.core.format.approximateInBudgetCurrency
import app.tandemforactual.ui.core.format.budgetCurrencyCode
import app.tandemforactual.ui.core.format.maskedAccountMoney
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.wholePercent
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.session.planning.LocalPriceSource
import app.tandemforactual.ui.core.session.planning.PriceFetchProblem
import app.tandemforactual.ui.core.session.planning.PriceFetchResult
import app.tandemforactual.ui.core.session.planning.PriceLookups
import app.tandemforactual.ui.core.session.planning.fetchHoldingPrices
import app.tandemforactual.ui.core.session.planning.holdingsDueForPrice
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.ui.CloseWhenRecordGone
import app.tandemforactual.ui.core.ui.ClosedWhenSubmitted
import app.tandemforactual.ui.core.ui.rememberSheetControl
import app.tandemforactual.ui.core.ui.submitting
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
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
import app.tandemforactual.ui.generated.resources.accounts_holdings_prices_busy
import app.tandemforactual.ui.generated.resources.accounts_holdings_prices_off
import app.tandemforactual.ui.generated.resources.accounts_holdings_prices_off_detail
import app.tandemforactual.ui.generated.resources.accounts_holdings_prices_unknown
import app.tandemforactual.ui.generated.resources.accounts_holdings_prices_unreachable
import app.tandemforactual.ui.generated.resources.accounts_holdings_prices_unreadable
import app.tandemforactual.ui.generated.resources.accounts_holdings_reconcile
import app.tandemforactual.ui.generated.resources.accounts_holdings_reconcile_detail
import app.tandemforactual.ui.generated.resources.accounts_holdings_set_up
import app.tandemforactual.ui.generated.resources.accounts_holdings_set_up_detail
import com.composables.icons.lucide.ChartCandlestick
import com.composables.icons.lucide.ChartLine
import com.composables.icons.lucide.ChartNoAxesCombined
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Scale
import com.composables.icons.lucide.TrendingDown
import com.composables.icons.lucide.TrendingUp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The holding sheet for [account], restored with what was typed; returns what opens it for a holding or a new one. */
@Composable
private fun rememberHoldingEditor(
    state: AppState,
    mobileSession: TandemMobileSession,
    account: LiveAccountSummary,
    accountCurrency: String,
    holdings: List<Holding>,
): (Holding?) -> Unit {
    val planning = mobileSession.planning
    val control = rememberSheetControl(account.id, state.selectedBudgetId, planning.planningRead)
    val opening = control.opening
    val selected = holdings.firstOrNull { it.id == opening.selectedId }
    CloseWhenRecordGone(opening, planning.planningRead, selected != null)
    ClosedWhenSubmitted(state, mobileSession, "holding-${account.id}", opening::close)
    val visible = opening.editing && (opening.selectedId == null || selected != null)
    val today = platformTodayIsoDate()
    HoldingSheet(visible, selected, account.id, accountCurrency, state, today, control.restore, onDismiss = opening::close) { saved ->
        val budgetId = state.selectedBudgetId
        val done =
            state.submitting("holding-${account.id}") {
                when {
                    saved != null -> mobileSession.finishing(budgetId) { budget -> planning.saveHolding(budget, saved) }
                    selected != null -> mobileSession.finishing(budgetId) { budget -> planning.deleteHolding(budget, selected.id) }
                    else -> true
                }
            }
        if (done) opening.close()
        done
    }
    return { holding -> control.open(holding?.id) }
}

/** An investment account's holdings: their market value, gain and mix, and a way to bring the balance in line. */
@Composable
internal fun HoldingsCard(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    account: LiveAccountSummary,
) {
    val planning = mobileSession.planning
    val holdings = planning.holdings.filter { it.accountId == account.id }
    val accountCurrency = planning.accountCurrencies[account.id] ?: state.budgetCurrencyCode
    val open = rememberHoldingEditor(state, mobileSession, account, accountCurrency, holdings)
    if (holdings.isEmpty()) {
        HoldingsSetUpRow(state, account) { open(null) }
        return
    }
    val prices = rememberHoldingPrices(state, mobileSession, holdings, accountCurrency)
    val summary =
        remember(holdings, accountCurrency, state.budgetCurrencyCode, planning.exchangeRates) {
            HoldingsMath.summary(holdings, accountCurrency, state.budgetCurrencyCode, planning.exchangeRates)
        }
    val money = { minor: Long -> state.maskedAccountMoney(minor, accountCurrency) }
    SectionCard(stringResource(Res.string.accounts_holdings), detail = stringResource(Res.string.accounts_holdings_detail)) {
        HoldingsTotals(state, mobileSession, account, summary, money)
        summary.values.forEach { value ->
            DividerLine()
            HoldingRow(state, value, summary, accountCurrency, money) { open(value.holding) }
        }
        if (summary.missingRates.isNotEmpty()) {
            SectionCardBody {
                InlineMessage(
                    stringResource(Res.string.accounts_holdings_missing_rates, summary.missingRates.sorted().joinToString(", ")),
                    InlineMessageKind.WARNING,
                )
            }
        }
        prices?.let { PriceFetchNotice(it) }
        if (!state.readOnlyMode) {
            DividerLine()
            HoldingsReconcileRow(state, mobileSession, account, summary, accountCurrency, money)
            DividerLine()
            ListRow(stringResource(Res.string.accounts_holdings_add), leading = RowLeading.Icon(Lucide.Plus), onClick = { open(null) })
            if (!state.investmentPricesEnabled && holdings.any { YahooPriceSource.isTicker(it.name) }) HoldingsPricesOffRow(navigation)
        }
    }
}

@Composable
private fun HoldingsSetUpRow(
    state: AppState,
    account: LiveAccountSummary,
    onSetUp: () -> Unit,
) {
    if (!account.kind.holdsInvestments || !account.offBudget || state.readOnlyMode) return
    SurfaceCard {
        ListRow(
            stringResource(Res.string.accounts_holdings_set_up),
            stringResource(Res.string.accounts_holdings_set_up_detail),
            leading = RowLeading.Icon(Lucide.ChartNoAxesCombined),
            onClick = onSetUp,
        )
    }
}

@Composable
private fun HoldingsPricesOffRow(navigation: AppNavigation) {
    DividerLine()
    ListRow(
        stringResource(Res.string.accounts_holdings_prices_off),
        stringResource(Res.string.accounts_holdings_prices_off_detail),
        leading = RowLeading.Icon(Lucide.RefreshCw),
        onClick = { navigation.open(AppRoute.CONNECTED_SERVICES) },
    )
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
        leading = RowLeading.Icon(Lucide.ChartLine),
    )
    val gain = summary.gainMinor
    val percent = summary.gainBasisPoints?.let { " (${if (it < 0) "−" else "+"}${wholePercent(it)})" }.orEmpty()
    ListRow(
        stringResource(if (gain < 0) Res.string.accounts_holdings_loss else Res.string.accounts_holdings_gain),
        stringResource(Res.string.accounts_holdings_paid, money(summary.costMinor)),
        trailing = signed(gain, money) + percent,
        leading = RowLeading.Icon(if (gain < 0) Lucide.TrendingDown else Lucide.TrendingUp),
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
            val priceLabel = state.maskedAccountMoney(price, holding.currency ?: accountCurrency)
            stringResource(Res.string.accounts_holdings_priced, holding.units, priceLabel, share)
        }
    ListRow(
        holding.name,
        subtitle,
        trailing = value.valueMinor?.let(money) ?: stringResource(Res.string.accounts_holdings_no_rate),
        options = ListRowOptions(showChevron = !state.readOnlyMode, muted = value.valueMinor == null),
        onClick = onEdit.takeUnless { state.readOnlyMode },
        leading = RowLeading.Icon(Lucide.ChartCandlestick),
    )
}

/** After a confirmation, adds the difference between the balance and the holdings' value as a transaction in Actual. */
@Composable
private fun HoldingsReconcileRow(
    state: AppState,
    mobileSession: TandemMobileSession,
    account: LiveAccountSummary,
    summary: HoldingsSummary,
    currency: String,
    money: (Long) -> String,
) {
    val balance = rememberBalanceToday(state, mobileSession, account)
    val adjustment = summary.reconciliationMinor(balance)
    val scope = rememberCoroutineScope()
    var saving by remember(account.id) { mutableStateOf(false) }
    var asking by remember(account.id) { mutableStateOf(false) }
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
    HoldingsAdjustmentDialog(asking, state, currency, balance, adjustment, onDismissRequest = { asking = false }) {
        asking = false
        saving = true
        scope.launch {
            try {
                mobileSession.adjustAccountBalance(state, account.id, adjustment)
            } finally {
                saving = false
            }
        }
    }
    ListRow(
        stringResource(Res.string.accounts_holdings_reconcile),
        stringResource(Res.string.accounts_holdings_reconcile_detail, signed(adjustment, money)),
        leading = RowLeading.Icon(Lucide.Scale),
        options = ListRowOptions(muted = saving),
        onClick = { asking = true }.takeUnless { saving || account.closed || mobileSession.isPerformingBudgetAction },
    )
}

private fun signed(
    minor: Long,
    money: (Long) -> String,
): String = money(minor).let { if (minor > 0 && it != HIDDEN_AMOUNT) "+$it" else it }

/** Looks up prices by ticker once a day when the person turned investment prices on; the result of the last lookup. */
@Composable
private fun rememberHoldingPrices(
    state: AppState,
    mobileSession: TandemMobileSession,
    holdings: List<Holding>,
    accountCurrency: String,
): PriceFetchResult? {
    val open = LocalPriceSource.current
    val today = platformTodayIsoDate()
    val due = holdingsDueForPrice(holdings, today)
    var result by remember(holdings.firstOrNull()?.accountId) { mutableStateOf<PriceFetchResult?>(null) }
    LaunchedEffect(state.investmentPricesEnabled, state.readOnlyMode, due.map { it.id }, today) {
        val skip = !state.investmentPricesEnabled || state.readOnlyMode || due.isEmpty()
        if (skip || !PriceLookups.claim(due, today)) return@LaunchedEffect
        val source = open()
        val fetched =
            try {
                fetchHoldingPrices(due, source, accountCurrency, today)
            } finally {
                (source as? AutoCloseable)?.close()
            }
        if (fetched.problem == PriceFetchProblem.BUSY || fetched.problem == PriceFetchProblem.UNREACHABLE) PriceLookups.pause(today)
        fetched.updated.forEach { mobileSession.planning.saveHolding(state.selectedBudgetId, it) }
        result = fetched
    }
    return result?.takeIf { state.investmentPricesEnabled && (it.problem != null || it.unknown.isNotEmpty()) }
}

@Composable
private fun PriceFetchNotice(result: PriceFetchResult) {
    SectionCardBody {
        val problem =
            when (result.problem) {
                PriceFetchProblem.UNREACHABLE -> Res.string.accounts_holdings_prices_unreachable
                PriceFetchProblem.BUSY -> Res.string.accounts_holdings_prices_busy
                PriceFetchProblem.UNREADABLE -> Res.string.accounts_holdings_prices_unreadable
                null -> null
            }
        problem?.let { InlineMessage(stringResource(it), InlineMessageKind.WARNING) }
        if (result.unknown.isNotEmpty()) {
            InlineMessage(
                stringResource(Res.string.accounts_holdings_prices_unknown, result.unknown.joinToString(", ")),
                InlineMessageKind.WARNING,
            )
        }
    }
}
