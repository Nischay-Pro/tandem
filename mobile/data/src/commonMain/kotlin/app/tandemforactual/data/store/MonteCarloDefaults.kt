package app.tandemforactual.data.store

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

/** Actual's new pot: 500,000.00 invested 60% in stocks and 40% in bonds, open now, untaxed and fee-free. */
internal val DEFAULT_POT =
    MonteCarloPot(
        id = "pot-1",
        startingBalance = 50_000_000.0,
        investment = presetInvestment(MonteCarloAllocation.EQUITY_60, EQUITY_60_MEAN, EQUITY_60_STD_DEV),
        accessAge = null,
        accountId = null,
        withdrawalTaxRate = 0.0,
        taxableFraction = 1.0,
        surplus = false,
        phases = emptyList(),
    )

/** The pot that keeps a plan's unspent money: empty, in cash, open now, untaxed and fee-free, whatever its card saves. */
internal fun surplusPot(id: String) =
    DEFAULT_POT.copy(
        id = id,
        startingBalance = 0.0,
        investment = presetInvestment(MonteCarloAllocation.CASH, CASH_MEAN, CASH_STD_DEV),
        taxableFraction = 0.0,
        surplus = true,
    )

/** Actual's pots for a card that saves none: an empty surplus pot and a new pot. */
internal val DEFAULT_MONTE_CARLO_POTS = listOf(surplusPot("surplus-pot"), DEFAULT_POT)

/** Actual's spending for a card that saves none: 20,000.00 a year from the start. */
internal val DEFAULT_SPENDING_PHASE = MonteCarloSpendingPhase(null, 2_000_000.0)

private fun presetInvestment(
    allocation: MonteCarloAllocation,
    mean: Double,
    stdDev: Double,
): MonteCarloInvestment {
    val weights = checkNotNull(presetWeights(allocation))
    return MonteCarloInvestment(allocation, weights.stocks, weights.bonds, weights.cash, mean, stdDev, 0.0, false, 0.0)
}

/** Shares of stocks, bonds and cash, adding up to one. */
internal data class MonteCarloWeights(
    val stocks: Double,
    val bonds: Double,
    val cash: Double,
)

/** The fixed mix behind each of Actual's allocation presets, or null for the custom ones. */
internal fun presetWeights(allocation: MonteCarloAllocation): MonteCarloWeights? =
    when (allocation) {
        MonteCarloAllocation.EQUITY_100 -> MonteCarloWeights(1.0, 0.0, 0.0)
        MonteCarloAllocation.EQUITY_80 -> MonteCarloWeights(EIGHT_TENTHS, TWO_TENTHS, 0.0)
        MonteCarloAllocation.EQUITY_60 -> MonteCarloWeights(SIX_TENTHS, FOUR_TENTHS, 0.0)
        MonteCarloAllocation.EQUITY_40 -> MonteCarloWeights(FOUR_TENTHS, SIX_TENTHS, 0.0)
        MonteCarloAllocation.CASH -> MonteCarloWeights(0.0, 0.0, 1.0)
        MonteCarloAllocation.CUSTOM_MIX, MonteCarloAllocation.CUSTOM, MonteCarloAllocation.OTHER -> null
    }

/** The spending rule with Actual's defaults under whatever the card saves. A saved null reads as Actual's arithmetic reads it. */
internal fun monteCarloRule(saved: JsonObject?): MonteCarloRule {
    val rule = saved ?: JsonObject(emptyMap())

    fun value(
        key: String,
        default: Double,
    ) = if (rule[key] == JsonNull) 0.0 else rule.savedNumber(key) ?: default

    val type =
        if (rule["type"] == JsonNull) {
            MonteCarloRuleType.OTHER
        } else {
            rule.savedChoice("type", MonteCarloRuleType.entries, MonteCarloRuleType.NONE, MonteCarloRuleType.OTHER)
        }
    return MonteCarloRule(
        type = type,
        prosperityTriggerPct = value("prosperityTriggerPct", TWO_TENTHS),
        prosperityIncreasePct = value("prosperityIncreasePct", ONE_TENTH),
        preservationTriggerPct = value("preservationTriggerPct", TWO_TENTHS),
        preservationCutPct = value("preservationCutPct", ONE_TENTH),
        balanceThresholdMultiple = value("balanceThresholdMultiple", RATCHET_THRESHOLD),
        consecutiveYears = value("consecutiveYears", RATCHET_YEARS),
        ratchetIncreasePct = value("ratchetIncreasePct", FIVE_HUNDREDTHS),
        floorPct = value("floorPct", FLOOR_PCT),
        ceilingPct = value("ceilingPct", TWO_TENTHS),
        upperRateThreshold = value("upperRateThreshold", UPPER_RATE),
        upperCutPct = value("upperCutPct", ONE_TENTH),
        lowerRateThreshold = value("lowerRateThreshold", LOWER_RATE),
        lowerIncreasePct = value("lowerIncreasePct", FIVE_HUNDREDTHS),
    )
}

private const val EQUITY_60_MEAN = 0.06
private const val EQUITY_60_STD_DEV = 0.1
private const val CASH_MEAN = 0.03
private const val CASH_STD_DEV = 0.015
private const val ONE_TENTH = 0.1
private const val TWO_TENTHS = 0.2
private const val FOUR_TENTHS = 0.4
private const val SIX_TENTHS = 0.6
private const val EIGHT_TENTHS = 0.8
private const val FIVE_HUNDREDTHS = 0.05
private const val RATCHET_THRESHOLD = 1.5
private const val RATCHET_YEARS = 3.0
private const val FLOOR_PCT = 0.15
private const val UPPER_RATE = 0.06
private const val LOWER_RATE = 0.04
