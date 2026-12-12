package app.tandemforactual.data.regions.eu.retirement.occupational

import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.global.retirement.AnnualLimit
import app.tandemforactual.data.regions.global.retirement.RetirementPlan

/** A pension through work in an EU country without its own preset. Rules differ by country, so you enter each year's limit. */
object OccupationalPension : RetirementPlan() {
    override val id = "eu-occupational-pension"
    override val displayName = "Occupational pension"
    override val region = Region.EU
    override val currency = "EUR"
    override val isPension = true
    override val usesLocalCurrency = true
    override val accountKeywords = listOf("Occupational", "Pension fund")
    override val source = "Your country's tax authority"

    override val limits = emptyList<AnnualLimit>()
}
