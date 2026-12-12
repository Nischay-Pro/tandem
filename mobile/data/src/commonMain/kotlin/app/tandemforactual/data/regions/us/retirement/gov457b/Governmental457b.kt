package app.tandemforactual.data.regions.us.retirement.gov457b

import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.global.retirement.CountedMoney
import app.tandemforactual.data.regions.global.retirement.RetirementPlan
import app.tandemforactual.data.regions.us.retirement.k401.K401

/**
 * A state or local government 457(b) plan. Its deferral limit matches a 401(k)'s but is separate, so both can be filled in the
 * same year. Employer money counts toward it, and the 415(c) cap doesn't apply.
 */
object Governmental457b : RetirementPlan() {
    override val id = "us-457b"
    override val displayName = "457(b)"
    override val region = Region.US
    override val currency = "USD"
    override val isPension = true
    override val accountKeywords = listOf("457")
    override val source = "${K401.source}; IRC 457(b)(2) and 457(e)(15); Treas. Reg. 1.457-2(b)"
    override val advanced = true
    override val counts = CountedMoney.ALL
    override val catchUpAge = 50
    override val superCatchUpAges = 60..63

    override val limits = K401.limits.map { it.copy(combinedMinor = null) }
}
