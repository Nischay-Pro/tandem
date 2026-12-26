package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.ActualAmounts

/**
 * A total in the budget's currency built from balances in several currencies. It's a reporting view only: Actual's own
 * balances are never changed. [approximate] is true whenever any balance went through an exchange rate.
 */
data class ConvertedTotal(
    val totalMinor: Long,
    val approximate: Boolean,
    /** Currencies with no usable rate; their balances are left out of [totalMinor]. */
    val missingRates: Set<String>,
    /** The oldest rate date used, so the person can tell how current the total is. */
    val oldestRateDate: String?,
)

/**
 * The rate that turns one [from] into [to], from rates entered either way round. With [onOrBefore], it's the latest
 * entry dated on or before that day, or the earliest entry when none is that old; without it, the newest entry.
 */
fun rateBetween(
    from: String,
    to: String,
    rates: List<ExchangeRate>,
    onOrBefore: String? = null,
): ExchangeRate? {
    if (from == to) return null
    val history = rateHistory(from, to, rates)
    return history.lastOrNull { onOrBefore == null || it.asOf <= onOrBefore } ?: history.firstOrNull()
}

/** Every usable entry for one pair as a [from] to [to] rate, oldest first; a direct entry wins over an inverse one on the same day. */
fun rateHistory(
    from: String,
    to: String,
    rates: List<ExchangeRate>,
): List<ExchangeRate> {
    val direct = rates.filter { it.from == from && it.to == to && it.value != null }
    val inverse =
        rates
            .filter { it.from == to && it.to == from }
            .mapNotNull { entry ->
                val inverted = invertExchangeRate(entry.rate) ?: return@mapNotNull null
                ExchangeRate(from, to, inverted, entry.asOf, source = entry.source).takeIf { it.value != null }
            }
    return (inverse.map { it to 0 } + direct.map { it to 1 })
        .sortedWith(compareBy({ it.first.asOf }, { it.second }))
        .map { it.first }
}

/** [amountMinor] at [rate] using exact string-decimal math (half away from zero), or null on invalid rate or overflow. */
fun convertMinor(
    amountMinor: Long,
    rate: ExchangeRate,
): Long? = convertAtRate(amountMinor, ActualAmounts.DECIMALS, rate.rate, ActualAmounts.DECIMALS)

/** Adds up balances given as (amount, currency or null for the budget's own currency) in [budgetCurrency]. */
fun convertedTotal(
    balances: List<Pair<Long, String?>>,
    budgetCurrency: String,
    rates: List<ExchangeRate>,
    onOrBefore: String? = null,
): ConvertedTotal {
    var total = 0L
    var approximate = false
    val missing = mutableSetOf<String>()
    val dates = mutableListOf<String>()
    for ((amount, currency) in balances) {
        if (currency == null || currency == budgetCurrency) {
            total += amount
        } else {
            val rate = rateBetween(currency, budgetCurrency, rates, onOrBefore)
            val converted = rate?.let { convertMinor(amount, it) }
            if (rate == null || converted == null) {
                missing += currency
            } else {
                total += converted
                approximate = true
                dates += rate.asOf
            }
        }
    }
    return ConvertedTotal(total, approximate, missing, dates.minOrNull())
}

/** Account movements turned into one currency; [missingRates] names the currencies whose accounts were left out. */
data class ConvertedMovements(
    val movements: Map<String, List<AccountMovement>>,
    val missingRates: Set<String>,
)

/**
 * [movements] by account in [currency], each at the rate on or before its date (or the earliest rate for older ones). Only
 * accounts with a currency set in [accountCurrencies] are converted; the rest are taken as already in [currency]. An account
 * whose currency has no usable rate is left out rather than counted one-for-one.
 */
fun movementsIn(
    currency: String,
    movements: Map<String, List<AccountMovement>>,
    accountCurrencies: Map<String, String>,
    rates: List<ExchangeRate>,
): ConvertedMovements {
    val missing = mutableSetOf<String>()
    val converted =
        movements.mapNotNull { (accountId, list) ->
            val from = accountCurrencies[accountId]
            if (from == null || from == currency) return@mapNotNull accountId to list
            val history = rateHistory(from, currency, rates)
            if (history.isEmpty()) {
                missing += from
                return@mapNotNull null
            }
            val rows = mutableListOf<AccountMovement>()
            for (movement in list) {
                val chosen = history.lastOrNull { it.asOf <= movement.date } ?: history.first()
                val amount = convertMinor(movement.amountMinor, chosen)
                if (amount == null) {
                    missing += from
                    return@mapNotNull null
                }
                rows += movement.copy(amountMinor = amount)
            }
            accountId to rows
        }
    return ConvertedMovements(converted.toMap(), missing)
}
