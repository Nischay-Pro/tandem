package app.tandemforactual.data.regions.us.pension

import app.tandemforactual.data.planning.MONTHS_PER_YEAR
import app.tandemforactual.data.regions.global.retirement.MaritalStatus

/** Why the spousal part is what it is at the chosen start age. */
enum class SpousalReason { OWN_IS_LARGER, REDUCED_EARLY, FULL_AT_FULL_AGE, NO_CREDITS_AFTER_FULL_AGE }

/**
 * The monthly Social Security amount from a start age: the person's own benefit, then the spousal part that tops it up from
 * [topUpAge], which is later than [startAge] when the spouse isn't 62 yet.
 */
data class SpousalBenefit(
    val ownMinor: Long,
    val topUpMinor: Long,
    val halfSpouseMinor: Long,
    val fullAgeMonths: Int,
    val monthsEarly: Int,
    val reason: SpousalReason,
    val startAge: Int,
    val topUpAge: Int,
) {
    /** Whether the spousal part waits for the spouse to reach 62, after your own benefit starts. */
    val waitsForSpouse: Boolean get() = topUpAge > startAge

    /** What you get a month from your start age: your own benefit, plus the spousal part unless it starts later. */
    val atStartMinor: Long get() = if (waitsForSpouse) ownMinor else ownMinor + topUpMinor

    /** What you get a month once the spousal part has started. */
    val totalMinor: Long get() = ownMinor + topUpMinor
}

/**
 * Social Security retirement and spousal benefit rules, as published by the SSA:
 * - full retirement age by birth year: https://www.ssa.gov/benefits/retirement/planner/agereduction.html
 * - early reduction and delayed credits for your own benefit: https://www.ssa.gov/oact/quickcalc/early_late.html
 * - spousal benefit, up to half the spouse's benefit at full retirement age, 25/36 of 1% less for each of the first 36
 *   months early and 5/12 of 1% for each month beyond, with no delayed credits: https://www.ssa.gov/oact/quickcalc/spouse.html
 * - your own benefit is paid first and the spousal part only makes up the difference; the spouse must have filed:
 *   https://www.ssa.gov/benefits/retirement/planner/applying7.html
 * - delayed credits on your own benefit are taken off the spousal part, so they only raise the total once they pass it:
 *   https://secure.ssa.gov/poms.nsf/lnx/0300615694
 *
 * Factors are in 3600ths, so every published rate is a whole number: 5/9 of 1% a month is 20, 25/36 of 1% is 25, 5/12 of
 * 1% is 15 and the 8% a year delayed credit is 24 a month.
 */
object SocialSecurity {
    const val ID = "us-social-security"
    const val EARLIEST_AGE = 62
    const val LATEST_AGE = 70
    private const val SCALE = 3600
    private const val OWN_FIRST_RATE = 20
    private const val SPOUSAL_FIRST_RATE = 25
    private const val LATER_RATE = 15
    private const val DELAYED_RATE = 24
    private const val FIRST_MONTHS = 36
    private const val MONTHS_PER_YEAR = 12
    private const val FULL_AGE_UP_TO_1937 = 65 * MONTHS_PER_YEAR
    private const val FULL_AGE_1943_TO_1954 = 66 * MONTHS_PER_YEAR
    private const val FULL_AGE_FROM_1960 = 67 * MONTHS_PER_YEAR
    private const val LAST_YEAR_AT_65 = 1937
    private const val LAST_YEAR_RISING_TO_66 = 1942
    private const val LAST_YEAR_AT_66 = 1954
    private const val LAST_YEAR_RISING_TO_67 = 1959
    private const val MONTHS_ADDED_PER_BIRTH_YEAR = 2

    /** Married people, filing jointly or separately, can both claim on their spouse's record. */
    fun canClaimSpousal(status: MaritalStatus?): Boolean = status == MaritalStatus.MARRIED || status == MaritalStatus.MARRIED_SEPARATELY

