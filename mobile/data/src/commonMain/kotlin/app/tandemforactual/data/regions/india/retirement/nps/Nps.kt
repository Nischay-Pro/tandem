package app.tandemforactual.data.regions.india.retirement.nps

import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.global.retirement.AnnualLimit
import app.tandemforactual.data.regions.global.retirement.RetirementPlan

/** The extra NPS deduction under section 80CCD(1B), now section 124(3) of the 2025 Act, a financial year from April; old regime only. */
object Nps : RetirementPlan() {
    override val id = "in-nps"
    override val displayName = "NPS (80CCD(1B))"
    override val region = Region.IN
    override val currency = "INR"
    override val isPension = true
    override val accountKeywords = listOf("NPS", "Pension")
    override val yearStartMonth = 4
    override val source =
        "Income-tax Act, 1961 section 80CCD(1B), now section 124(3) of the 2025 Act; old tax regime only (incometaxindia.gov.in)"

    override val limits = (2015..2026).map { AnnualLimit(it, 5_000_000) }
}
