package app.tandemforactual.data.regions.ca.retirement.rrsp

import app.tandemforactual.data.actual.Day
import app.tandemforactual.data.planning.IsoText
import app.tandemforactual.data.planning.WHOLE_PERCENT
import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.global.retirement.AnnualLimit
import app.tandemforactual.data.regions.global.retirement.CountedMoney
import app.tandemforactual.data.regions.global.retirement.RetirementPlan

/**
 * The RRSP dollar maximum; a person's own room is 18% of last year's earned income up to this. What an employer pays into
 * your RRSP is a taxable benefit you deduct, so it uses your room too. Contributions in the first 60 days of a year can
 * count toward the year before, up to the room it has left.
 */
object Rrsp : RetirementPlan() {
    override val id = "ca-rrsp"
    override val displayName = "RRSP"
    override val region = Region.CA
    override val currency = "CAD"
    override val isPension = true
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
        (minOf(earnedIncomeMinor * EARNED_INCOME_PERCENT / WHOLE_PERCENT, limitFor(year).limit.standardMinor) - pensionAdjustmentMinor)
            .coerceAtLeast(0) +
            carryForwardMinor

    const val LAST_AGE = 71
    private const val FIRST_DAYS = 60L

    /** New room is 18% of the year before's earned income, up to the year's limit. */
    private const val EARNED_INCOME_PERCENT = 18
    private const val SATURDAY = 6
    private const val SUNDAY = 7

    /** The last day of [year] whose deposits can count toward the year before: the 60th day, or the Monday after it on a weekend. */
    fun firstDaysDeadline(year: Int): String {
        val day60 = Day.of(year.toLong(), 1, 1).plus(FIRST_DAYS - 1)
        val deadline =
            day60.plus(
                when (day60.weekday) {
                    SATURDAY -> 2L
                    SUNDAY -> 1L
                    else -> 0L
                },
            )
        return deadline.toString()
    }

    /** Whether a deposit on [isoDate] falls in the first 60 days of its year, so it can count toward the year before. */
    fun inFirstDays(isoDate: String): Boolean = IsoText.date(isoDate) <= firstDaysDeadline(IsoText.year(isoDate))

    /** Whether you can still pay into your own RRSP in a year you reach [age]: until December 31 of the year you turn 71. */
    fun canPayIn(age: Int): Boolean = age <= LAST_AGE
}
