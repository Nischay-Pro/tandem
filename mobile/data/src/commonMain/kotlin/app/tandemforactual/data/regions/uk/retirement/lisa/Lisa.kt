package app.tandemforactual.data.regions.uk.retirement.lisa

import app.tandemforactual.data.planning.WHOLE_BASIS_POINTS
import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.global.retirement.AnnualLimit
import app.tandemforactual.data.regions.global.retirement.RetirementPlan
import app.tandemforactual.data.regions.uk.retirement.isa.Isa

/**
 * Lifetime ISA: up to £4,000 a tax year, opened from 18 to 39 and paid into until 50. The government adds a 25% bonus;
 * taking money out before 60, other than for a first home, costs 25% of what you take out.
 */
object Lisa : RetirementPlan() {
    override val id = "uk-lisa"
    override val displayName = "Lifetime ISA"
    override val region = Region.UK
    override val currency = "GBP"
    override val isPension = false
    override val accountKeywords = listOf("LISA", "Lifetime ISA")
    override val source = "HMRC Lifetime ISA; HMRC ISA reform 2027 factsheet, Lifetime ISA limit unchanged (gov.uk)"
    override val yearStartMonth = 4
    override val yearStartDay = 6
    override val countsToward = Isa.id

    override val limits = (2017..2027).map { AnnualLimit(it, 400_000) }

    const val BONUS_BASIS_POINTS = 2_500
    const val WITHDRAWAL_CHARGE_BASIS_POINTS = 2_500
    const val FIRST_AGE = 18
    const val LAST_PAYING_IN_AGE = 49

    /** The bonus on [contributedMinor] paid in during [year], on no more than the year's limit. */
    fun bonus(
        year: Int,
        contributedMinor: Long,
    ): Long = contributedMinor.coerceIn(0, limitFor(year).limit.standardMinor) * BONUS_BASIS_POINTS / WHOLE_BASIS_POINTS

    /** What taking out [withdrawnMinor] costs before 60, other than for a first home or terminal illness. */
    fun withdrawalCharge(withdrawnMinor: Long): Long = withdrawnMinor * WITHDRAWAL_CHARGE_BASIS_POINTS / WHOLE_BASIS_POINTS

    /**
     * Whether you can still pay in during a tax year that starts in the calendar year you reach [age]: from 18 until the day
     * before your 50th birthday. With only a birth year known, the year you turn 50 counts as closed.
     */
    fun canPayIn(age: Int): Boolean = age in FIRST_AGE..LAST_PAYING_IN_AGE
}
