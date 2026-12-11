package app.tandemforactual.data.regions.au.retirement.nonconcessional

import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.au.retirement.superannuation.AuSuper
import app.tandemforactual.data.regions.global.retirement.AnnualLimit
import app.tandemforactual.data.regions.global.retirement.RetirementPlan

/** Non-concessional (after-tax) super contributions: what you pay in yourself. The cap is four times the concessional cap. */
object AuSuperNonConcessional : RetirementPlan() {
    override val id = "au-super-non-concessional"
    override val displayName = "Super (non-concessional)"
    override val region = Region.AU
    override val currency = "AUD"
    override val accountKeywords = listOf("Super", "Superannuation")
    override val source =
        "${AuSuper.source}; ATO Contributions to your spouse's super; ATO Restrictions on voluntary contributions (ato.gov.au)"
    override val yearStartMonth = 7
    override val advanced = true

    override val limits = AuSuper.limits.map { AnnualLimit(it.year, it.standardMinor * 4) }

    const val LAST_AGE = 75

    /** Under 75, up to three years' caps can be brought forward into one year, depending on your total super balance. */
    fun bringForwardCap(year: Int): Long = limitFor(year).limit.standardMinor * 3

    /**
     * Whether you can still pay in during a financial year starting in the calendar year you reach [age]: a fund can accept
     * them until 28 days after the end of the month you turn 75. With only a birth year known, the year starting in July of
     * the year you turn 75 stays open, as you may still be 74.
     */
    fun canPayIn(age: Int): Boolean = age <= LAST_AGE
}
