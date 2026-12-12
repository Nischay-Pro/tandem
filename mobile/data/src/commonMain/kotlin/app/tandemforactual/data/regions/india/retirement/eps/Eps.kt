package app.tandemforactual.data.regions.india.retirement.eps

import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.global.retirement.AnnualLimit
import app.tandemforactual.data.regions.global.retirement.CountedMoney
import app.tandemforactual.data.regions.global.retirement.RetirementPlan

/**
 * Employees' Pension Scheme: 8.33% of wages up to the wage ceiling, paid from the employer's share alone. The ceiling rose
 * from ₹15,000 to ₹25,000 a month on 17 September 2026, so FY 2026–27 has five months at ₹1,250, September at ₹1,638 for
 * 16 days at ₹15,000 and 14 at ₹25,000, and six months at ₹2,083.
 */
object Eps : RetirementPlan() {
    override val id = "in-eps"
    override val displayName = "EPS"
    override val region = Region.IN
    override val currency = "INR"
    override val isPension = true
    override val accountKeywords = listOf("EPS", "Pension Scheme")
    override val yearStartMonth = 4
    override val source =
        "Employees’ Pension Scheme (epfindia.gov.in); wage ceiling of ₹25,000 a month, Gazette notification S.O. 5109(E) of " +
            "17 September 2026 (Ministry of Labour and Employment, pib.gov.in)"
    override val advanced = true
    override val counts = CountedMoney.EMPLOYER

    override val limits =
        (2015..2025).map { AnnualLimit(it, 1_500_000) } + AnnualLimit(2026, 2_038_600) + AnnualLimit(2027, 2_499_600)
}
