package app.tandemforactual.data.regions.eu.retirement.personal

import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.global.retirement.AnnualLimit
import app.tandemforactual.data.regions.global.retirement.RetirementPlan

/** A private pension in an EU country without its own preset, such as a PEPP. You enter each year's limit. */
object PrivatePension : RetirementPlan() {
    override val id = "eu-private-pension"
    override val displayName = "Private pension"
    override val region = Region.EU
    override val currency = "EUR"
    override val isPension = true
    override val usesLocalCurrency = true
    override val accountKeywords = listOf("Private pension", "PEPP")
    override val source = "Your country's tax authority"

    override val limits = emptyList<AnnualLimit>()
}
