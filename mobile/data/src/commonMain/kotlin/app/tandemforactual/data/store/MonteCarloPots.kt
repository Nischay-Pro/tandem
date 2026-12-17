package app.tandemforactual.data.store

import app.tandemforactual.data.actual.jsMathRound

/**
 * The pots' balances in one run, and how a gross withdrawal is split across them as Actual splits it: the surplus pot
 * first, then the card's strategy over the other pots that have reached their access age. Each split is written into
 * [takes] without touching the balances.
 */
internal class MonteCarloPots(
    pots: List<MonteCarloPot>,
    currentAge: Double,
    private val strategy: MonteCarloStrategy,
) {
    private val count = pots.size

    /** Each pot's balance at the start, kept within Actual's limits. */
    val starting = pots.map { clamp(it.startingBalance, 0.0, MONTE_CARLO_MAX_AMOUNT) }.toDoubleArray()

    /** The first simulated year each pot can be drawn on; the withdrawal of year `y` happens at `currentAge + y - 1`. */
    val accessFromYear = pots.map { pot -> pot.accessAge?.let { maxOf(1, jsRound(it - currentAge) + 1) } ?: 1 }.toIntArray()

    /** The plan's surplus pot, or -1 without one. */
    val surplus = pots.indexOfFirst { it.surplus }

    /** Each pot's balance now. */
    val balances = DoubleArray(count)

    /** Each pot's share of the split last worked out. */
    val takes = DoubleArray(count)

    /** Each pot's return in the year before, which the best-performer strategy drains by. */
    val previousReturns = DoubleArray(count)
    private val ideal = DoubleArray(count)
    private val bestFirst = Comparator<Int> { a, b -> sign(previousReturns[b] - previousReturns[a]) }

    /** What the pots open in [year] hold together. */
    fun accessible(year: Int): Double {
        var total = 0.0
        for (index in 0 until count) if (year >= accessFromYear[index]) total += balances[index]
        return total
    }

    /** Whether the strategy may draw on pot [index] in [year]: it's open and isn't the surplus pot, which goes first anyway. */
    fun canDrain(
        index: Int,
        year: Int,
    ) = year >= accessFromYear[index] && index != surplus

    /** Splits [gross] out of the [accessible] money in [year] into [takes]. */
    fun split(
        gross: Double,
        year: Int,
        accessible: Double,
    ) {
        takes.fill(0.0)
        if (gross <= 0.0 || accessible <= 0.0) return
        var remainingGross = gross
        var remainingAccessible = accessible
        if (surplus != -1 && year >= accessFromYear[surplus]) {
            val take = minOf(balances[surplus], remainingGross)
            takes[surplus] = take
            remainingGross -= take
            remainingAccessible -= balances[surplus]
        }
        if (remainingGross > 0.0 && remainingAccessible > 0.0) {
            when (strategy) {
                MonteCarloStrategy.SEQUENTIAL -> inOrder(remainingGross, year, (0 until count).toList())
                MonteCarloStrategy.BEST_PERFORMER -> inOrder(remainingGross, year, (0 until count).sortedWith(bestFirst))
                MonteCarloStrategy.TARGET_MIX -> towardsMix(remainingGross, year, remainingAccessible)
                MonteCarloStrategy.PROPORTIONAL -> proportionally(remainingGross, year, remainingAccessible)
            }
        }
    }

    private fun inOrder(
        gross: Double,
        year: Int,
        order: List<Int>,
    ) {
        var remaining = gross
        for (index in order.filter { canDrain(it, year) }) {
            if (remaining <= 0.0) break
            val take = minOf(balances[index], remaining)
            takes[index] = take
            remaining -= take
        }
    }

    /** Draws from the pots furthest above their share of the starting balances, so the open pots move back towards it. */
    private fun towardsMix(
        gross: Double,
        year: Int,
        accessible: Double,
    ) {
        idealShares(year, accessible - gross)
        val order = (0 until count).sortedWith(Comparator { a, b -> sign(balances[b] - ideal[b] - (balances[a] - ideal[a])) })
        var remaining = gross
        for (index in order) {
            if (remaining <= 0.0) break
            val excess = balances[index] - ideal[index]
            if (canDrain(index, year) && excess > 0.0) {
                val take = minOf(remaining, balances[index], excess)
                takes[index] = take
                remaining -= take
            }
        }
        for (index in (0 until count).filter { canDrain(it, year) }) {
            if (remaining <= 0.0) break
            val take = minOf(balances[index] - takes[index], remaining)
            takes[index] += take
            remaining -= take
        }
    }

    /** Each open pot's share of [remainingTotal] by its starting balance, which the target mix steers towards. */
    private fun idealShares(
        year: Int,
        remainingTotal: Double,
    ) {
        var target = 0.0
        for (index in 0 until count) if (canDrain(index, year)) target += starting[index]
        for (index in 0 until count) {
            ideal[index] = if (canDrain(index, year) && target > 0.0) (starting[index] / target) * remainingTotal else 0.0
        }
    }

    /** Draws from each open pot in proportion to its balance, the last of them taking the remainder so nothing drifts. */
    private fun proportionally(
        gross: Double,
        year: Int,
        accessible: Double,
    ) {
        val last = (0 until count).lastOrNull { canDrain(it, year) } ?: return
        var remaining = gross
        for (index in 0 until last) {
            if (!canDrain(index, year)) continue
            val take = gross * (balances[index] / accessible)
            takes[index] = take
            remaining -= take
        }
        takes[last] = remaining
    }
}

/** A comparison's sign, so equal values (including both zeros) tie as Actual's sort ties them. */
private fun sign(difference: Double): Int =
    when {
        difference > 0.0 -> 1
        difference < 0.0 -> -1
        else -> 0
    }

/** JavaScript's `Math.round` of an age, as a whole number. */
internal fun jsRound(value: Double): Int = jsMathRound(value).toInt()
