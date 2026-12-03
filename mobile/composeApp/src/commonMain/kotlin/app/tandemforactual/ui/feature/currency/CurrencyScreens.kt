@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.currency
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import app.tandemforactual.data.planning.ConvertedTotal
import app.tandemforactual.data.planning.ExchangeRate
import app.tandemforactual.data.planning.rateBetween
import app.tandemforactual.data.planning.rateHistory
import app.tandemforactual.ui.core.format.budgetCurrencyCode
import app.tandemforactual.ui.core.format.convertedBalance
import app.tandemforactual.ui.core.format.formatAccountMoney
import app.tandemforactual.ui.core.format.formatConverted
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.ExchangeRateFetching
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.ui.DateField
import app.tandemforactual.ui.core.ui.accountTypeIcon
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
import app.tandemforactual.ui.generated.resources.exchange_rate_as_of
import app.tandemforactual.ui.generated.resources.exchange_rate_choose_date
import app.tandemforactual.ui.generated.resources.exchange_rate_earlier
import app.tandemforactual.ui.generated.resources.exchange_rate_explainer
import app.tandemforactual.ui.generated.resources.exchange_rate_field
import app.tandemforactual.ui.generated.resources.exchange_rate_remove_confirm
import app.tandemforactual.ui.generated.resources.exchange_rate_remove_dismiss
import app.tandemforactual.ui.generated.resources.exchange_rate_remove_message
import app.tandemforactual.ui.generated.resources.exchange_rate_remove_title
import com.composables.icons.lucide.ArrowLeftRight
import com.composables.icons.lucide.Coins
import com.composables.icons.lucide.Lucide
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.round
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

