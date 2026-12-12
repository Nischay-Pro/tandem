package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.global.retirement.RetirementPlan

/**
 * Moves RRSP deposits made in a year's first 60 days back to the year before, up to the room that year still has; the rest
 * stay in the year they were made. Nothing moves into a year from one in which you can no longer pay into your own RRSP.
 */
internal object RrspFirstDays {
    fun attribute(
        plan: RetirementPlan,
        years: Map<Int, YearMovements>,
        allowance: (Int) -> Long,
        closed: (Int) -> Boolean,
    ): Map<Int, YearMovements> {
        if (years.isEmpty()) return years
        val result = years.toMutableMap()
        for (year in years.keys.min() - 1 until years.keys.max()) {
            val next = result[year + 1] ?: continue
            if (closed(year + 1)) continue
            val prior = result[year] ?: YearMovements()
            val room = (allowance(year) - plan.used(prior.ownMinor, prior.employerMinor)).coerceAtLeast(0)
            val own = minOf(next.firstDaysOwnMinor, room)
            val employer = minOf(next.firstDaysEmployerMinor, room - own)
            if (own + employer == 0L) continue
            result[year] = prior.copy(ownMinor = prior.ownMinor + own, employerMinor = prior.employerMinor + employer)
            result[year + 1] = next.copy(ownMinor = next.ownMinor - own, employerMinor = next.employerMinor - employer)
        }
        return result
    }
}
