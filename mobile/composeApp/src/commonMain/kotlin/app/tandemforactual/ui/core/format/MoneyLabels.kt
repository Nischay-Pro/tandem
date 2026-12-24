package app.tandemforactual.ui.core.format

import androidx.compose.runtime.Composable
import app.tandemforactual.data.actual.forCurrency
import app.tandemforactual.data.counting.CountedMoney
import app.tandemforactual.data.planning.ConvertedTotal
import app.tandemforactual.data.planning.convertMinor
import app.tandemforactual.data.planning.rateBetween
import app.tandemforactual.ui.core.BASIS_POINTS_PER_PERCENT
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.bringsMoneyIn
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.state.formatSignedCurrency
import app.tandemforactual.ui.core.state.maskAmount
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.amount_range
import app.tandemforactual.ui.generated.resources.schedules_amount_varies
import org.jetbrains.compose.resources.stringResource

/** The currency the budget itself is kept in; the phone's when the budget names none, as Actual's "None" does. */
internal val AppState.budgetCurrencyCode: String get() = budgetDisplaySettings?.currencyCode?.ifEmpty { null } ?: platformCurrencyCode()

/** An amount in the account's own currency when it has one, else in the budget's currency. */
internal fun AppState.formatAccountMoney(
    minorUnits: Long,
    currency: String?,
): String =
    if (currency == null || currency == budgetCurrencyCode) {
        formatCurrency(minorUnits)
    } else {
        formatCurrency(minorUnits, budgetDisplaySettings.forCurrency(currency))
    }

internal fun AppState.maskedAccountMoney(
    minorUnits: Long,
    currency: String?,
): String = maskAmount(formatAccountMoney(minorUnits, currency))

/** A converted total, marked with ≈ whenever an exchange rate was used. */
internal fun AppState.formatConverted(total: ConvertedTotal): String =
    if (total.approximate) "≈ ${formatCurrency(total.totalMinor)}" else formatCurrency(total.totalMinor)

/** A counted total, marked with ≈ whenever an exchange rate was used. */
internal fun AppState.formatCounted(total: CountedMoney): String =
    if (total.approximate) "≈ ${formatCurrency(total.totalMinor)}" else formatCurrency(total.totalMinor)

/** The currencies left out of this total for want of a rate, in order. */
internal val CountedMoney.missingRateCurrencies: List<String> get() = unconverted.keys.sorted()

/** The total of these accounts in the budget's currency, using the rates the person entered. */
internal fun TandemMobileSession.convertedBalance(
    state: AppState,
    accounts: List<Pair<String, Long?>>,
): ConvertedTotal = budgetCurrencyConverter(state).total(accounts)

/** "≈ $1,234 in USD" for an account in another currency, or null when it's in the budget's currency or has no rate. */
internal fun TandemMobileSession.approximateInBudgetCurrency(
    state: AppState,
    accountId: String,
    balanceMinor: Long?,
): String? {
    val currency = planning.accountCurrencies[accountId]?.takeIf { it != state.budgetCurrencyCode } ?: return null
    val rate = rateBetween(currency, state.budgetCurrencyCode, planning.exchangeRates) ?: return null
    val converted = convertMinor(balanceMinor ?: 0L, rate) ?: return null
    return "≈ ${state.maskedCurrency(converted)} in ${state.budgetCurrencyCode}"
}

@Composable
internal fun LiveScheduleSummary.amountLabel(
    state: AppState,
    hidden: Boolean = true,
): String =
    when {
        amountMinor != null -> state.maskedScheduledAmount(amountMinor, bringsMoneyIn(), hidden)
        amountRangeMinor != null && !hidden -> state.formatCurrencyRange(amountRangeMinor, bringsMoneyIn())
        amountRangeMinor != null -> state.maskAmount(state.formatCurrencyRange(amountRangeMinor, bringsMoneyIn()))
        else -> stringResource(Res.string.schedules_amount_varies)
    }

/** A scheduled amount, with a + only when it is [incoming], so a range spanning zero never reads as income. */
internal fun AppState.maskedScheduledAmount(
    minorUnits: Long,
    incoming: Boolean,
    hidden: Boolean = true,
): String {
    val amount = if (incoming) formatSignedCurrency(minorUnits) else formatCurrency(minorUnits)
    return if (hidden) maskAmount(amount) else amount
}

/** Both ends with their own sign, in the order Actual keeps and shows them. */
@Composable
private fun AppState.formatCurrencyRange(
    range: Pair<Long, Long>,
    incoming: Boolean,
): String {
    val format: (Long) -> String = { if (incoming) formatSignedCurrency(it) else formatCurrency(it) }
    return stringResource(Res.string.amount_range, format(range.first), format(range.second))
}

/** Each pair of [lows] and [highs] in words, for reading out a chart's band point by point. */
@Composable
internal fun amountRangeLabels(
    state: AppState,
    lows: List<Long>,
    highs: List<Long>,
): List<String> =
    lows.zip(highs) { low, high ->
        stringResource(Res.string.amount_range, state.maskedCurrency(low), state.maskedCurrency(high))
    }

/** A whole percentage from basis points, such as 1,250 as “13%”. */
internal fun wholePercent(basisPoints: Int): String =
    platformFormatWholePercentage((kotlin.math.abs(basisPoints.toLong()) + HALF_PERCENT_IN_BASIS_POINTS) / BASIS_POINTS_PER_PERCENT)

private const val HALF_PERCENT_IN_BASIS_POINTS = BASIS_POINTS_PER_PERCENT / 2
