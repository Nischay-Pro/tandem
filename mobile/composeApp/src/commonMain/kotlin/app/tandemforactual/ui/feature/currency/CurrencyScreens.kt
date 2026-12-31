@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.currency
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.ExchangeRate
import app.tandemforactual.data.planning.currencyInfo
import app.tandemforactual.data.planning.rateBetween
import app.tandemforactual.ui.core.format.budgetCurrencyCode
import app.tandemforactual.ui.core.format.flagCode
import app.tandemforactual.ui.core.format.formatCounted
import app.tandemforactual.ui.core.format.maskedAccountMoney
import app.tandemforactual.ui.core.format.missingRateCurrencies
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.session.planning.ExchangeRateFetching
import app.tandemforactual.ui.core.session.planning.PlanningController
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.maskAmount
import app.tandemforactual.ui.core.state.rememberBudgetChoice
import app.tandemforactual.ui.core.state.rememberBuiltCounting
import app.tandemforactual.ui.core.ui.MissingRatesMessage
import app.tandemforactual.ui.core.ui.accountTypeIcon
import app.tandemforactual.ui.core.ui.rememberSubmitOnce
import app.tandemforactual.ui.design.cards.IntroCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowBadge
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SkeletonRows
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.connections_exchange_rates_short
import app.tandemforactual.ui.generated.resources.currency_account_currencies
import app.tandemforactual.ui.generated.resources.currency_all_open_accounts
import app.tandemforactual.ui.generated.resources.currency_budget_suffix
import app.tandemforactual.ui.generated.resources.currency_estimates_note
import app.tandemforactual.ui.generated.resources.currency_fetch_next_time
import app.tandemforactual.ui.generated.resources.currency_intro
import app.tandemforactual.ui.generated.resources.currency_last_fetched
import app.tandemforactual.ui.generated.resources.currency_needs_rate
import app.tandemforactual.ui.generated.resources.currency_net_worth_approximate
import app.tandemforactual.ui.generated.resources.currency_net_worth_in
import app.tandemforactual.ui.generated.resources.currency_no_rate_yet
import app.tandemforactual.ui.generated.resources.currency_rate_as_of
import app.tandemforactual.ui.generated.resources.currency_rate_as_of_fetched
import app.tandemforactual.ui.generated.resources.currency_rate_row
import app.tandemforactual.ui.generated.resources.currency_rate_row_missing
import app.tandemforactual.ui.generated.resources.currency_rates_entered_detail
import app.tandemforactual.ui.generated.resources.currency_rates_fetched_detail
import app.tandemforactual.ui.generated.resources.currency_your_server
import app.tandemforactual.ui.generated.resources.module_net_worth
import com.composables.icons.lucide.Coins
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

/**
 * Accounts kept in other currencies and the rates to report them in the budget's currency. Actual has one currency per
 * budget, so this is a reporting layer only: Actual's balances are never rewritten.
 */
@Composable
internal fun ExchangeRatesScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
    navigation: AppNavigation,
) {
    val submit = rememberSubmitOnce()
    val palette = tandemPalette
    val budgetCurrency = state.budgetCurrencyCode
    val open = liveAccounts.filter { !it.closed }
    val currencies = mobileSession.planning.accountCurrencies
    val foreign =
        open
            .mapNotNull { currencies[it.id] }
            .filter { it != budgetCurrency }
            .distinct()
            .sorted()
    var pickingId by rememberBudgetChoice(state.selectedBudgetId, "currency-account")
    val picking = open.firstOrNull { it.id == pickingId }
    var editing by rememberBudgetChoice(state.selectedBudgetId, "currency-rate")
    PageColumn(verticalSpacing = TandemSpacing.large) {
        IntroCard(stringResource(Res.string.currency_intro, budgetCurrency))
        if (foreign.isNotEmpty()) {
            ForeignCurrencySections(state, mobileSession, foreign, budgetCurrency) { editing = it }
        }
        AccountCurrenciesSection(state, open, currencies, budgetCurrency) { pickingId = it.id }
    }
    AccountCurrencyDialog(picking, budgetCurrency, currencies, onDismiss = { pickingId = null }) { account, code ->
        submit.attempt {
            val saved =
                mobileSession.finishing(state.selectedBudgetId) { budget ->
                    mobileSession.planning.saveAccountCurrency(
                        budget,
                        account.id,
                        if (code == budgetCurrency) "" else code,
                    )
                }
            if (!saved) return@attempt
            pickingId = null
            if (code != budgetCurrency &&
                rateBetween(code, budgetCurrency, mobileSession.planning.exchangeRates) == null
            ) {
                editing = code
            }
        }
    }
    val rates = mobileSession.planning.exchangeRates
    val budgetId = state.selectedBudgetId
    ExchangeRateDialog(editing, budgetCurrency, state.budgetDisplaySettings, rates, budgetId, { editing = null }) { rate, delete ->
        submit.attempt {
            if (mobileSession.finishing(
                    state.selectedBudgetId,
                ) { budget -> mobileSession.planning.replaceExchangeRateOn(budget, rate, delete) }
            ) {
                editing =
                    null
            }
        }
    }
}