internal val COMMON_CURRENCIES =
    listOf(
        "USD",
        "EUR",
        "GBP",
        "CAD",
        "AUD",
        "NZD",
        "INR",
        "JPY",
        "CHF",
        "SEK",
        "NOK",
        "DKK",
        "PLN",
        "CZK",
        "HUF",
        "BRL",
        "MXN",
        "SGD",
        "HKD",
        "CNY",
        "KRW",
        "ZAR",
        "AED",
        "ILS",
        "TRY",
    )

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
    val scope = rememberCoroutineScope()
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
        IntroCard(
            "Actual keeps each budget in one currency. Mark accounts that hold another currency and add a rate, and " +
                "Tandem shows their balances in their own currency and an approximate total in $budgetCurrency. " +
                "Actual’s balances never change.",
        )
        if (foreign.isNotEmpty()) {
            ForeignCurrencySections(state, mobileSession, open, foreign, budgetCurrency) { editing = it }
        }
        AccountCurrenciesSection(state, open, currencies, budgetCurrency) { picking = it }
    }
    AccountCurrencyDialog(picking, budgetCurrency, currencies, onDismiss = { picking = null }) { account, code ->
        picking = null
        scope.launch {
            mobileSession.planning.saveAccountCurrency(
                state.selectedBudgetId,
                account.id,
                if (code == budgetCurrency) "" else code,
            )
        }
        if (code != budgetCurrency &&
            rateBetween(code, budgetCurrency, mobileSession.planning.exchangeRates) == null
        ) {
            editing = code
        }
    }
    ExchangeRateDialog(editing, budgetCurrency, mobileSession.planning.exchangeRates, onDismiss = { editing = null }) { rate, delete ->
        editing = null
        scope.launch {
            mobileSession.planning.exchangeRates
                .filter { it.asOf == rate.asOf && it.id != rate.id.takeIf { !delete } }
                .filter { (it.from == rate.from && it.to == rate.to) || (it.from == rate.to && it.to == rate.from) }
                .forEach { mobileSession.planning.deleteExchangeRate(state.selectedBudgetId, it) }
            if (!delete) mobileSession.planning.saveExchangeRate(state.selectedBudgetId, rate)
        }
    }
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
    SectionCard("Net worth", netWorthDetail(total, budgetCurrency)) {
        ListRow(
            "All open accounts",
            "Converted values are estimates. Rates move.",
            state.formatConverted(total),
            leading = RowLeading.Icon(Lucide.Coins),
            options = ListRowOptions(showChevron = false),
        )
    }
    if (total.missingRates.isNotEmpty()) {
        InlineMessage(
            "Add a rate for ${total.missingRates.sorted().joinToString()} to include those accounts in the total.",
            InlineMessageKind.WARNING,
        )
    }
    val fetching = state.exchangeRateFetching
    val service = if (fetching.server.isBlank()) "Frankfurter" else "your server"
    SectionCard(
        "Exchange rates",
        if (fetching.enabled) "Fetched daily from $service, or entered by you" else "Entered by you, with the date you checked them",
    ) {
        foreign.forEachIndexed { index, code ->
            if (index > 0) DividerLine()
            val rate = rateBetween(code, budgetCurrency, mobileSession.planning.exchangeRates)
            ListRow(
                "1 $code = ${rate?.let { "${formatRate(it.value!!)} $budgetCurrency" } ?: "?"}",
                rate?.let { "As of ${formatLiveDate(it.asOf)}${if (it.fetched) " · Fetched" else ""}" } ?: "No rate yet · Tap to add one",
                leading = RowLeading.Icon(Lucide.ArrowLeftRight),
                options =
                    ListRowOptions(
                        badge = if (rate == null) RowBadge(null, palette.warning, "Needs a rate") else null,
                    ),
                onClick = { onEditRate(code) },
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
        error != null -> InlineMessage(error.resolve(), InlineMessageKind.WARNING)
        fetching.fetchedOn.isNotEmpty() -> InlineMessage("Last fetched ${formatLiveDate(fetching.fetchedOn)}.", InlineMessageKind.INFO)
        else -> InlineMessage("Tandem fetches rates the next time this budget opens or syncs.", InlineMessageKind.INFO)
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
    SectionCard("Account currencies", "Tap an account to change its currency") {
        open.forEachIndexed { index, account ->
            if (index > 0) DividerLine()
            val code = currencies[account.id]
            ListRow(
                account.name,
                account.balanceMinor?.let { state.formatAccountMoney(it, code) },
                code ?: "$budgetCurrency · Budget",
                leading = RowLeading.Account(account.name, fallback = accountTypeIcon(account.name, account.kind)),
                options = ListRowOptions(dense = true, trailingColor = if (code == null) palette.muted else palette.text),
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
    var error by remember(currency) { mutableStateOf<String?>(null) }
    TandemChoiceDialog(visible = currency != null, onDismissRequest = onDismiss) {
        SheetCard(
            header = {
                TandemModalHeader("$currency to $budgetCurrency", onClose = onDismiss, leadingIcon = Lucide.ArrowLeftRight)
            },
            actions = {
                TandemActionButton("Save rate", TandemActionButtonTone.PRIMARY, Modifier.fillMaxWidth()) {
                    val typed = typedRate(rate)
                    val parsed = typed?.toDoubleOrNull()?.takeIf { it > 0 && it.isFinite() }
                    error =
                        when {
                            parsed == null -> "Enter a rate above zero, like 1.08."
                            !Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(date.trim()) -> "Use a date like 2026-11-21."
                            else -> null
                        }
                    if (error == null && typed != null && currency != null) {
                        onSave(ExchangeRate(currency, budgetCurrency, typed, date.trim()), false)
                    }
                }
                if (existing != null && currency != null) {
                    ConfirmedDestructiveButton(
                        "Remove rate",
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
            if (history.size > 1) {
                Text(
                    stringResource(Res.string.exchange_rate_earlier) + "\n" +
                        history.dropLast(1).takeLast(5).asReversed().joinToString("\n") {
                            "${formatRate(it.value!!)} $budgetCurrency · ${formatLiveDate(it.asOf)}"
                        },
                    color = tandemPalette.muted,
                    fontSize = TandemTypography.compactBody,
                )
            }
            error?.let { InlineMessage(it, InlineMessageKind.ERROR) }
        }
    }
}

private fun netWorthDetail(
    total: ConvertedTotal,
    budgetCurrency: String,
): String = total.oldestRateDate?.let { "Approximate, in $budgetCurrency with rates from ${formatLiveDate(it)}" } ?: "In $budgetCurrency"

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
