package app.tandemforactual.data.store

/** A yearly amount in today's money paid between two ages, by age inclusive, rising with inflation when [adjusts]. */
internal class MonteCarloScheduled(
    val fromAge: Double?,
    val toAge: Double?,
    val amount: Double,
    val adjusts: Boolean,
)

/**
 * Each year's scheduled amounts, split into a flat and an inflation-adjusted part, so a year's amount is
 * `flat + adjusted × cumulative inflation` as Actual works it out. Year 0 is the start and holds nothing.
 */
internal class MonteCarloSchedule(
    items: List<MonteCarloScheduled>,
    currentAge: Double,
    horizonYears: Int,
) {
    private val flat = Array(horizonYears + 1) { DoubleArray(items.size) }
    private val adjusted = Array(horizonYears + 1) { DoubleArray(items.size) }

    init {
        items.forEachIndexed { index, item ->
            val amount = clamp(item.amount, 0.0, MONTE_CARLO_MAX_AMOUNT)
            for (year in 1..horizonYears) {
                val age = currentAge + year - 1
                val started = item.fromAge == null || age >= item.fromAge
                val ended = item.toAge != null && age > item.toAge
                val target = if (item.adjusts) adjusted else flat
                if (started && !ended) target[year][index] = amount
            }
        }
    }

    /** Item [index]'s amount in [year] at that year's [cumulativeInflation]. */
    fun amount(
        year: Int,
        index: Int,
        cumulativeInflation: Double,
    ): Double = flat[year][index] + adjusted[year][index] * cumulativeInflation

    /** Whether any item pays anything in [year]. */
    fun any(year: Int): Boolean = flat[year].any { it > 0.0 } || adjusted[year].any { it > 0.0 }
}

/**
 * A year's income and contributions settled as Actual settles them: each stream's gross, before-tax contributions out of
 * it, the stream's tax, after-tax contributions out of what's left, and the rest spendable. Contributions into a pot or
 * out of a stream the plan no longer has pay nothing.
 */
internal class MonteCarloYearFlows(
    meta: MonteCarloCardMeta,
    pots: List<MonteCarloPot>,
    private val taxes: MonteCarloTaxes,
    horizonYears: Int,
) {
    private val streams = meta.incomeStreams
    private val incomeRates = streams.map { clamp(it.taxRate, 0.0, MAX_WITHDRAWAL_TAX_RATE) }.toDoubleArray()
    private val incomeFractions = streams.map { clamp(it.taxableFraction, 0.0, 1.0) }.toDoubleArray()
    private val incomeTaxed = taxes.anyTax(incomeRates, incomeFractions)
    private val income =
        MonteCarloSchedule(
            streams.map {
                MonteCarloScheduled(it.fromAge, it.toAge, it.annualAmount, it.adjustsWithInflation)
            },
            meta.currentAge,
            horizonYears,
        )

    /** The pot each contribution pays into. */
    val contributionPots = meta.contributions.map { contribution -> pots.indexOfFirst { it.id == contribution.potId } }.toIntArray()
    private val sources =
        meta.contributions.map { contribution ->
            contribution.sourceIncomeStreamId?.let { id -> streams.indexOfFirst { it.id == id } } ?: -1
        }
    private val beforeTax = meta.contributions.map { it.beforeTax }
    private val contributions =
        MonteCarloSchedule(
            meta.contributions.mapIndexed { index, contribution ->
                val orphaned = contributionPots[index] == -1 || (contribution.sourceIncomeStreamId != null && sources[index] == -1)
                MonteCarloScheduled(
                    contribution.fromAge,
                    contribution.toAge,
                    if (orphaned) 0.0 else contribution.annualAmount,
                    contribution.adjustsWithInflation,
                )
            },
            meta.currentAge,
            horizonYears,
        )

    /** Whether any contribution pays anything in any year. */
    val hasContributions = (0..horizonYears).any(contributions::any)

    /** What each contribution paid in the year last settled. */
    val contributionAmounts = DoubleArray(meta.contributions.size)
    private val remaining = DoubleArray(streams.size)

    /** The streams' taxable income in the year last settled, which fills the lowest tax bands first. */
    var taxableBase = 0.0
        private set

    /** Settles [year] at its [cumulativeInflation], paying contributions when [withContributions], and returns the spendable income. */
    fun settle(
        year: Int,
        cumulativeInflation: Double,
        withContributions: Boolean,
    ): Double {
        for (index in streams.indices) remaining[index] = income.amount(year, index, cumulativeInflation)
        contributionAmounts.fill(0.0)
        if (withContributions) contribute(year, cumulativeInflation, beforeTax = true)
        taxIncome(cumulativeInflation)
        if (withContributions) contribute(year, cumulativeInflation, beforeTax = false)
        return remaining.sum()
    }

    private fun contribute(
        year: Int,
        cumulativeInflation: Double,
        beforeTax: Boolean,
    ) {
        for (index in contributionAmounts.indices) {
            val scheduled = contributions.amount(year, index, cumulativeInflation)
            val source = sources[index]
            when {
                source == -1 -> {
                    if (beforeTax) contributionAmounts[index] = scheduled
                }

                this.beforeTax[index] == beforeTax -> {
                    val amount = minOf(scheduled, remaining[source])
                    remaining[source] -= amount
                    contributionAmounts[index] = amount
                }
            }
        }
    }

    private fun taxIncome(cumulativeInflation: Double) {
        taxableBase = 0.0
        if (incomeTaxed && taxes.model == MonteCarloTaxModel.FLAT) {
            for (index in remaining.indices) remaining[index] -= remaining[index] * incomeRates[index]
        } else if (taxes.model == MonteCarloTaxModel.BANDS) {
            for (index in remaining.indices) taxableBase += remaining[index] * incomeFractions[index]
            if (incomeTaxed && taxableBase > 0.0) {
                val tax = taxes.bandTax(taxableBase / cumulativeInflation) * cumulativeInflation
                for (index in remaining.indices) remaining[index] -= tax * ((remaining[index] * incomeFractions[index]) / taxableBase)
            }
        }
    }
}
