package app.tandemforactual.data.store

import app.tandemforactual.data.actual.jsMathRound
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.sqrt

/** Uniform random numbers from 0 up to 1. */
internal fun interface MonteCarloRandom {
    fun next(): Double
}

/** A standard normal draw by the Box-Muller transform, as Actual draws it. */
internal fun MonteCarloRandom.normal(): Double {
    val first = 1 - next()
    val second = next()
    return sqrt(2 * -ln(first)) * cos(2 * PI * second)
}

/** Actual's random numbers: mulberry32 from a fixed seed, so the same plan always gives the same result. */
internal class Mulberry32(
    seed: Int,
) : MonteCarloRandom {
    private var state = seed

    override fun next(): Double {
        state += MULBERRY_INCREMENT
        var mixed = (state xor (state ushr MULBERRY_SHIFT_1)) * (1 or state)
        mixed = (mixed + (mixed xor (mixed ushr MULBERRY_SHIFT_2)) * (MULBERRY_ODD or mixed)) xor mixed
        return ((mixed xor (mixed ushr MULBERRY_SHIFT_3)).toLong() and UINT_MASK).toDouble() / UINT_RANGE
    }
}

/** A year's spread of balances across the runs, in minor units: the 10th, 25th, 50th, 75th and 90th percentiles. */
data class MonteCarloBand(
    val year: Int,
    val p10: Long,
    val p25: Long,
    val p50: Long,
    val p75: Long,
    val p90: Long,
)

/** The share of runs whose money lasted every year, and each year's spread of balances from the start. */
internal class MonteCarloOutcome(
    val successRate: Double,
    val bands: List<MonteCarloBand>,
)

/**
 * Runs a plan as Actual's `runMonteCarloSimulation` does, drawing every random number in the same order from [random].
 * Each year in each run: income and contributions arrive, the spending rule and floor set the withdrawal, one-offs come
 * out, and the open pots fund the rest after tax or the run fails that year. Then the pots grow, inflation is realised
 * and fees come off. Balances are kept in today's money when the plan has inflation.
 */
