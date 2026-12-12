package app.tandemforactual.data.regions.ca.retirement.rpp

import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.ca.retirement.rrsp.Rrsp
import app.tandemforactual.data.regions.global.retirement.CountedMoney
import app.tandemforactual.data.regions.global.retirement.RetirementPlan

/**
 * A registered pension plan through work. The money purchase limit covers you and your employer together; it is the next
 * year's RRSP dollar limit. What goes in comes back as a pension adjustment that lowers next year's RRSP room.
 */
object Rpp : RetirementPlan() {
    override val id = "ca-rpp"
    override val displayName = "RPP"
    override val region = Region.CA
    override val currency = "CAD"
    override val isPension = true
    override val accountKeywords = listOf("RPP", "Pension plan")
    override val source = "${Rrsp.source}; CRA guide T4084, pension credits for money purchase provisions (canada.ca)"
    override val advanced = true
    override val counts = CountedMoney.ALL

    override val limits = Rrsp.moneyPurchaseLimits
}
