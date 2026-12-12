package app.tandemforactual.data.regions.ca.retirement.dpsp

import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.ca.retirement.rrsp.Rrsp
import app.tandemforactual.data.regions.global.retirement.AnnualLimit
import app.tandemforactual.data.regions.global.retirement.CountedMoney
import app.tandemforactual.data.regions.global.retirement.RetirementPlan

/**
 * A deferred profit sharing plan. Only the employer pays in, up to the lesser of 18% of your pay and half the year's money
 * purchase limit. What goes in lowers next year's RRSP room through a pension adjustment.
 */
object Dpsp : RetirementPlan() {
    override val id = "ca-dpsp"
    override val displayName = "DPSP"
    override val region = Region.CA
    override val currency = "CAD"
    override val isPension = true
    override val accountKeywords = listOf("DPSP", "Deferred profit")
    override val source = "CRA, MP, DB, RRSP, DPSP, ALDA, TFSA limits, YMPE and the YAMPE (canada.ca)"
    override val advanced = true
    override val counts = CountedMoney.EMPLOYER

    override val limits = Rrsp.moneyPurchaseLimits.map { AnnualLimit(it.year, it.standardMinor / 2) }
}
