@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts.crypto

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.CryptoHolding
import app.tandemforactual.data.planning.CryptoMath
import app.tandemforactual.data.planning.CryptoValue
import app.tandemforactual.data.planning.CryptoValueSource
import app.tandemforactual.data.planning.cryptoHoldings
import app.tandemforactual.data.planning.deleteCryptoHolding
import app.tandemforactual.data.planning.saveCryptoHolding
import app.tandemforactual.ui.core.format.budgetCurrencyCode
import app.tandemforactual.ui.core.format.maskedAccountMoney
import app.tandemforactual.ui.core.format.platformFormatDateAtEpochMilliseconds
import app.tandemforactual.ui.core.format.platformFormatTimeAtEpochMilliseconds
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.session.planning.CryptoMarket
import app.tandemforactual.ui.core.session.planning.CryptoPriceProblem
import app.tandemforactual.ui.core.session.planning.CryptoPriceResult
import app.tandemforactual.ui.core.session.planning.LocalCryptoMarket
import app.tandemforactual.ui.core.session.planning.cryptoDueForPrice
import app.tandemforactual.ui.core.session.planning.fetchCryptoPrices
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.maskAmount
import app.tandemforactual.ui.core.ui.CloseWhenRecordGone
import app.tandemforactual.ui.core.ui.ClosedWhenSubmitted
import app.tandemforactual.ui.core.ui.rememberSheetControl
import app.tandemforactual.ui.core.ui.submitting
import app.tandemforactual.ui.design.cards.IntroCard
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.crypto_add
import app.tandemforactual.ui.generated.resources.crypto_holdings
import app.tandemforactual.ui.generated.resources.crypto_intro
import app.tandemforactual.ui.generated.resources.crypto_price_small
import app.tandemforactual.ui.generated.resources.crypto_prices_as_of
import app.tandemforactual.ui.generated.resources.crypto_prices_busy
import app.tandemforactual.ui.generated.resources.crypto_prices_off
import app.tandemforactual.ui.generated.resources.crypto_prices_unknown
import app.tandemforactual.ui.generated.resources.crypto_prices_unreachable
import app.tandemforactual.ui.generated.resources.crypto_prices_unreadable
import app.tandemforactual.ui.generated.resources.crypto_refresh
import app.tandemforactual.ui.generated.resources.crypto_row_manual
import app.tandemforactual.ui.generated.resources.crypto_row_priced
import app.tandemforactual.ui.generated.resources.crypto_row_quantity
import app.tandemforactual.ui.generated.resources.crypto_total
import app.tandemforactual.ui.generated.resources.crypto_total_usd
import app.tandemforactual.ui.generated.resources.crypto_total_usd_detail
import com.composables.icons.lucide.Bitcoin
import com.composables.icons.lucide.DollarSign
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Sigma
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import org.jetbrains.compose.resources.stringResource

/** Coins the person holds, valued at CoinLore's prices when they turned those on, with linked accounts kept in line. */
@Composable
internal fun CryptoHoldingsScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
    navigation: AppNavigation,
) {
    val market = LocalCryptoMarket.current
    val budgetId = state.selectedBudgetId
    val loadedHoldings by remember(budgetId) {
        mobileSession.planning.planningStore(budgetId)?.cryptoHoldings() ?: flowOf(emptyList())
    }.collectAsState(null)
    val holdings = loadedHoldings.orEmpty()
    var refreshes by remember { mutableIntStateOf(0) }
    val problems = rememberCryptoPrices(state, mobileSession, market, holdings, refreshes)
    val open = rememberCryptoEditor(state, mobileSession, liveAccounts, holdings, loadedHoldings != null)
    val budgetCurrency = state.budgetCurrencyCode
    val rates = mobileSession.planning.exchangeRates
    val pricesOn = state.cryptoPricesEnabled
    val values =
        remember(holdings, pricesOn, budgetCurrency, rates) { holdings.map { CryptoMath.value(it, pricesOn, budgetCurrency, rates) } }
    PageColumn {
        IntroCard(stringResource(Res.string.crypto_intro))
        if (!pricesOn) CryptoPricesOffCard(navigation)
        SectionCard(stringResource(Res.string.crypto_holdings)) {
            val totals = CryptoMath.totals(values)
            CryptoTotals(state, totals)
            values.forEachIndexed { index, value ->
                if (index > 0 || totals.isNotEmpty()) DividerLine()
                CryptoHoldingRow(state, value, pricesOn) { open(value.holding) }
            }
            CryptoPriceNotes(state, holdings, problems)
            if (!state.readOnlyMode) {
                if (pricesOn && holdings.any { it.coinId.isNotBlank() }) {
                    DividerLine()
                    ListRow(
                        stringResource(Res.string.crypto_refresh),
                        leading = RowLeading.Icon(Lucide.RefreshCw),
                        onClick = { refreshes++ },
                    )
                }
                if (values.isNotEmpty()) DividerLine()
                ListRow(stringResource(Res.string.crypto_add), leading = RowLeading.Icon(Lucide.Plus), onClick = { open(null) })
            }
        }
        liveAccounts
            .filter { account -> !account.closed && holdings.any { it.accountId == account.id } }
            .forEach { account -> CryptoAccountSection(state, mobileSession, account, holdings.filter { it.accountId == account.id }) }
    }
}

