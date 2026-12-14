package app.tandemforactual.data.regions.ca.retirement.fhsa

import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.global.retirement.AnnualLimit
import app.tandemforactual.data.regions.global.retirement.RetirementPlan

/** First home savings account: $8,000 a year up to $40,000 for life, from April 2023. */
object Fhsa : RetirementPlan() {
    override val id = "ca-fhsa"
    override val displayName = "FHSA"
    override val region = Region.CA
    override val currency = "CAD"
    override val isPension = false
    override val accountKeywords = listOf("FHSA", "First home")
    override val source = "CRA First Home Savings Account (canada.ca)"
    override val advanced = true

    override val limits = (2023..2027).map { AnnualLimit(it, 800_000) }

    const val LIFETIME_MINOR = 4_000_000L
    const val CARRY_FORWARD_MINOR = 800_000L
    const val FIRST_YEAR = 2023
    const val PARTICIPATION_YEARS = 15
    const val FIRST_AGE = 18
    const val LAST_AGE = 71

    /**
     * Whether [year] is inside the participation period of an FHSA opened in [openedYear]: it ends with the year of the 15th
     * anniversary or the year you turn 71, whichever comes first, and you must be 18 to open one. [age] is the age reached
     * in [year], when known.
     */
    fun canPayIn(
        year: Int,
        openedYear: Int,
        age: Int?,
    ): Boolean = year <= maxOf(openedYear, FIRST_YEAR) + PARTICIPATION_YEARS && (age == null || age in FIRST_AGE..LAST_AGE)

    /**
     * Room left in [year] for an FHSA opened in [openedYear], never before 2023: the yearly limit plus up to one year's
     * unused room carried forward, never more than what's left of the lifetime limit after earlier contributions. An excess
     * at the end of a year takes room away from the next and, as in CRA's participation room formula, is added back to what's
     * left of the lifetime limit, since it's already counted in the contributions.
     * [startRoomMinor], when known, replaces the worked-out room for [startYear] with the figure CRA shows; a figure below
     * the yearly limit means the lifetime limit is what's left. [contributedBefore], when known, is a year and what went in
     * before it, which replaces the linked account's earlier contributions toward the lifetime limit. Withdrawals don't give
     * room back. Negative means over-contributed.
     */
    fun roomLeft(
        year: Int,
        openedYear: Int,
        contributedByYear: Map<Int, Long>,
        startYear: Int? = null,
        startRoomMinor: Long? = null,
        contributedBefore: Pair<Int, Long>? = null,
    ): Long {
        val opened = maxOf(openedYear, FIRST_YEAR)
        if (year < opened) return 0
        var lifetimeUsed = 0L
        var yearlyRoom = 0L
        var room = 0L
        for (y in opened..year) {
            val paid = if (y == opened) 0L else contributedByYear[y - 1] ?: 0L
            val carry = (yearlyRoom - paid).coerceAtMost(CARRY_FORWARD_MINOR)
            val excess = (paid - yearlyRoom).coerceAtLeast(0)
            lifetimeUsed += paid
            if (contributedBefore != null && y == contributedBefore.first) lifetimeUsed = contributedBefore.second
            val yearly = limitFor(y).limit.standardMinor
            yearlyRoom = yearly + carry
            val lifetimeLeft =
                if (lifetimeUsed > LIFETIME_MINOR) LIFETIME_MINOR - lifetimeUsed else LIFETIME_MINOR - lifetimeUsed + excess
            room = minOf(yearlyRoom, lifetimeLeft)
            if (y == startYear && startRoomMinor != null) {
                room = startRoomMinor
                yearlyRoom = startRoomMinor
                if (contributedBefore == null && startRoomMinor in 0L..<yearly && excess == 0L) {
                    lifetimeUsed = maxOf(lifetimeUsed, LIFETIME_MINOR - startRoomMinor)
                }
            }
        }
        return room - (contributedByYear[year] ?: 0)
    }
}
