package app.tandemforactual.data.store

import kotlin.math.abs

/**
 * Actual's two ways to tax a plan: a flat rate on each pot's withdrawals and each income, or progressive bands over the
 * year's taxable income, with the bands' thresholds rising with each run's inflation.
 */
internal class MonteCarloTaxes(
    val model: MonteCarloTaxModel,
    bands: List<MonteCarloTaxBand>,
    pots: List<MonteCarloPot>,
) {
    private val sorted =
        bands
            .map { MonteCarloTaxBand(clamp(it.from, 0.0, MONTE_CARLO_MAX_AMOUNT), clamp(it.rate, 0.0, MAX_TAX_BAND_RATE)) }
            .sortedBy { it.from }
            .let { if (it.isEmpty() || it.first().from > 0.0) listOf(MonteCarloTaxBand(0.0, 0.0)) + it else it }
    private val hasBandTax = sorted.any { it.rate > 0.0 }
    private val potRates = pots.map { clamp(it.withdrawalTaxRate, 0.0, MAX_WITHDRAWAL_TAX_RATE) }.toDoubleArray()
    private val potFractions = pots.map { clamp(it.taxableFraction, 0.0, 1.0) }.toDoubleArray()

    /** Whether the pots' withdrawals can owe any tax. */
    val potsTaxed = anyTax(potRates, potFractions)

    /** The least share of a gross withdrawal that's left after tax, at the highest rate that could apply. */
    val minNetFactor =
        1 - maxOf(0.0, (if (model == MonteCarloTaxModel.BANDS) sorted.map { it.rate } else potRates.toList()).maxOrNull() ?: 0.0)

    /** Whether flows with these flat [rates] or taxable [fractions] can owe tax under this model. */
    fun anyTax(
        rates: DoubleArray,
        fractions: DoubleArray,
    ): Boolean = if (model == MonteCarloTaxModel.BANDS) hasBandTax && fractions.any { it > 0.0 } else rates.any { it > 0.0 }

    /** The bands' tax on a year's taxable income in today's money. */
    fun bandTax(taxableIncome: Double): Double {
        var tax = 0.0
        for (index in sorted.indices) {
            val band = sorted[index]
            if (taxableIncome <= band.from) break
            val upper = sorted.getOrNull(index + 1)?.from ?: Double.POSITIVE_INFINITY
            tax += band.rate * (minOf(taxableIncome, upper) - band.from)
        }
        return tax
    }

    /** The bands' tax on [slice] taken on top of [base], both at this year's prices, with the thresholds risen to match. */
    fun onSlice(
        slice: Double,
        base: Double,
        cumulativeInflation: Double,
    ): Double {
        val baseToday = base / cumulativeInflation
        return (bandTax(baseToday + slice / cumulativeInflation) - bandTax(baseToday)) * cumulativeInflation
    }

    /** The tax on each pot's take in [takes], above [base] taxable income already in the bands this year. */
    fun onTakes(
        takes: DoubleArray,
        cumulativeInflation: Double,
        base: Double,
    ): Double {
        if (!potsTaxed) return 0.0
        if (model == MonteCarloTaxModel.FLAT) {
            var tax = 0.0
            for (index in takes.indices) tax += takes[index] * potRates[index]
            return tax
        }
        var taxable = 0.0
        for (index in takes.indices) taxable += takes[index] * potFractions[index]
        return onSlice(taxable, base, cumulativeInflation)
    }
}

/** The gross that leaves [net] after [taxForGross], found as Actual finds it: by repeating `gross = net + tax(gross)`. */
internal fun solveGross(
    net: Double,
    taxForGross: (Double) -> Double,
): Double {
    var gross = net
    repeat(MAX_GROSS_STEPS) {
        val next = net + taxForGross(gross)
        if (abs(next - gross) <= GROSS_TOLERANCE * maxOf(1.0, next)) return next
        gross = next
    }
    return gross
}

/** The highest flat tax rate Actual accepts on a withdrawal or an income. */
internal const val MAX_WITHDRAWAL_TAX_RATE = 0.75

private const val MAX_TAX_BAND_RATE = 0.99
private const val MAX_GROSS_STEPS = 40
private const val GROSS_TOLERANCE = 1e-7
