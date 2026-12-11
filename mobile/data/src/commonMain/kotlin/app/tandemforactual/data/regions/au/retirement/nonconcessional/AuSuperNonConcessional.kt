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
    override val source = "${AuSuper.source}; ATO Contributions to your spouse's super (ato.gov.au)"
    override val yearStartMonth = 7
    override val advanced = true

    override val limits = AuSuper.limits.map { AnnualLimit(it.year, it.standardMinor * 4) }

    /** Under 75, up to three years' caps can be brought forward into one year, depending on your total super balance. */
    fun bringForwardCap(year: Int): Long = limitFor(year).limit.standardMinor * 3
}
