package app.tandemforactual.data.regions.au.retirement.superannuation

import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.global.retirement.AnnualLimit
import app.tandemforactual.data.regions.global.retirement.CountedMoney
import app.tandemforactual.data.regions.global.retirement.RetirementPlan

/**
 * Concessional (before-tax) super contributions: your employer's, including the Super Guarantee and salary sacrifice, and
 * personal contributions you claim a deduction for. The cap is per financial year from July, named by the calendar year it
 * starts in.
 */
object AuSuper : RetirementPlan() {
    override val id = "au-super-concessional"
    override val displayName = "Super (concessional)"
    override val region = Region.AU
    override val currency = "AUD"
    override val isPension = true
    override val accountKeywords = listOf("Super", "Superannuation")
    override val source = "ATO Key superannuation rates and thresholds (ato.gov.au)"
    override val yearStartMonth = 7
    override val counts = CountedMoney.ALL

    override val limits =
        (2017..2020).map { AnnualLimit(it, 2_500_000) } +
            (2021..2023).map { AnnualLimit(it, 2_750_000) } +
            (2024..2025).map { AnnualLimit(it, 3_000_000) } +
            listOf(AnnualLimit(2026, 3_250_000))

    /** The Super Guarantee rate by financial year, in basis points of ordinary time earnings. */
    private val guaranteeRates: List<Pair<Int, Int>> =
        (2014..2020).map { it to 950 } +
            listOf(2021 to 1_000, 2022 to 1_050, 2023 to 1_100, 2024 to 1_150, 2025 to 1_200, 2026 to 1_200)

    fun guaranteeRate(year: Int): Int = (guaranteeRates.lastOrNull { it.first <= year } ?: guaranteeRates.first()).second

    /** Unused cap can only be carried forward with a total super balance under this on the 30 June before the year. */
    const val CARRY_FORWARD_BALANCE_LIMIT = 50_000_000L
    private const val EARLIEST_PRESERVATION_AGE = 55
    private const val LATEST_PRESERVATION_AGE = 60
    private const val LAST_BIRTH_YEAR_AT_EARLIEST_AGE = 1959

    /** Whether a total super balance of [balanceMinor] on the 30 June before a year allows unused cap to be carried in. */
    fun canCarryForward(balanceMinor: Long): Boolean = balanceMinor < CARRY_FORWARD_BALANCE_LIMIT

    /** The cap for [year] plus [carriedMinor] of unused cap from earlier years, as myGov shows it. */
    fun capWithCarryForward(
        year: Int,
        carriedMinor: Long,
    ): Long = limitFor(year).limit.standardMinor + carriedMinor.coerceAtLeast(0)

    /**
     * When super can be reached after retiring, for someone born in [birthYear]: 55 for anyone born before July 1960,
     * rising a year for each year after to 60 for anyone born from July 1964. Births from January to June of a change-over
     * year reach it a year sooner.
     */
    fun preservationAge(birthYear: Int): Int =
        (EARLIEST_PRESERVATION_AGE + birthYear - LAST_BIRTH_YEAR_AT_EARLIEST_AGE).coerceIn(
            EARLIEST_PRESERVATION_AGE,
            LATEST_PRESERVATION_AGE,
        )
}