/** The coin sheet, restored with what was typed; returns what opens it for a holding or a new one. */
@Composable
private fun rememberCryptoEditor(
    state: AppState,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
    holdings: List<CryptoHolding>,
    read: Boolean,
): (CryptoHolding?) -> Unit {
    val budgetId = state.selectedBudgetId
    val control = rememberSheetControl(budgetId, budgetId, read)
    val opening = control.opening
    val selected = holdings.firstOrNull { it.id == opening.selectedId }
    CloseWhenRecordGone(opening, read, selected != null)
    ClosedWhenSubmitted(state, mobileSession, "crypto-holding", opening::close)
    val visible = opening.editing && (opening.selectedId == null || selected != null)
    val linkable = liveAccounts.filter { it.offBudget && !it.closed }
    val market = LocalCryptoMarket.current
    CryptoHoldingSheet(visible, selected, state, market, linkable, control.restore, onDismiss = opening::close) { saved ->
        val done =
            state.submitting("crypto-holding") {
                mobileSession.finishing(
                    budgetId,
                ) { budget -> saveCryptoChange(mobileSession, budget, saved, selected.takeIf { saved == null }, holdings) }
            }
        if (done) opening.close()
        done
    }
    return { holding -> control.open(holding?.id) }
}

@Composable
private fun CryptoPricesOffCard(navigation: AppNavigation) {
    SurfaceCard {
        ListRow(
            stringResource(Res.string.crypto_prices_off),
            leading = RowLeading.Icon(Lucide.RefreshCw),
            onClick = { navigation.open(AppRoute.CONNECTED_SERVICES) },
        )
    }
}

/** Saves [saved], or removes [removed] when there is nothing to save; false when the budget is read-only. */
private suspend fun saveCryptoChange(
    mobileSession: TandemMobileSession,
    budgetId: String,
    saved: CryptoHolding?,
    removed: CryptoHolding?,
    holdings: List<CryptoHolding>,
): Boolean {
    val store = mobileSession.planning.writableStore(budgetId) ?: return false
    when {
        saved != null -> store.saveCryptoHolding(withLatestPrice(saved, holdings))
        removed != null -> store.deleteCryptoHolding(removed.id)
    }
    return true
}

/** The edited holding with the newest price saved since the sheet opened, unless its coin changed. */
internal fun withLatestPrice(
    saved: CryptoHolding,
    holdings: List<CryptoHolding>,
): CryptoHolding {
    val latest = holdings.firstOrNull { it.id == saved.id && it.coinId == saved.coinId } ?: return saved
    return saved.copy(priceUsd = latest.priceUsd, pricedAtEpochMillis = latest.pricedAtEpochMillis)
}

@Composable
private fun CryptoTotals(
    state: AppState,
    totals: Map<String, Long>,
) {
    val budgetCurrency = state.budgetCurrencyCode
    totals[budgetCurrency]?.let { total ->
        ListRow(
            stringResource(Res.string.crypto_total),
            trailing = state.maskedAccountMoney(total, budgetCurrency),
            leading = RowLeading.Icon(Lucide.Sigma),
            options = ListRowOptions(showChevron = false),
        )
    }
    val dollars = totals[CryptoMath.USD]
    if (dollars != null && budgetCurrency != CryptoMath.USD) {
        ListRow(
            stringResource(Res.string.crypto_total_usd),
            stringResource(Res.string.crypto_total_usd_detail, budgetCurrency),
            trailing = state.maskedAccountMoney(dollars, CryptoMath.USD),
            leading = RowLeading.Icon(Lucide.DollarSign),
            options = ListRowOptions(showChevron = false),
        )
    }
}

