package app.tandemforactual.data.store

/**
 * Everything a Monte Carlo card's runs share, worked out once as Actual works it out before its first run: the pots with
 * the surplus pot's fixed settings, each pot's investment by year, the spending path, income, contributions and taxes.
 */
internal class MonteCarloPlan(
    val meta: MonteCarloCardMeta,
    val history: List<MonteCarloHistoricalYear>,
    val noiseIgnored: Boolean,
) {
    /** The card's pots; a surplus pot always starts empty in cash, open now, untaxed and fee-free. */
    val pots = meta.pots.map { pot -> if (pot.surplus) surplusPot(pot.id) else pot }

    /** Simulated years, from the card's ages. */
    val horizonYears = monteCarloHorizonYears(meta)

    /** The taxes on withdrawals and income. */
    val taxes = MonteCarloTaxes(meta.taxModel, meta.taxBands, pots)

    /** Each pot's investment in each year, indexed `[pot][year]`; year 0 is the start and unused. */
    val investments =
        pots.map { pot ->
            List(horizonYears + 1) { year ->
                investmentAtAge(pot, meta.currentAge, meta.currentAge + year - 1).let {
                    if (meta.returnModel == MonteCarloReturnModel.NORMAL) it.withoutMix() else it
                }
            }
        }

    /** Whether any pot draws its return normally in a year, so that year draws the shared market shock. */
    val normalDraws = BooleanArray(horizonYears + 1) { year -> year > 0 && investments.any { it[year].weights == null } }

    /** Whether any pot pays a fee in any year. */
    val hasFees = investments.any { years -> years.drop(1).any { it.feeRate > 0.0 || it.feeFixed > 0.0 } }

    private val spendingPhases = meta.spendingPhases.sortedBy { it.fromAge ?: Double.NEGATIVE_INFINITY }

    /** The planned spending in today's money each year, from the spending phase active at that year's age. */
    val plannedToday =
        DoubleArray(horizonYears + 1) { year ->
            if (year ==
                0
            ) {
                0.0
            } else {
                clamp(activePhase(spendingPhases, meta.currentAge + year - 1).annualWithdrawal, 0.0, MONTE_CARLO_MAX_AMOUNT)
            }
        }

    /** The year's income and contributions. */
    val flows = MonteCarloYearFlows(meta, pots, taxes, horizonYears)

    /** The part of each year's planned spending, in today's money, that the year's income leaves for the pots. */
    val potFundedToday =
        DoubleArray(horizonYears + 1) { year ->
            if (year == 0) 0.0 else unpaid(plannedToday[year], flows.settle(year, 1.0, true))
        }

    /** What [income] leaves of [planned] spending for the pots. */
    fun unpaid(
        planned: Double,
        income: Double,
    ): Double {
        val left = planned - minOf(income, planned)
        return if (isNoAmount(left, planned, noiseIgnored)) 0.0 else left
    }

    /** The first year the pots fund spending, where the spending rules anchor; [Int.MAX_VALUE] when they never do. */
    val firstSpendingYear = (1..horizonYears).firstOrNull { potFundedToday[it] > 0.0 } ?: Int.MAX_VALUE

    /** The pots' starting balances, and the first year each can be drawn on. */
    val potSetup = MonteCarloPots(pots, meta.currentAge, meta.strategy)

    /** The starting balances of the pots open in each year, which the spending rules measure rates against. */
    val accessibleStart =
        DoubleArray(horizonYears + 1) { year ->
            var total = 0.0
            if (year > 0) potSetup.starting.indices.forEach { if (year >= potSetup.accessFromYear[it]) total += potSetup.starting[it] }
            total
        }

    /** How many runs: one per historical start year when replaying sequences, otherwise the card's count within Actual's limits. */
    val simulationCount =
        if (meta.returnModel == MonteCarloReturnModel.SEQUENCE) {
            history.size
        } else {
            clamp(jsRound(meta.simulationCount).toDouble(), MIN_SIMULATIONS, MAX_SIMULATIONS).toInt()
        }

    /** The chance a block bootstrap carries on to the next historical year. */
    val blockContinue = 1 - 1 / clamp(meta.blockLength, MIN_BLOCK_LENGTH, MAX_BLOCK_LENGTH)

    /** Whether the bands are shown in today's money: when the card has inflation. */
    val deflate = meta.inflationMean != null

    /** The yearly inflation spread, or none without inflation. */
    val inflationStdDev = if (meta.inflationMean != null) maxOf(0.0, meta.inflationStdDev) else 0.0

    /** The yearly spending floor in today's money, or 0 without one. */
    val minimumSpending = clamp(meta.minimumSpending, 0.0, MONTE_CARLO_MAX_AMOUNT)
}

/** The phase active at [age] among phases sorted by age: the last one started, or the first before any has. */
private fun activePhase(
    phases: List<MonteCarloSpendingPhase>,
    age: Double,
): MonteCarloSpendingPhase = phases.takeWhile { it.fromAge == null || it.fromAge <= age }.lastOrNull() ?: phases.first()

/** Simulated years from the card's ages, within Actual's limits of 1 to 100. */
internal fun monteCarloHorizonYears(meta: MonteCarloCardMeta): Int =
    clamp(jsRound(meta.targetAge - meta.currentAge).toDouble(), 1.0, MAX_HORIZON_YEARS).toInt()

private fun MonteCarloYearInvestment.withoutMix() = MonteCarloYearInvestment(null, mean, stdDev, feeRate, feeFixed, feeAdjusts)

private const val MIN_SIMULATIONS = 1000.0
private const val MAX_SIMULATIONS = 10000.0
private const val MIN_BLOCK_LENGTH = 1.0
private const val MAX_BLOCK_LENGTH = 30.0
private const val MAX_HORIZON_YEARS = 100.0

/**
 * Whether [amount] is no money: nothing or less, or with [noiseIgnored] also floating-point noise, within a millionth of
 * a minor unit or a trillionth of the [scale] it's measured against.
 */
internal fun isNoAmount(
    amount: Double,
    scale: Double,
    noiseIgnored: Boolean,
): Boolean = amount <= if (noiseIgnored) maxOf(NOISE, scale * NOISE_SHARE) else 0.0

private const val NOISE = 1e-6
private const val NOISE_SHARE = 1e-12
