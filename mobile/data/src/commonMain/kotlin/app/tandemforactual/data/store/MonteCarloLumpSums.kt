package app.tandemforactual.data.store

/**
 * The plan's one-off withdrawals, taken each year before its spending as Actual takes them: in the card's order, grossed
 * up for each one's own tax, out of its chosen pot first when that pot can be drawn on and then by the withdrawal order.
 * One the open pots can't fund takes what's there and fails the year.
 */
internal class MonteCarloLumpSums(
    lumpSums: List<MonteCarloLumpSum>,
    meta: MonteCarloCardMeta,
    private val taxes: MonteCarloTaxes,
    private val pots: MonteCarloPots,
    horizonYears: Int,
    private val noiseIgnored: Boolean,
) {
    private val sourcePots = lumpSums.map { lumpSum -> lumpSum.sourcePotId?.let { id -> meta.pots.indexOfFirst { it.id == id } } ?: -1 }
    private val rates = lumpSums.map { clamp(it.taxRate, 0.0, MAX_WITHDRAWAL_TAX_RATE) }.toDoubleArray()
    private val fractions = lumpSums.map { clamp(it.taxableFraction, 0.0, 1.0) }.toDoubleArray()
    private val taxed = taxes.anyTax(rates, fractions)
    private val schedule =
        MonteCarloSchedule(
            lumpSums.map { jsRound(it.age).toDouble().let { age -> MonteCarloScheduled(age, age, it.amount, it.adjustsWithInflation) } },
            meta.currentAge,
            horizonYears,
        )
    private val due = BooleanArray(horizonYears + 1) { schedule.any(it) }

    /** What the open pots still held after the last year's one-offs. */
    var accessibleAfter = 0.0
        private set

    /** The taxable part of the last year's one-offs, which sits in the tax bands below the spending. */
    var taxableSlice = 0.0
        private set

    /** Whether the open pots couldn't fund the last year's one-offs. */
    var shortfall = false
        private set

    /** Takes [year]'s one-offs out of the [accessible] money, above [taxableBase] income already in the bands. */
    fun take(
        year: Int,
        cumulativeInflation: Double,
        taxableBase: Double,
        accessible: Double,
    ) {
        accessibleAfter = accessible
        taxableSlice = 0.0
        shortfall = false
        if (!due[year]) return
        for (index in rates.indices) {
            val net = schedule.amount(year, index, cumulativeInflation)
            if (net <= 0.0) continue
            val base = taxableBase + taxableSlice
            var gross = grossUp(net, index, cumulativeInflation, base)
            if (gross > accessibleAfter) {
                // Short by rounding noise is not short.
                if (!isNoAmount(gross - accessibleAfter, gross, noiseIgnored)) shortfall = true
                gross = accessibleAfter
            }
            allocate(gross, year, sourcePots[index])
            accessibleAfter -= gross
            if (taxes.model == MonteCarloTaxModel.BANDS) taxableSlice += gross * fractions[index]
        }
    }

    private fun tax(
        gross: Double,
        index: Int,
        cumulativeInflation: Double,
        base: Double,
    ): Double =
        when {
            !taxed -> 0.0
            taxes.model == MonteCarloTaxModel.FLAT -> gross * rates[index]
            fractions[index] <= 0.0 -> 0.0
            else -> taxes.onSlice(gross * fractions[index], base, cumulativeInflation)
        }

    private fun grossUp(
        net: Double,
        index: Int,
        cumulativeInflation: Double,
        base: Double,
    ): Double =
        when {
            !taxed -> net
            taxes.model == MonteCarloTaxModel.FLAT -> net / (1 - rates[index])
            else -> solveGross(net) { tax(it, index, cumulativeInflation, base) }
        }

    private fun allocate(
        gross: Double,
        year: Int,
        source: Int,
    ) {
        var remaining = gross
        var remainingAccessible = accessibleAfter
        if (source != -1 && pots.canDrain(source, year)) {
            val take = minOf(pots.balances[source], remaining)
            pots.balances[source] -= take
            remaining -= take
            remainingAccessible -= take
        }
        if (remaining > 0.0 && remainingAccessible > 0.0) {
            pots.split(remaining, year, remainingAccessible)
            for (index in pots.balances.indices) pots.balances[index] -= pots.takes[index]
        }
    }
}
