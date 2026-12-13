package app.tandemforactual.data.regions.de.retirement.riester

import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.global.retirement.AnnualLimit
import app.tandemforactual.data.regions.global.retirement.RetirementPlan

/**
 * Riester pension: up to €2,100 a year can be deducted, your own payments and the state allowances together. From 2027 it
 * is €1,800 of your own payments plus the allowance, up to €540 without children.
 */
object Riester : RetirementPlan() {
    override val id = "de-riester"
    override val displayName = "Riester"
    override val region = Region.DE
    override val currency = "EUR"
    override val isPension = true
    override val accountKeywords = listOf("Riester")
    override val source =
        "§ 10a Abs. 1 and 3, § 79 Satz 2 and § 84 EStG; from 2027 as amended by the Altersvorsorgereformgesetz of 26.05.2026, " +
            "BGBl. 2026 I Nr. 156 (gesetze-im-internet.de, rvrecht.deutsche-rentenversicherung.de)"

    override val limits = (2008..2026).map { AnnualLimit(it, 210_000) } + AnnualLimit(2027, 234_000)

    /** What a spouse who is only eligible through you must pay in themselves each year, which also raises your maximum. */
    fun spouseMinimumMinor(year: Int): Long = if (year >= REFORM_YEAR) SPOUSE_MINIMUM_FROM_REFORM else SPOUSE_MINIMUM_BEFORE_REFORM

    /** The year the Altersvorsorgereformgesetz's amounts apply from. */
    private const val REFORM_YEAR = 2027
    private const val SPOUSE_MINIMUM_BEFORE_REFORM = 6_000L
    private const val SPOUSE_MINIMUM_FROM_REFORM = 12_000L
}
