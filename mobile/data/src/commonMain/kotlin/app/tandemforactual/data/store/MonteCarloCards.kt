package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.actual.jsMathRound
import app.tandemforactual.data.formula.FormulaBudget

/**
 * A Monte Carlo card worked out as Actual's card does: the share of runs whose money lasted to [endAge] in tenths of a
 * percent, rounded as Actual rounds it, and each year's spread of balances from [startAge], in today's money when the
 * plan has inflation. [missingRates] are the currencies of linked accounts that had no rate, whose pots kept the
 * balance the card saved.
 */
data class MonteCarloCardData(
    val successPermille: Long,
    val startAge: Double,
    val endAge: Double,
    val bands: List<MonteCarloBand>,
    val missingRates: Set<String>,
)

/**
 * Works out Monte Carlo cards and keeps each result for as long as its plan and linked balances stay the same, as
 * Actual caches its runs, so a budget change that doesn't touch the plan doesn't run thousands of simulations again.
 */
class MonteCarloCards(
    private val release: ActualRelease,
) {
    private var results: List<Pair<MonteCarloCardMeta, MonteCarloOutcome>> = emptyList()

    /** The card for [meta] over this budget, with linked pots starting from their accounts' balances. */
    fun card(
        meta: MonteCarloCardMeta,
        budget: FormulaBudget,
        currencies: SummaryCurrencies,
    ): MonteCarloCardData {
        val missingRates = LinkedHashSet<String>()
        val resolved = meta.copy(pots = meta.pots.map { linkedBalance(it, budget, currencies, missingRates) })
        val kept = results
        val outcome =
            kept.firstOrNull { it.first == resolved }?.second
                ?: simulateMonteCarlo(
                    resolved,
                    Mulberry32(MONTE_CARLO_SEED),
                    release.spendingFloorAbovePlan,
                    release.roundingNoiseIgnored,
                ).also {
                    results =
                        (kept + (resolved to it)).takeLast(KEPT_RESULTS)
                }
        return MonteCarloCardData(
            successPermille = jsMathRound(outcome.successRate * PERMILLE).toLong(),
            startAge = meta.currentAge,
            endAge = meta.currentAge + monteCarloHorizonYears(meta),
            bands = outcome.bands,
            missingRates = missingRates,
        )
    }
}

/**
 * Runs [meta]'s plan over Actual's historical series with [random]'s numbers. With [floorAbovePlan] the minimum spending can
 * lift a year above its plan, as on Actual 26.11.
 */
internal fun simulateMonteCarlo(
    meta: MonteCarloCardMeta,
    random: MonteCarloRandom,
    floorAbovePlan: Boolean = false,
    noiseIgnored: Boolean = false,
): MonteCarloOutcome = MonteCarloRuns(MonteCarloPlan(meta, MONTE_CARLO_HISTORY, noiseIgnored), random, floorAbovePlan).outcome()

/**
 * A pot linked to an account starts from the account's balance, every transaction counted and never below zero, as
 * Actual's card reads it. Without a rate for the account's currency the pot keeps its saved balance.
 */
private fun linkedBalance(
    pot: MonteCarloPot,
    budget: FormulaBudget,
    currencies: SummaryCurrencies,
    missingRates: MutableSet<String>,
): MonteCarloPot {
    val account = pot.accountId ?: return pot
    val balance = budget.transactions.filter { it.account == account }.sumOf { it.amount }
    val money = currencies.currency.total(listOf(balance to currencies.accountCurrencies[account]), budget.today)
    missingRates += money.unconverted.keys
    return if (money.complete) pot.copy(startingBalance = maxOf(0L, money.totalMinor).toDouble()) else pot
}

private const val PERMILLE = 1000
private const val KEPT_RESULTS = 16
