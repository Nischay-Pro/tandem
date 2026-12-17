package app.tandemforactual.data.store

/**
 * One run's spending rule, as Actual applies it at the start of each year with planned spending: floor and ceiling keep
 * a rate anchored in the first spending year within limits around the plan; guardrails, ratcheting and boundaries cut or
 * raise a running factor on the plan. Rates are measured against the pots open that year only.
 */
internal class MonteCarloSpendingRule(
    private val rule: MonteCarloRule,
    private val firstSpendingYear: Int,
    private val potFundedToday: DoubleArray,
    private val accessibleStart: DoubleArray,
) {
    private var factor = 1.0
    private var anchorRate = 0.0
    private var streak = 0

    /** Starts a new run. */
    fun reset() {
        factor = 1.0
        anchorRate = 0.0
        streak = 0
    }

    /** What the pots should pay towards [year]'s [planned] spending, out of [accessible] money. */
    fun withdrawal(
        year: Int,
        planned: Double,
        accessible: Double,
    ): Double {
        if (rule.type == MonteCarloRuleType.FLOOR_CEILING) return floorCeiling(year, planned, accessible)
        if (adjusts(year, planned, accessible)) {
            val rate = (planned * factor) / accessible
            when (rule.type) {
                MonteCarloRuleType.GUARDRAILS -> guardrails(rate, potFundedToday[year] / accessibleStart[year])
                MonteCarloRuleType.RATCHETING -> ratchet(accessible > accessibleStart[year] * rule.balanceThresholdMultiple)
                MonteCarloRuleType.BOUNDARIES -> boundaries(rate)
                else -> Unit
            }
        }
        return planned * factor
    }

    private fun adjusts(
        year: Int,
        planned: Double,
        accessible: Double,
    ): Boolean {
        val spending = planned > 0.0 && year > firstSpendingYear
        return spending && rule.type != MonteCarloRuleType.NONE && accessible > 0.0 && accessibleStart[year] > 0.0
    }

    private fun floorCeiling(
        year: Int,
        planned: Double,
        accessible: Double,
    ): Double {
        if (year == firstSpendingYear) anchorRate = if (accessible > 0.0) planned / accessible else 0.0
        if (planned <= 0.0 || year <= firstSpendingYear) return planned
        return clamp(anchorRate * accessible, planned * (1 - rule.floorPct), planned * (1 + rule.ceilingPct))
    }

    private fun guardrails(
        rate: Double,
        referenceRate: Double,
    ) {
        if (rate > referenceRate * (1 + rule.preservationTriggerPct)) {
            factor *= 1 - rule.preservationCutPct
        } else if (rate < referenceRate * (1 - rule.prosperityTriggerPct)) {
            factor *= 1 + rule.prosperityIncreasePct
        }
    }

    private fun ratchet(above: Boolean) {
        if (!above) {
            streak = 0
            return
        }
        streak++
        if (streak >= rule.consecutiveYears) {
            factor *= 1 + rule.ratchetIncreasePct
            streak = 0
        }
    }

    private fun boundaries(rate: Double) {
        if (rate > rule.upperRateThreshold) {
            factor *= 1 - rule.upperCutPct
        } else if (rate < rule.lowerRateThreshold) {
            factor *= 1 + rule.lowerIncreasePct
        }
    }
}
