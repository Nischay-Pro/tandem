package app.tandemforactual.data.regions.de.retirement.riester

import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.global.retirement.AnnualLimit
import app.tandemforactual.data.regions.global.retirement.RetirementPlan

/** Riester pension: up to €2,100 a year can be deducted, your own payments and the state allowances together. */
object Riester : RetirementPlan() {
    override val id = "de-riester"
    override val displayName = "Riester"
    override val region = Region.DE
    override val currency = "EUR"
    override val accountKeywords = listOf("Riester")
    override val source = "§ 10a Abs. 3 and § 79 Satz 2 EStG, indirect eligibility of a spouse (gesetze-im-internet.de)"

    override val limits = (2008..2026).map { AnnualLimit(it, 210_000) }
}