internal class MonteCarloRuns(
    private val plan: MonteCarloPlan,
    private val random: MonteCarloRandom,
    private val floorAbovePlan: Boolean,
) {
    private val pots = plan.potSetup
    private val rule = MonteCarloSpendingRule(plan.meta.rule, plan.firstSpendingYear, plan.potFundedToday, plan.accessibleStart)
    private val lumpSums = MonteCarloLumpSums(plan.meta.lumpSums, plan.meta, plan.taxes, pots, plan.horizonYears, plan.noiseIgnored)
    private val balances = Array(plan.horizonYears + 1) { DoubleArray(plan.simulationCount) }
    private val history = plan.history
    private var cumulativeInflation = 1.0
    private var previousHistory = -1
    private var total = 0.0

    /** Every run of the plan. */
    fun outcome(): MonteCarloOutcome {
        var survived = 0
        for (simulation in 0 until plan.simulationCount) if (run(simulation)) survived++
        val bands =
            balances.mapIndexed { year, ofYear ->
                val sorted = ofYear.copyOf().apply { sort() }

                fun at(percentile: Double) = jsMathRound(percentileOfSorted(sorted, percentile)).toLong()
                MonteCarloBand(year, at(P10), at(P25), at(P50), at(P75), at(P90))
            }
        return MonteCarloOutcome(survived.toDouble() / plan.simulationCount, bands)
    }

    private fun run(simulation: Int): Boolean {
        pots.starting.copyInto(pots.balances)
        pots.previousReturns.fill(0.0)
        rule.reset()
        cumulativeInflation = 1.0
        previousHistory = -1
        balances[0][simulation] = safeAmount(pots.starting.sum())
        for (year in 1..plan.horizonYears) if (!simulateYear(simulation, year)) return false
        return true
    }

    private fun simulateYear(
        simulation: Int,
        year: Int,
    ): Boolean {
        val spendable = plan.flows.settle(year, cumulativeInflation, true)
        val taxableBase = plan.flows.taxableBase
        if (plan.flows.hasContributions) deposit()
        val totalPlanned = plan.plannedToday[year] * cumulativeInflation
        val incomeTowards = minOf(spendable, totalPlanned)
        val planned = plan.unpaid(totalPlanned, spendable)
        val historyIndex = historyIndex(simulation, year)
        val accessible = pots.accessible(year)
        val withdrawal = withFloor(rule.withdrawal(year, planned, accessible), planned, incomeTowards)
        lumpSums.take(year, cumulativeInflation, taxableBase, accessible)
        val funded = fund(year, withdrawal, taxableBase + lumpSums.taxableSlice, spendable - incomeTowards, historyIndex)
        inflate(historyIndex)
        if (plan.hasFees && funded && total > 0.0) chargeFees(year)
        balances[year][simulation] = safeAmount(total * (if (plan.deflate) 1 / cumulativeInflation else 1.0))
        return funded
    }

    private fun deposit() {
        val amounts = plan.flows.contributionAmounts
        for (index in amounts.indices) if (amounts[index] > 0.0) pots.balances[plan.flows.contributionPots[index]] += amounts[index]
    }

    /** The historical year this year's returns and inflation come from, or -1 when they're drawn normally. */
    private fun historyIndex(
        simulation: Int,
        year: Int,
    ): Int =
        when (plan.meta.returnModel) {
            MonteCarloReturnModel.BOOTSTRAP -> {
                randomYear()
            }

            MonteCarloReturnModel.BLOCK_BOOTSTRAP -> {
                val carryOn = previousHistory >= 0 && random.next() < plan.blockContinue
                (if (carryOn) (previousHistory + 1) % history.size else randomYear()).also { previousHistory = it }
            }

            MonteCarloReturnModel.SEQUENCE -> {
                (simulation + year - 1) % history.size
            }

            MonteCarloReturnModel.NORMAL, MonteCarloReturnModel.OTHER -> {
                -1
            }
        }

    private fun randomYear() = (random.next() * history.size).toInt()

    /** The floor on spending, rising with inflation, that a rule's cuts can't go below; income counts towards it first. */
    private fun withFloor(
        withdrawal: Double,
        planned: Double,
        incomeTowards: Double,
    ): Double {
        val floorSet = plan.meta.rule.type != MonteCarloRuleType.NONE && plan.minimumSpending > 0.0
        if (!floorSet || planned <= 0.0) return withdrawal
        val floor = maxOf(0.0, plan.minimumSpending * cumulativeInflation - incomeTowards)
        val fromPots = if (floorAbovePlan) floor else minOf(planned, floor)
        return maxOf(withdrawal, fromPots)
    }

    /** Takes [net] out of the open pots grossed up for tax, saves [unspent] income and grows the pots, or fails the year. */
    private fun fund(
        year: Int,
        net: Double,
        taxableBase: Double,
        unspent: Double,
        historyIndex: Int,
    ): Boolean {
        val accessible = lumpSums.accessibleAfter
        val taxes = plan.taxes

        fun taxOnSplit(gross: Double): Double {
            pots.split(gross, year, accessible)
            return taxes.onTakes(pots.takes, cumulativeInflation, taxableBase)
        }
        val capacity = if (taxes.potsTaxed && accessible * taxes.minNetFactor <= net) accessible - taxOnSplit(accessible) else accessible
        if (lumpSums.shortfall || (net > 0.0 && !isNoAmount(net - capacity, net, plan.noiseIgnored))) {
            pots.balances.fill(0.0)
            total = 0.0
            return false
        }
        val gross = grossWithdrawal(net, accessible, taxes.potsTaxed) { solveGross(net, ::taxOnSplit) }
        pots.split(gross, year, accessible)
        for (index in pots.balances.indices) pots.balances[index] -= pots.takes[index]
        if (pots.surplus != -1) pots.balances[pots.surplus] += unspent
        grow(year, historyIndex)
        return true
    }

    private fun grow(
        year: Int,
        historyIndex: Int,
    ) {
        val shock = if (plan.normalDraws[year]) random.normal() else 0.0
        total = 0.0
        for (index in pots.balances.indices) {
            if (pots.balances[index] > 0.0) {
                val investment = plan.investments[index][year]
                val weights = investment.weights
                val yearReturn =
                    if (weights != null && historyIndex >= 0) {
                        val market = history[historyIndex]
                        weights.stocks * market.stocks + weights.bonds * market.bonds + weights.cash * market.cash
                    } else {
                        investment.mean + investment.stdDev * shock
                    }
                pots.previousReturns[index] = yearReturn
                pots.balances[index] = maxOf(0.0, pots.balances[index] * (1 + yearReturn))
            }
            total += pots.balances[index]
        }
    }

    /** This year's inflation: the historical year's, a normal draw around the card's mean, or the mean itself. */
    private fun inflate(historyIndex: Int) {
        val mean = plan.meta.inflationMean ?: return
        val rate =
            when {
                historyIndex >= 0 -> history[historyIndex].inflation
                plan.inflationStdDev > 0.0 -> maxOf(MIN_INFLATION, mean + plan.inflationStdDev * random.normal())
                else -> mean
            }
        cumulativeInflation *= 1 + rate
    }

    private fun chargeFees(year: Int) {
        total = 0.0
        for (index in pots.balances.indices) {
            val balance = pots.balances[index]
            if (balance > 0.0) {
                val investment = plan.investments[index][year]
                val fee = balance * investment.feeRate + investment.feeFixed * (if (investment.feeAdjusts) cumulativeInflation else 1.0)
                pots.balances[index] = balance - minOf(balance, fee)
            }
            total += pots.balances[index]
        }
    }
}

/** What leaves the pots for [net]: never more than they hold, as a need met to within rounding is a hair above it. */
internal fun grossWithdrawal(
    net: Double,
    accessible: Double,
    taxed: Boolean,
    solve: () -> Double,
): Double = minOf(if (taxed) solve() else net, accessible)

/** The [percentile] of [sorted] values, between the two nearest when it falls between them. */
internal fun percentileOfSorted(
    sorted: DoubleArray,
    percentile: Double,
): Double {
    val position = (sorted.size - 1) * percentile
    val lower = floor(position).toInt()
    val upper = ceil(position).toInt()
    if (lower == upper) return sorted[lower]
    val weight = position - lower
    return sorted[lower] * (1 - weight) + sorted[upper] * weight
}

/** Keeps an amount within the range Actual's formatter accepts, as Actual's simulation does. */
private fun safeAmount(value: Double) = clamp(value, -MAX_EMITTED, MAX_EMITTED)

/** Actual's seed for every card's runs. */
internal const val MONTE_CARLO_SEED = 1234

private const val MULBERRY_INCREMENT = 0x6d2b79f5
private const val MULBERRY_SHIFT_1 = 15
private const val MULBERRY_SHIFT_2 = 7
private const val MULBERRY_SHIFT_3 = 14
private const val MULBERRY_ODD = 61
private const val UINT_MASK = 0xffffffffL
private const val UINT_RANGE = 4294967296.0
private const val MIN_INFLATION = -0.9
private const val MAX_EMITTED = 1_125_899_906_842_624.0
private const val P10 = 0.1
private const val P25 = 0.25
private const val P50 = 0.5
private const val P75 = 0.75
private const val P90 = 0.9
