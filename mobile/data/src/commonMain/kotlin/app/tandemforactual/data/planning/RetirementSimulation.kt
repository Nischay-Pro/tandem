package app.tandemforactual.data.planning

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sqrt
import kotlin.random.Random

/** Money that arrives every year from [startAge] on, such as a public pension, in today's money. */
data class RetirementIncome(
    val startAge: Int,
    val yearlyMinor: Long,
)

/** One retirement to simulate. Amounts are yearly and in today's money; rates are in basis points a year. */
data class RetirementScenario(
    val currentAge: Int,
    val retirementAge: Int,
    val targetAge: Int,
    val savingsMinor: Long,
    val yearlyContributionMinor: Long,
    val yearlySpendingMinor: Long,
    val incomes: List<RetirementIncome>,
    val returnBasisPoints: Int,
    val volatilityBasisPoints: Int,
    val inflationBasisPoints: Int,
)

/**
 * Savings at the start of each age in [ages], in today's money, across many simulated return paths. [successRate] is the
 * share of paths that paid for every year up to and including the target age; [typicalDepletionAge] is the middle age the
 * others ran out.
 */
data class RetirementSimulation(
    val ages: List<Int>,
    val p10: List<Long>,
    val p25: List<Long>,
    val p50: List<Long>,
    val p75: List<Long>,
    val p90: List<Long>,
    val successRate: Double,
    val trials: Int,
    val typicalDepletionAge: Int?,
)

/**
 * A Monte Carlo retirement simulation in today's money. Each year, money going out leaves at the start of the
 * year, the balance then grows by that year's real return, and money coming in arrives at the end of the year. Ages run
 * from the current age through the target age, so the last balance is what's left after the target age's year. A negative
 * balance is a debt: it doesn't grow, money coming in pays it off first, and only spending from it counts as running out.
 * The random source is seeded, so the same scenario always gives the same answer.
 */
object RetirementSimulations {
    const val DEFAULT_TRIALS = 2_000
    const val DEFAULT_SEED = 20_261_205L

    fun simulate(
        scenario: RetirementScenario,
        trials: Int = DEFAULT_TRIALS,
        seed: Long = DEFAULT_SEED,
    ): RetirementSimulation {
        val years = (scenario.targetAge - scenario.currentAge + 1).coerceAtLeast(0)
        val balances = Array(years + 1) { DoubleArray(trials) }
        val depletedAt = mutableListOf<Int>()
        val random = Random(seed)
        val returns = YearlyReturns(scenario)
        val flows = LongArray(years) { yearlyFlow(scenario, scenario.currentAge + it) }
        repeat(trials) { trial ->
            var balance = scenario.savingsMinor.toDouble()
            var depleted: Int? = null
            balances[0][trial] = balance
            for (year in 0 until years) {
                balance += flows[year].coerceAtMost(0)
                if (balance < 0 && flows[year] < 0) {
                    if (depleted == null) depleted = scenario.currentAge + year
                    balance = 0.0
                }
                val growth = returns.next(random)
                balance = (if (balance > 0) balance * growth else balance) + flows[year].coerceAtLeast(0)
                balances[year + 1][trial] = balance
            }
            depleted?.let { depletedAt += it }
        }
        val sorted = balances.map { it.sortedArray() }
        return RetirementSimulation(
            ages = (scenario.currentAge..scenario.currentAge + years).toList(),
            p10 = percentile(sorted, percentile = 10),
            p25 = percentile(sorted, percentile = 25),
            p50 = percentile(sorted, percentile = 50),
            p75 = percentile(sorted, percentile = 75),
            p90 = percentile(sorted, percentile = 90),
            successRate = (trials - depletedAt.size).toDouble() / trials,
            trials = trials,
            typicalDepletionAge = depletedAt.sorted().getOrNull(depletedAt.size / 2),
        )
    }

    /** What goes in or comes out at [age]: contributions while working, spending once retired, and any income that has started. */
    private fun yearlyFlow(
        scenario: RetirementScenario,
        age: Int,
    ): Long {
        val saving = if (age < scenario.retirementAge) scenario.yearlyContributionMinor else -scenario.yearlySpendingMinor
        return saving + scenario.incomes.filter { age >= it.startAge }.sumOf { it.yearlyMinor }
    }

    private fun percentile(
        sortedYears: List<DoubleArray>,
        percentile: Int,
    ): List<Long> = sortedYears.map { year -> year[(percentile.toDouble() / WHOLE_PERCENT * (year.size - 1)).roundToInt()].roundToLong() }
}

/**
 * Yearly growth factors after inflation. Nominal returns are lognormal, with their arithmetic mean and standard deviation
 * equal to the scenario's return and volatility, so a year can never lose more than everything.
 */
internal class YearlyReturns(
    scenario: RetirementScenario,
) {
    private val mean = 1 + scenario.returnBasisPoints / 10_000.0
    private val inflation = 1 + scenario.inflationBasisPoints / 10_000.0
    private val logVariance = ln(1 + (scenario.volatilityBasisPoints / 10_000.0 / mean).let { it * it })
    private val logMean = ln(mean) - logVariance / 2
    private val logDeviation = sqrt(logVariance)

    fun next(random: Random): Double =
        if (logDeviation == 0.0) mean / inflation else exp(logMean + logDeviation * standardNormal(random)) / inflation

    private fun standardNormal(random: Random): Double = sqrt(-ln(1 - random.nextDouble()) * 2) * cos(2 * PI * random.nextDouble())
}
