package app.tandemforactual.data.regions.ca.retirement.tfsa

import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.global.retirement.AnnualLimit
import app.tandemforactual.data.regions.global.retirement.CountedMoney
import app.tandemforactual.data.regions.global.retirement.RetirementPlan

/**
 * The yearly TFSA dollar limit; unused room carries forward. What an employer pays into a group TFSA is a taxable benefit
 * paid into your own TFSA, so it uses your room like your own deposits.
 */
object Tfsa : RetirementPlan() {
    override val id = "ca-tfsa"
    override val displayName = "TFSA"
    override val region = Region.CA
    override val currency = "CAD"
    override val isPension = false
    override val accountKeywords = listOf("TFSA")
    override val source =
        "CRA TFSA dollar limit; CRA TFSA contribution room; CRA guide T4130, employer contributions to TFSAs (canada.ca)"
    override val counts = CountedMoney.ALL

    override val limits =
        listOf(
            2009 to 500_000L,
            2010 to 500_000L,
            2011 to 500_000L,
            2012 to 500_000L,
            2013 to 550_000L,
            2014 to 550_000L,
            2015 to 1_000_000L,
            2016 to 550_000L,
            2017 to 550_000L,
            2018 to 550_000L,
            2019 to 600_000L,
            2020 to 600_000L,
            2021 to 600_000L,
            2022 to 600_000L,
            2023 to 650_000L,
            2024 to 700_000L,
            2025 to 700_000L,
            2026 to 700_000L,
            2027 to 750_000L,
        ).map { (year, amount) -> AnnualLimit(year, amount) }

    const val FIRST_AGE = 18

    /** Whether a year you reach [age] adds room: from the year you turn 18. */
    fun accrues(age: Int?): Boolean = age == null || age >= FIRST_AGE

    /**
     * Room left in [year], rolled forward from [startRoomMinor], the room CRA shows for January 1 of [startYear]: each new
     * year adds its dollar limit, from the year you turn 18 when [birthYear] is known, and gives back the previous year's
     * withdrawals, and contributions use it up. Negative means over-contributed. Null for a year before [startYear].
     */
    fun roomLeft(
        year: Int,
        startYear: Int,
        startRoomMinor: Long,
        contributedByYear: Map<Int, Long>,
        withdrawnByYear: Map<Int, Long>,
        birthYear: Int?,
    ): Long? {
        if (year < startYear) return null
        var room = startRoomMinor
        for (y in startYear until year) {
            val added = if (accrues(birthYear?.let { y + 1 - it })) limitFor(y + 1).limit.standardMinor else 0L
            room += (withdrawnByYear[y] ?: 0) - (contributedByYear[y] ?: 0) + added
        }
        return room - (contributedByYear[year] ?: 0)
    }
}