@Composable
private fun CryptoHoldingRow(
    state: AppState,
    value: CryptoValue,
    pricesOn: Boolean,
    onEdit: () -> Unit,
) {
    val holding = value.holding
    val amount = stringResource(Res.string.crypto_row_quantity, holding.quantity, holding.symbol)
    val price = holding.priceUsd?.takeIf { pricesOn }
    val subtitle =
        when {
            value.source == CryptoValueSource.MARKET && price != null -> {
                stringResource(Res.string.crypto_row_priced, amount, coinPrice(state, price))
            }

            value.source == CryptoValueSource.MANUAL -> {
                stringResource(Res.string.crypto_row_manual, amount)
            }

            else -> {
                amount
            }
        }
    ListRow(
        holding.name,
        subtitle,
        trailing = value.valueMinor?.let { minor -> value.currency?.let { state.maskedAccountMoney(minor, it) } },
        leading = RowLeading.Icon(Lucide.Bitcoin),
        options = ListRowOptions(showChevron = !state.readOnlyMode),
        onClick = onEdit.takeUnless { state.readOnlyMode },
    )
}

/** One coin's price in US dollars, with every digit shown when it is under a cent. */
@Composable
private fun coinPrice(
    state: AppState,
    priceUsd: String,
): String {
    val cents = CryptoMath.usdMinor("1", priceUsd)
    return if (cents != null && cents > 0) {
        state.maskedAccountMoney(cents, CryptoMath.USD)
    } else {
        state.maskAmount(stringResource(Res.string.crypto_price_small, priceUsd))
    }
}

@Composable
private fun CryptoPriceNotes(
    state: AppState,
    holdings: List<CryptoHolding>,
    result: CryptoPriceResult?,
) {
    val pricedAt = holdings.filter { it.priceUsd != null }.mapNotNull { it.pricedAtEpochMillis }.minOrNull()
    if (!state.cryptoPricesEnabled || (pricedAt == null && result == null)) return
    DividerLine()
    SectionCardBody {
        when (result?.problem) {
            CryptoPriceProblem.UNREACHABLE -> InlineMessage(stringResource(Res.string.crypto_prices_unreachable), InlineMessageKind.WARNING)
            CryptoPriceProblem.BUSY -> InlineMessage(stringResource(Res.string.crypto_prices_busy), InlineMessageKind.WARNING)
            CryptoPriceProblem.UNREADABLE -> InlineMessage(stringResource(Res.string.crypto_prices_unreadable), InlineMessageKind.WARNING)
            null -> Unit
        }
        if (result != null && result.unknown.isNotEmpty()) {
            InlineMessage(stringResource(Res.string.crypto_prices_unknown, result.unknown.joinToString(", ")), InlineMessageKind.WARNING)
        }
        if (pricedAt != null) {
            val date = platformFormatDateAtEpochMilliseconds(pricedAt)
            InlineMessage(
                stringResource(Res.string.crypto_prices_as_of, date, platformFormatTimeAtEpochMilliseconds(pricedAt)),
                InlineMessageKind.INFO,
            )
        }
    }
}

/**
 * Looks up prices for holdings whose last price is ten minutes old, and for all of them after each tap on Refresh, at
 * most once a minute. What went wrong last, if anything.
 */
@Composable
private fun rememberCryptoPrices(
    state: AppState,
    mobileSession: TandemMobileSession,
    market: CryptoMarket,
    holdings: List<CryptoHolding>,
    refreshes: Int,
): CryptoPriceResult? {
    var result by remember { mutableStateOf<CryptoPriceResult?>(null) }
    val latest by rememberUpdatedState(holdings)
    val due = cryptoDueForPrice(holdings, market.now()).map { it.id }
    LaunchedEffect(state.cryptoPricesEnabled, state.readOnlyMode, due, refreshes) {
        val asked = if (refreshes > 0) latest.filter { it.coinId.isNotBlank() } else latest.filter { it.id in due }
        val skip = !state.cryptoPricesEnabled || state.readOnlyMode || asked.isEmpty()
        if (skip || !market.claim()) return@LaunchedEffect
        val source = market.open()
        val fetched =
            try {
                fetchCryptoPrices(asked, source) { delay(CryptoMarket.SPACING_MILLIS) }
            } finally {
                (source as? AutoCloseable)?.close()
            }
        if (fetched.problem == CryptoPriceProblem.BUSY || fetched.problem == CryptoPriceProblem.UNREACHABLE) market.pause()
        val store = mobileSession.planning.writableStore(state.selectedBudgetId)
        fetched.updated.forEach { store?.saveCryptoHolding(it) }
        result = fetched
    }
    return result?.takeIf { it.problem != null || it.unknown.isNotEmpty() }
}
