package app.tandemforactual.data.regions.ca.retirement.rrsp

import app.tandemforactual.data.actual.Day
import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.global.retirement.AnnualLimit
import app.tandemforactual.data.regions.global.retirement.CountedMoney
import app.tandemforactual.data.regions.global.retirement.RetirementPlan

/**
 * The RRSP dollar maximum; a person's own room is 18% of last year's earned income up to this. What an employer pays into
 * your RRSP is a taxable benefit you deduct, so it uses your room too. Contributions in the first 60 days of a year count
 * toward the year before, as they're reported on that year's return, so an RRSP year is named by its tax year.
 */
object Rrsp : RetirementPlan() {
    override val id = "ca-rrsp"
    override val displayName = "RRSP"
    override val region = Region.CA
    override val currency = "CAD"
    override val accountKeywords = listOf("RRSP")
    override val source =
        "CRA MP, DB, RRSP, DPSP, ALDA, TFSA limits; CRA guide T4040, spousal or common-law partner RRSPs; CRA guide T4130, " +
            "employer RRSP contributions (canada.ca)"
    override val counts = CountedMoney.ALL

    /** The CRA money purchase limit by year; a year's RRSP dollar limit is the previous year's money purchase limit. */
    val moneyPurchaseLimits =
        listOf(
            2014 to 2_493_000L,
            2015 to 2_537_000L,
            2016 to 2_601_000L,
            2017 to 2_623_000L,
            2018 to 2_650_000L,
            2019 to 2_723_000L,
            2020 to 2_783_000L,
            2021 to 2_921_000L,
            2022 to 3_078_000L,
            2023 to 3_156_000L,
            2024 to 3_249_000L,
            2025 to 3_381_000L,
            2026 to 3_539_000L,
            2027 to 3_639_000L,
        ).map { (year, amount) -> AnnualLimit(year, amount) }

    override val limits = moneyPurchaseLimits.map { AnnualLimit(it.year + 1, it.standardMinor) }

    /**
     * Your own room for [year]: 18% of last year's earned income up to the dollar limit, less last year's pension adjustment,
     * plus unused room carried forward. Your notice of assessment shows the same figure as your deduction limit.
     */
    fun personalRoom(
        year: Int,
        earnedIncomeMinor: Long,
        pensionAdjustmentMinor: Long,
        carryForwardMinor: Long,
    ): Long =
        (minOf(earnedIncomeMinor * 18 / 100, limitFor(year).limit.standardMinor) - pensionAdjustmentMinor).coerceAtLeast(0) +
            carryForwardMinor

    const val LAST_AGE = 71
    private const val FIRST_DAYS = 60L
    private const val SATURDAY = 6
    private const val SUNDAY = 7

    /**
     * The day after the 60th day of [year], when the RRSP year named [year] starts; a deadline on a weekend moves to the
     * Monday, as CRA's does.
     */
    override fun yearStart(year: Int): Pair<Int, Int> {
        val deadline = Day.of(year.toLong(), 1, 1).plus(FIRST_DAYS - 1)
        val start =
            deadline.plus(
                when (deadline.weekday) {
                    SATURDAY -> 3L
                    SUNDAY -> 2L
                    else -> 1L
                },
            )
        return start.month.toInt() to start.dayOfMonth.toInt()
    }

    /** Whether you can still pay into your own RRSP in a year you reach [age]: until December 31 of the year you turn 71. */
    fun canPayIn(age: Int): Boolean = age <= LAST_AGE
}
