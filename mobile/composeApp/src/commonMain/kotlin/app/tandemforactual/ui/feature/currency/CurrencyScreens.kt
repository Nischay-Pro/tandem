@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.currency
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import app.tandemforactual.data.planning.ConvertedTotal
import app.tandemforactual.data.planning.ExchangeRate
import app.tandemforactual.data.planning.currencyInfo
import app.tandemforactual.data.planning.rateBetween
import app.tandemforactual.data.planning.rateHistory
import app.tandemforactual.ui.core.format.budgetCurrencyCode
import app.tandemforactual.ui.core.format.convertedBalance
import app.tandemforactual.ui.core.format.flagCode
import app.tandemforactual.ui.core.format.formatConverted
import app.tandemforactual.ui.core.format.maskedAccountMoney
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.ExchangeRateFetching
import app.tandemforactual.ui.core.session.planning.PlanningController
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.maskAmount
import app.tandemforactual.ui.core.ui.DateField
import app.tandemforactual.ui.core.ui.accountTypeIcon
import app.tandemforactual.ui.core.ui.rememberSubmitOnce
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.cards.IntroCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowBadge
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.sheets.ConfirmedDestructiveButton
import app.tandemforactual.ui.design.sheets.DestructiveConfirmation
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.connections_exchange_rates_short
import app.tandemforactual.ui.generated.resources.currency_account_currencies
import app.tandemforactual.ui.generated.resources.currency_all_open_accounts
import app.tandemforactual.ui.generated.resources.currency_budget_suffix
import app.tandemforactual.ui.generated.resources.currency_date_invalid
import app.tandemforactual.ui.generated.resources.currency_estimates_note
import app.tandemforactual.ui.generated.resources.currency_fetch_next_time
import app.tandemforactual.ui.generated.resources.currency_intro
import app.tandemforactual.ui.generated.resources.currency_last_fetched
import app.tandemforactual.ui.generated.resources.currency_missing_rates
import app.tandemforactual.ui.generated.resources.currency_needs_rate
import app.tandemforactual.ui.generated.resources.currency_net_worth_approximate
import app.tandemforactual.ui.generated.resources.currency_net_worth_in
import app.tandemforactual.ui.generated.resources.currency_no_rate_yet
import app.tandemforactual.ui.generated.resources.currency_rate_as_of
import app.tandemforactual.ui.generated.resources.currency_rate_as_of_fetched
import app.tandemforactual.ui.generated.resources.currency_rate_invalid
import app.tandemforactual.ui.generated.resources.currency_rate_row
import app.tandemforactual.ui.generated.resources.currency_rate_row_missing
import app.tandemforactual.ui.generated.resources.currency_rate_title
import app.tandemforactual.ui.generated.resources.currency_rates_entered_detail
import app.tandemforactual.ui.generated.resources.currency_rates_fetched_detail
import app.tandemforactual.ui.generated.resources.currency_save_rate
import app.tandemforactual.ui.generated.resources.currency_your_server
import app.tandemforactual.ui.generated.resources.exchange_rate_as_of
import app.tandemforactual.ui.generated.resources.exchange_rate_choose_date
import app.tandemforactual.ui.generated.resources.exchange_rate_earlier
import app.tandemforactual.ui.generated.resources.exchange_rate_earlier_row
import app.tandemforactual.ui.generated.resources.exchange_rate_explainer
import app.tandemforactual.ui.generated.resources.exchange_rate_field
import app.tandemforactual.ui.generated.resources.exchange_rate_remove_confirm
import app.tandemforactual.ui.generated.resources.exchange_rate_remove_dismiss
import app.tandemforactual.ui.generated.resources.exchange_rate_remove_message
import app.tandemforactual.ui.generated.resources.exchange_rate_remove_title
import app.tandemforactual.ui.generated.resources.module_net_worth
import com.composables.icons.lucide.ArrowLeftRight
import com.composables.icons.lucide.Coins
import com.composables.icons.lucide.Lucide
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.round
import org.jetbrains.compose.resources.StringResource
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
    var picking by remember { mutableStateOf<LiveAccountSummary?>(null) }
    var editing by remember { mutableStateOf<String?>(null) }
    PageColumn(verticalSpacing = TandemSpacing.large) {
        IntroCard(stringResource(Res.string.currency_intro, budgetCurrency))
        if (foreign.isNotEmpty()) {
            ForeignCurrencySections(state, mobileSession, open, foreign, budgetCurrency) { editing = it }
        }
        AccountCurrenciesSection(state, open, currencies, budgetCurrency) { picking = it }
    }
    AccountCurrencyDialog(picking, budgetCurrency, currencies, onDismiss = { picking = null }) { account, code ->
        submit.attempt {
            val saved =
                mobileSession.planning.saveAccountCurrency(
                    state.selectedBudgetId,
                    account.id,
                    if (code == budgetCurrency) "" else code,
                )
            if (!saved) return@attempt
            picking = null
            if (code != budgetCurrency &&
                rateBetween(code, budgetCurrency, mobileSession.planning.exchangeRates) == null
            ) {
                editing = code
            }
        }
    }
    ExchangeRateDialog(editing, budgetCurrency, mobileSession.planning.exchangeRates, onDismiss = { editing = null }) { rate, delete ->
        submit.attempt {
            if (mobileSession.planning.replaceExchangeRateOn(state.selectedBudgetId, rate, delete)) editing = null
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
    open: List<LiveAccountSummary>,
    foreign: List<String>,
    budgetCurrency: String,
    onEditRate: (String) -> Unit,
) {
    val palette = tandemPalette
    val total = mobileSession.convertedBalance(state, open.map { it.id to it.balanceMinor })
    SectionCard(stringResource(Res.string.module_net_worth), netWorthDetail(total, budgetCurrency)) {
        ListRow(
            stringResource(Res.string.currency_all_open_accounts),
            stringResource(Res.string.currency_estimates_note),
            state.maskAmount(state.formatConverted(total)),
            leading = RowLeading.Icon(Lucide.Coins),
            options = ListRowOptions(showChevron = false),
        )
    }
    if (total.missingRates.isNotEmpty()) {
        InlineMessage(
            stringResource(Res.string.currency_missing_rates, total.missingRates.sorted().joinToString()),
            InlineMessageKind.WARNING,
        )
    }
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
private fun ExchangeRateDialog(
    currency: String?,
    budgetCurrency: String,
    rates: List<ExchangeRate>,
    onDismiss: () -> Unit,
    onSave: (ExchangeRate, Boolean) -> Unit,
) {
    val history = currency?.let { rateHistory(it, budgetCurrency, rates) }.orEmpty()
    val existing = history.lastOrNull()
    var rate by remember(currency) { mutableStateOf(existing?.value?.let(::editableRate).orEmpty()) }
    var date by remember(currency) { mutableStateOf(platformTodayIsoDate()) }
    var error by remember(currency) { mutableStateOf<StringResource?>(null) }
    TandemChoiceDialog(visible = currency != null, onDismissRequest = onDismiss) {
        SheetCard(
            header = {
                TandemModalHeader(
                    stringResource(Res.string.currency_rate_title, currency.orEmpty(), budgetCurrency),
                    onClose = onDismiss,
                    leadingIcon = Lucide.ArrowLeftRight,
                )
            },
            actions = {
                TandemActionButton(stringResource(Res.string.currency_save_rate), TandemActionButtonTone.PRIMARY, Modifier.fillMaxWidth()) {
                    val typed = typedRate(rate)
                    val parsed = typed?.toDoubleOrNull()?.takeIf { it > 0 && it.isFinite() }
                    error =
                        when {
                            parsed == null -> Res.string.currency_rate_invalid
                            !Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(date.trim()) -> Res.string.currency_date_invalid
                            else -> null
                        }
                    if (error == null && typed != null && currency != null) {
                        onSave(ExchangeRate(currency, budgetCurrency, typed, date.trim()), false)
                    }
                }
                if (existing != null && currency != null) {
                    ConfirmedDestructiveButton(
                        stringResource(Res.string.exchange_rate_remove_confirm),
                        DestructiveConfirmation(
                            stringResource(Res.string.exchange_rate_remove_title),
                            stringResource(Res.string.exchange_rate_remove_message, currency, formatLiveDate(existing.asOf)),
                            stringResource(Res.string.exchange_rate_remove_confirm),
                            stringResource(Res.string.exchange_rate_remove_dismiss),
                        ),
                        Modifier.fillMaxWidth(),
                    ) { onSave(existing, true) }
                }
            },
        ) {
            Text(
                stringResource(Res.string.exchange_rate_explainer, budgetCurrency, currency.orEmpty()),
                color = tandemPalette.muted,
                fontSize = TandemTypography.compactBody,
            )
            TextFieldCard(
                stringResource(Res.string.exchange_rate_field, currency.orEmpty(), budgetCurrency),
                rate,
                { rate = it.take(14) },
                TextFieldOptions(placeholder = "1.08", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)),
            )
            DateField(
                stringResource(Res.string.exchange_rate_as_of),
                date.ifBlank { null },
                stringResource(Res.string.exchange_rate_choose_date),
            ) { date = it.orEmpty() }
            if (history.size > 1) EarlierRates(history, budgetCurrency)
            error?.let { InlineMessage(stringResource(it), InlineMessageKind.ERROR) }
        }
    }
}

@Composable
private fun EarlierRates(
    history: List<ExchangeRate>,
    budgetCurrency: String,
) {
    val rows =
        history.dropLast(1).takeLast(5).asReversed().mapNotNull { rate ->
            rate.value?.let {
                stringResource(
                    Res.string.exchange_rate_earlier_row,
                    formatRate(it),
                    budgetCurrency,
                    formatLiveDate(rate.asOf),
                )
            }
        }
    Text(
        (listOf(stringResource(Res.string.exchange_rate_earlier)) + rows).joinToString("\n"),
        color = tandemPalette.muted,
        fontSize = TandemTypography.compactBody,
    )
}

@Composable
private fun netWorthDetail(
    total: ConvertedTotal,
    budgetCurrency: String,
): String =
    total.oldestRateDate?.let { stringResource(Res.string.currency_net_worth_approximate, budgetCurrency, formatLiveDate(it)) }
        ?: stringResource(Res.string.currency_net_worth_in, budgetCurrency)

/** A rate as plain digits: at least six decimals and six significant digits, without trailing zeros. */
internal fun formatRate(value: Double): String = plainRate(value, significantDigits = 6)

/** A stored rate for editing, precise enough that saving it again keeps its value. */
internal fun editableRate(value: Double): String = plainRate(value, significantDigits = 12)

/** The typed rate as plain digits with a dot, or null when it isn't a plain decimal number. */
internal fun typedRate(text: String): String? =
    text
        .trim()
        .replace(',', '.')
        .takeIf { Regex("^(\\d+\\.?\\d*|\\.\\d+)$").matches(it) }
        ?.removeSuffix(".")

private fun plainRate(
    value: Double,
    significantDigits: Int,
): String {
    val exponent = floor(log10(value)).toInt()
    val decimals = maxOf(6, significantDigits - 1 - exponent).coerceAtMost(17 - exponent).coerceAtLeast(0)
    val digits =
        round(value * 10.0.pow(decimals))
            .toLong()
            .toString()
            .padStart(decimals + 1, '0')
    val fraction = digits.takeLast(decimals).trimEnd('0')
    val whole = digits.dropLast(decimals)
    return if (fraction.isEmpty()) whole else "$whole.$fraction"
}
