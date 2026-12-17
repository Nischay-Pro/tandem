package app.tandemforactual.data.store

import kotlin.math.abs

/** A pot's investment in one simulated year: its mix for the historical models, or null to draw normally, and its costs. */
internal class MonteCarloYearInvestment(
    val weights: MonteCarloWeights?,
    val mean: Double,
    val stdDev: Double,
    val feeRate: Double,
    val feeFixed: Double,
    val feeAdjusts: Boolean,
)

/** The mix behind a pot's returns: a preset's, or its own shares for a custom mix that adds up to 100%, else null. */
internal fun assetWeights(investment: MonteCarloInvestment): MonteCarloWeights? {
    if (investment.allocation != MonteCarloAllocation.CUSTOM_MIX) return presetWeights(investment.allocation)

    fun share(value: Double) = if (value.isFinite() && value > 0.0) value else 0.0
    val stocks = share(investment.stocks)
    val bonds = share(investment.bonds)
    val cash = share(investment.cash)
    val total = stocks + bonds + cash
    return if (abs(total - 1) >= MIX_TOLERANCE) null else MonteCarloWeights(stocks / total, bonds / total, cash / total)
}

/**
 * What [pot] is invested in at [age], as Actual resolves it: its own settings, or the latest phase already reached by
 * [currentAge], until each later phase takes over at its age. A gradual phase is approached in a straight line from the
 * start of the phase before it.
 */
internal fun investmentAtAge(
    pot: MonteCarloPot,
    currentAge: Double,
    age: Double,
): MonteCarloYearInvestment {
    val base =
        pot.phases
            .filter { it.fromAge <= currentAge }
            .sortedBy { it.fromAge }
            .lastOrNull()
            ?.investment ?: pot.investment
    val phases = pot.phases.filter { it.fromAge > currentAge }.sortedBy { it.fromAge }
    val activeIndex = phases.indexOfFirst { it.fromAge > age }.let { if (it < 0) phases.lastIndex else it - 1 }
    val active = yearInvestment(if (activeIndex < 0) base else phases[activeIndex].investment)
    val activeStart = if (activeIndex < 0) currentAge else phases[activeIndex].fromAge
    val next = phases.getOrNull(activeIndex + 1)
    if (next == null || !next.gradual || next.fromAge <= activeStart) return active
    val fraction = clamp((age - activeStart) / (next.fromAge - activeStart), 0.0, 1.0)
    return blend(active, yearInvestment(next.investment), fraction)
}

private fun yearInvestment(investment: MonteCarloInvestment) =
    MonteCarloYearInvestment(
        weights = assetWeights(investment),
        mean = investment.mean,
        stdDev = maxOf(0.0, investment.stdDev),
        feeRate = clamp(investment.feeRate, 0.0, MAX_ANNUAL_FEE_RATE),
        feeFixed = clamp(investment.feeFixed, 0.0, MONTE_CARLO_MAX_AMOUNT),
        feeAdjusts = investment.feeAdjusts,
    )

private fun blend(
    from: MonteCarloYearInvestment,
    to: MonteCarloYearInvestment,
    fraction: Double,
): MonteCarloYearInvestment {
    fun lerp(
        start: Double,
        end: Double,
    ) = start + (end - start) * fraction
    val weights =
        if (from.weights != null && to.weights != null) {
            MonteCarloWeights(
                lerp(from.weights.stocks, to.weights.stocks),
                lerp(from.weights.bonds, to.weights.bonds),
                lerp(from.weights.cash, to.weights.cash),
            )
        } else {
            null
        }
    return MonteCarloYearInvestment(
        weights,
        lerp(from.mean, to.mean),
        lerp(from.stdDev, to.stdDev),
        lerp(from.feeRate, to.feeRate),
        lerp(from.feeFixed, to.feeFixed),
        from.feeAdjusts,
    )
}

/** [value] kept within [min] and [max], as Actual clamps its inputs. */
internal fun clamp(
    value: Double,
    min: Double,
    max: Double,
): Double = minOf(max, maxOf(min, value))

/** The largest amount Actual's simulation accepts in any input: 1 trillion in minor units. */
internal const val MONTE_CARLO_MAX_AMOUNT = 100_000_000_000_000.0

private const val MAX_ANNUAL_FEE_RATE = 0.1
private const val MIX_TOLERANCE = 1e-9
