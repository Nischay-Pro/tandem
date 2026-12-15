package app.tandemforactual.data.counting

import app.tandemforactual.data.planning.ExchangeRate
import app.tandemforactual.data.planning.convertMinor
import app.tandemforactual.data.planning.rateBetween

/**
 * A total in the budget's currency. Amounts with no usable rate are never dropped or counted one-for-one: they stay in
 * [unconverted], by currency, so the total can say it's incomplete.
 */
data class CountedMoney(
    val totalMinor: Long,
    val unconverted: Map<String, Long>,
    val approximate: Boolean,
) {
    val complete: Boolean get() = unconverted.isEmpty()
}

/** The one way counting turns an amount into [budgetCurrency], at the rate on or before the amount's date. */
class CountingCurrency(
    private val budgetCurrency: String,
    private val rates: List<ExchangeRate>,
) {
    /** [amountMinor] in [currency] (null for the budget's own) in the budget's currency, or null when there's no rate. */
    fun convert(
        amountMinor: Long,
        currency: String?,
        onOrBefore: String,
    ): Long? =
        when (currency) {
            null, budgetCurrency -> amountMinor
            else -> rateBetween(currency, budgetCurrency, rates, onOrBefore)?.let { convertMinor(amountMinor, it) }
        }

    internal fun needsRate(currency: String?): Boolean = currency != null && currency != budgetCurrency

    /** Adds up (amount, currency) pairs dated [onOrBefore]. */
    fun total(
        amounts: List<Pair<Long, String?>>,
        onOrBefore: String,
    ): CountedMoney {
        val tally = MoneyTally(this)
        amounts.forEach { (amount, currency) -> tally.add(amount, currency, onOrBefore) }
        return tally.money()
    }
}

internal class MoneyTally(
    private val currency: CountingCurrency,
) {
    private var total = 0L
    var approximate = false
        private set
    val unconverted = LinkedHashMap<String, Long>()

    /** Adds [amountMinor] and returns it converted, or null when it went to [unconverted] instead. */
    fun add(
        amountMinor: Long,
        from: String?,
        onOrBefore: String,
    ): Long? {
        val converted = currency.convert(amountMinor, from, onOrBefore)
        if (converted == null) {
            val key = from.orEmpty()
            unconverted[key] = (unconverted[key] ?: 0L) + amountMinor
        } else {
            total += converted
            approximate = approximate || currency.needsRate(from)
        }
        return converted
    }

    fun money(): CountedMoney = CountedMoney(total, unconverted.toMap(), approximate)
}