/** Saves [rate] as the only one for its pair and day, or removes that day's rates when [delete]; false when nothing could be written. */
internal suspend fun PlanningController.replaceExchangeRateOn(
    budgetId: String,
    rate: ExchangeRate,
    delete: Boolean,
): Boolean {
    val replaced =
        exchangeRates
            .filter { it.asOf == rate.asOf && it.id != rate.id.takeIf { !delete } }
            .filter { (it.from == rate.from && it.to == rate.to) || (it.from == rate.to && it.to == rate.from) }
    for (old in replaced) {
        if (!deleteExchangeRate(budgetId, old)) return false
    }
    return delete || saveExchangeRate(budgetId, rate)
}

/** Net worth across currencies and the rate for each foreign currency in use. */
@Composable
private fun ForeignCurrencySections(
    state: AppState,
    mobileSession: TandemMobileSession,
    foreign: List<String>,
    budgetCurrency: String,
    onEditRate: (String) -> Unit,
) {
    val palette = tandemPalette
    val built = rememberBuiltCounting(state, mobileSession)
    val rates = mobileSession.planning.exchangeRates
    val oldestRate = built?.let { foreign.mapNotNull { code -> rateBetween(code, budgetCurrency, rates, it.today)?.asOf }.minOrNull() }
    val total = built?.todayBalances?.netWorth
    SectionCard(stringResource(Res.string.module_net_worth), netWorthDetail(oldestRate, budgetCurrency)) {
        if (total == null) {
            SkeletonRows(count = 1)
        } else {
            ListRow(
                stringResource(Res.string.currency_all_open_accounts),
                stringResource(Res.string.currency_estimates_note),
                state.maskAmount(state.formatCounted(total)),
                leading = RowLeading.Icon(Lucide.Coins),
                options = ListRowOptions(showChevron = false),
            )
        }
    }
    MissingRatesMessage(total?.missingRateCurrencies.orEmpty())
    val fetching = state.exchangeRateFetching
    val service = if (fetching.server.isBlank()) "Frankfurter" else stringResource(Res.string.currency_your_server)
    SectionCard(
        stringResource(Res.string.connections_exchange_rates_short),
        if (fetching.enabled) {
            stringResource(Res.string.currency_rates_fetched_detail, service)
        } else {
            stringResource(Res.string.currency_rates_entered_detail)
        },
    ) {
        foreign.forEachIndexed { index, code ->
            if (index > 0) DividerLine()
            val rate = rateBetween(code, budgetCurrency, mobileSession.planning.exchangeRates)
            ListRow(
                rate?.value?.let { stringResource(Res.string.currency_rate_row, code, formatRate(it), budgetCurrency) }
                    ?: stringResource(Res.string.currency_rate_row_missing, code),
                when {
                    rate == null -> stringResource(Res.string.currency_no_rate_yet)
                    rate.fetched -> stringResource(Res.string.currency_rate_as_of_fetched, formatLiveDate(rate.asOf))
                    else -> stringResource(Res.string.currency_rate_as_of, formatLiveDate(rate.asOf))
                },
                leading = RowLeading.Flag(currencyInfo(code).flagCode, Lucide.Coins),
                options =
                    ListRowOptions(
                        badge = if (rate == null) RowBadge(null, palette.warning, stringResource(Res.string.currency_needs_rate)) else null,
                    ),
                onClick = { onEditRate(code) }.takeIf { !state.readOnlyMode },
            )
        }
    }
    if (fetching.enabled) ExchangeRateFetchStatus(fetching)
}

/** How the last fetch went: when it worked, or what went wrong in plain words. */
@Composable
private fun ExchangeRateFetchStatus(fetching: ExchangeRateFetching) {
    val error = fetching.errorMessage()
    when {
        error != null -> {
            InlineMessage(error.resolve(), InlineMessageKind.WARNING)
        }

        fetching.fetchedOn.isNotEmpty() -> {
            InlineMessage(stringResource(Res.string.currency_last_fetched, formatLiveDate(fetching.fetchedOn)), InlineMessageKind.INFO)
        }

        else -> {
            InlineMessage(stringResource(Res.string.currency_fetch_next_time), InlineMessageKind.INFO)
        }
    }
}

/** Every open account with the currency it is kept in. */
@Composable
private fun AccountCurrenciesSection(
    state: AppState,
    open: List<LiveAccountSummary>,
    currencies: Map<String, String>,
    budgetCurrency: String,
    onPick: (LiveAccountSummary) -> Unit,
) {
    val palette = tandemPalette
    SectionCard(stringResource(Res.string.currency_account_currencies)) {
        open.forEachIndexed { index, account ->
            if (index > 0) DividerLine()
            val code = currencies[account.id]
            ListRow(
                account.name,
                account.balanceMinor?.let { state.maskedAccountMoney(it, code) },
                code ?: stringResource(Res.string.currency_budget_suffix, budgetCurrency),
                leading = RowLeading.Account(account.name, fallback = accountTypeIcon(account.name, account.kind)),
                options =
                    ListRowOptions(
                        dense = true,
                        trailingColor =
                            if (code ==
                                null
                            ) {
                                palette.muted
                            } else {
                                palette.text
                            },
                        subtitleIsAmount = true,
                    ),
                onClick = { onPick(account) }.takeIf { !state.readOnlyMode },
            )
        }
    }
}

@Composable
private fun netWorthDetail(
    oldestRate: String?,
    budgetCurrency: String,
): String =
    oldestRate?.let { stringResource(Res.string.currency_net_worth_approximate, budgetCurrency, formatLiveDate(it)) }
        ?: stringResource(Res.string.currency_net_worth_in, budgetCurrency)
