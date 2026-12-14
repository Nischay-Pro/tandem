package app.tandemforactual.data.regions.uk.pension

import app.tandemforactual.data.planning.MONTHS_PER_YEAR
import app.tandemforactual.data.planning.WEEKS_PER_YEAR

/**
 * The new State Pension, for people reaching State Pension age from April 2016. A full record is 35 qualifying years; fewer
 * than 10 gets nothing. Tax years are named by the calendar year they start in.
 */
object UkStatePension {
    const val ID = "uk-state-pension"
    const val FULL_YEARS = 35
    const val MINIMUM_YEARS = 10
    private const val FIRST_AGE = 66
    private const val SECOND_AGE = 67
    private const val THIRD_AGE = 68

    /** The birth years in which State Pension age moves up to the next age, for most of those born in them. */
    private const val FIRST_CHANGE_OVER_YEAR = 1960
    private const val FIRST_CHANGE_OVER_END_YEAR = 1961
    private const val SECOND_CHANGE_OVER_YEAR = 1977
    private const val SECOND_CHANGE_OVER_END_YEAR = 1978

    /** The full weekly rate by tax year, in pence. */
    private val fullWeekly: List<Pair<Int, Long>> =
        listOf(
            2016 to 15_565L,
            2017 to 15_955L,
            2018 to 16_435L,
            2019 to 16_860L,
            2020 to 17_520L,
            2021 to 17_960L,
            2022 to 18_515L,
            2023 to 20_385L,
            2024 to 22_120L,
            2025 to 23_025L,
            2026 to 24_130L,
            2027 to 25_070L,
        )

    fun fullWeeklyIn(year: Int): Long = (fullWeekly.lastOrNull { it.first <= year } ?: fullWeekly.first()).second

    /** A rough weekly amount for [qualifyingYears]: a 35th of the full rate for each year up to 35, and none under 10. */
    fun weekly(
        year: Int,
        qualifyingYears: Int,
    ): Long = if (qualifyingYears < MINIMUM_YEARS) 0 else fullWeeklyIn(year) * minOf(qualifyingYears, FULL_YEARS) / FULL_YEARS

    /** A weekly amount as a monthly one: 52 weeks over 12 months. */
    fun monthly(weeklyMinor: Long): Long = weeklyMinor * WEEKS_PER_YEAR / MONTHS_PER_YEAR

    /**
     * State Pension age in whole years for someone born in [birthYear] from 1954 on: 66, then 67 for those born from 6 March
     * 1961, then 68 for those born from 6 April 1978. Most born in 1960 or 1977 reach it some months after the lower
     * birthday, so with only a year known they get the later age.
     */
    fun age(birthYear: Int): Int =
        when {
            birthYear < FIRST_CHANGE_OVER_YEAR -> FIRST_AGE
            birthYear < SECOND_CHANGE_OVER_YEAR -> SECOND_AGE
            else -> THIRD_AGE
        }

    /** Whether someone born in [birthYear] may reach State Pension age some months before [age] gives. */
    fun inChangeOver(birthYear: Int): Boolean =
        birthYear in FIRST_CHANGE_OVER_YEAR..FIRST_CHANGE_OVER_END_YEAR ||
            birthYear in SECOND_CHANGE_OVER_YEAR..SECOND_CHANGE_OVER_END_YEAR
}
