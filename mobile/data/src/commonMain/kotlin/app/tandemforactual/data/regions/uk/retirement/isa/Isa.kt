package app.tandemforactual.data.regions.uk.retirement.isa

import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.global.retirement.AnnualLimit
import app.tandemforactual.data.regions.global.retirement.RetirementPlan

/** The ISA allowance across all your ISAs in a tax year from April; Lifetime ISA payments count toward it too. */
object Isa : RetirementPlan() {
    override val id = "uk-isa"
    override val displayName = "ISA"
    override val region = Region.UK
    override val currency = "GBP"
    override val isPension = false
    override val accountKeywords = listOf("ISA", "Stocks and shares")
    override val source = "HMRC Individual Savings Accounts; HMRC Cash ISA limit reduction note, £20,000 overall from April 2027 (gov.uk)"
    override val yearStartMonth = 4
    override val yearStartDay = 6

    override val limits = (2017..2027).map { AnnualLimit(it, 2_000_000) }
}