    /**
     * Full retirement age in months: 65 up to 1937, two months more a year for 1938 to 1942, 66 for 1943 to 1954, two months
     * more a year for 1955 to 1959, and 67 from 1960.
     */
    fun fullAgeMonths(birthYear: Int?): Int =
        when {
            birthYear == null -> FULL_AGE_FROM_1960
            birthYear <= LAST_YEAR_AT_65 -> FULL_AGE_UP_TO_1937
            birthYear <= LAST_YEAR_RISING_TO_66 -> FULL_AGE_UP_TO_1937 + (birthYear - LAST_YEAR_AT_65) * MONTHS_ADDED_PER_BIRTH_YEAR
            birthYear <= LAST_YEAR_AT_66 -> FULL_AGE_1943_TO_1954
            birthYear <= LAST_YEAR_RISING_TO_67 -> FULL_AGE_1943_TO_1954 + (birthYear - LAST_YEAR_AT_66) * MONTHS_ADDED_PER_BIRTH_YEAR
            else -> FULL_AGE_FROM_1960
        }

    /** Full retirement age as a whole start age: rounded up to the first birthday at or after it. */
    fun fullAgeYears(birthYear: Int?): Int = (fullAgeMonths(birthYear) + MONTHS_PER_YEAR - 1) / MONTHS_PER_YEAR

    /** Your own benefit at [claimMonths] of age as 3600ths of your benefit at full retirement age. */
    fun ownFactor(
        claimMonths: Int,
        fullAgeMonths: Int,
    ): Int {
        val early = fullAgeMonths - claimMonths
        return if (early > 0) {
            SCALE - earlyReduction(early, OWN_FIRST_RATE)
        } else {
            SCALE + DELAYED_RATE * minOf(-early, LATEST_AGE * MONTHS_PER_YEAR - fullAgeMonths)
        }
    }

    /** The spousal benefit at [claimMonths] of age as 3600ths of the full spousal amount; it never grows past full age. */
    fun spousalFactor(
        claimMonths: Int,
        fullAgeMonths: Int,
    ): Int = SCALE - earlyReduction((fullAgeMonths - claimMonths).coerceAtLeast(0), SPOUSAL_FIRST_RATE)

    private fun earlyReduction(
        months: Int,
        firstRate: Int,
    ): Int = minOf(months, FIRST_MONTHS) * firstRate + (months - FIRST_MONTHS).coerceAtLeast(0) * LATER_RATE

    /**
     * The monthly amount from [startAge] for someone born in [birthYear] whose own benefit then is [ownMinor] and whose
     * spouse, born in [spouseBirthYear], gets [spouseMinor] at full retirement age. The excess of half the spouse's benefit
     * over your own benefit at full retirement age is added on top, reduced for your age when it starts, less any delayed
     * credits in your own benefit. It starts once the spouse can file, from 62, so it may start some years after your own.
     */
    fun spousal(
        ownMinor: Long,
        startAge: Int,
        birthYear: Int?,
        spouseMinor: Long,
        spouseBirthYear: Int?,
    ): SpousalBenefit {
        val fullAge = fullAgeMonths(birthYear)
        val claim = startAge.coerceIn(EARLIEST_AGE, LATEST_AGE) * MONTHS_PER_YEAR
        val ownAtFullAge = ownMinor * SCALE / ownFactor(claim, fullAge)
        val half = spouseMinor / 2
        val excess = (half - ownAtFullAge).coerceAtLeast(0)
        val spouseAge = spouseAgeAt(startAge, birthYear, spouseBirthYear) ?: EARLIEST_AGE
        val topUpAge = startAge + (EARLIEST_AGE - spouseAge).coerceAtLeast(0)
        val topUpClaim = maxOf(claim, topUpAge * MONTHS_PER_YEAR)
        val early = (fullAge - topUpClaim).coerceAtLeast(0)
        val reason =
            when {
                excess == 0L -> SpousalReason.OWN_IS_LARGER
                early > 0 -> SpousalReason.REDUCED_EARLY
                claim > fullAge -> SpousalReason.NO_CREDITS_AFTER_FULL_AGE
                else -> SpousalReason.FULL_AT_FULL_AGE
            }
        val credits = (ownMinor - ownAtFullAge).coerceAtLeast(0)
        val topUp = (excess * spousalFactor(topUpClaim, fullAge) / SCALE - credits).coerceAtLeast(0)
        return SpousalBenefit(ownMinor, topUp, half, fullAge, early, reason, startAge, topUpAge)
    }

    /** The spouse's age in the year you reach [startAge], when both birth years are known. */
    fun spouseAgeAt(
        startAge: Int,
        birthYear: Int?,
        spouseBirthYear: Int?,
    ): Int? = if (birthYear == null || spouseBirthYear == null) null else startAge + birthYear - spouseBirthYear
}
