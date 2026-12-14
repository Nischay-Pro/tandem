package app.tandemforactual.data.regions.au.retirement.nonconcessional

import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.au.retirement.superannuation.AuSuper
import app.tandemforactual.data.regions.global.retirement.AnnualLimit
import app.tandemforactual.data.regions.global.retirement.RetirementPlan

/**
 * How many years' non-concessional caps can be paid in at once, from the total super balance at the end of the 30 June
 * before the financial year: three, two, one with no bring-forward, or none at all from the transfer balance cap.
 */
enum class BringForward(
    val years: Int,
) {
    THREE_YEARS(years = 3),
    TWO_YEARS(years = 2),
    NONE(years = 1),
    NIL_CAP(years = 0),
}

/** Non-concessional (after-tax) super contributions: what you pay in yourself. The cap is four times the concessional cap. */
object AuSuperNonConcessional : RetirementPlan() {
    override val id = "au-super-non-concessional"
    override val displayName = "Super (non-concessional)"
    override val region = Region.AU
    override val currency = "AUD"
    override val isPension = true
    override val accountKeywords = listOf("Super", "Superannuation")
    override val source =
        "${AuSuper.source}; ATO Non-concessional contributions cap; ATO Transfer balance cap; ATO Contributions to your spouse's super; " +
            "ATO Restrictions on voluntary contributions (ato.gov.au)"
    override val yearStartMonth = 7
    override val advanced = true

    override val limits = AuSuper.limits.map { AnnualLimit(it.year, it.standardMinor * 4) }

    const val LAST_AGE = 75

    /** The general transfer balance cap by the financial year it applies from. */
    private val transferBalanceCaps: List<Pair<Int, Long>> =
        listOf(2017 to 160_000_000L, 2021 to 170_000_000L, 2023 to 190_000_000L, 2025 to 200_000_000L, 2026 to 210_000_000L)

    fun transferBalanceCap(year: Int): Long = (transferBalanceCaps.lastOrNull { it.first <= year } ?: transferBalanceCaps.first()).second

    /**
     * The bring-forward band for [year] from [balanceMinor], the total super balance on the 30 June before it: three years
     * below the transfer balance cap less two years' caps, two below the cap less one year's, one below the cap, and a nil
     * cap at or above it.
     */
    fun bringForward(
        year: Int,
        balanceMinor: Long,
        age: Int? = null,
    ): BringForward {
        if (age != null && !canPayIn(age)) return BringForward.NIL_CAP
        val cap = limitFor(year).limit.standardMinor
        val transferCap = transferBalanceCap(year)
        return when {
            balanceMinor >= transferCap -> BringForward.NIL_CAP
            balanceMinor >= transferCap - cap -> BringForward.NONE
            balanceMinor >= transferCap - 2 * cap -> BringForward.TWO_YEARS
            else -> BringForward.THREE_YEARS
        }
    }

    /** Under 75, the most that can go in during [year] by bringing forward later years' caps, from the balance's band. */
    fun bringForwardCap(
        year: Int,
        balanceMinor: Long,
        age: Int? = null,
    ): Long = limitFor(year).limit.standardMinor * bringForward(year, balanceMinor, age).years

    /**
     * Whether you can still pay in during a financial year starting in the calendar year you reach [age]: a fund can accept
     * them until 28 days after the end of the month you turn 75. With only a birth year known, the year starting in July of
     * the year you turn 75 stays open, as you may still be 74.
     */
    fun canPayIn(age: Int): Boolean = age <= LAST_AGE
}
