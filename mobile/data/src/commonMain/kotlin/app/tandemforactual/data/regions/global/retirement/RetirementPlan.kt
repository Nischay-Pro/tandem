package app.tandemforactual.data.regions.global.retirement

import app.tandemforactual.data.planning.WHOLE_PERCENT
import app.tandemforactual.data.regions.Region

/** One year's contribution limits, in minor units of the plan's currency. */
data class AnnualLimit(
    val year: Int,
    val standardMinor: Long,
    val catchUpMinor: Long = 0,
    /** A higher limit for family coverage, as with an HSA. */
    val familyMinor: Long? = null,
    /** Employee and employer together, as with a 401(k)'s overall cap. */
    val combinedMinor: Long? = null,
    /** An extra catch-up for the ages in [RetirementPlan.superCatchUpAges]. */
    val superCatchUpMinor: Long? = null,
) {
    /** The base limit before catch-ups: the family one when [family] and the plan has one, else the standard one. */
    fun base(family: Boolean): Long = if (family) familyMinor ?: standardMinor else standardMinor
}

/** Which deposits use up a plan's room: your own, your employer's, or both. */
enum class CountedMoney { OWN, EMPLOYER, ALL }

/**
 * Single or married, asked once in retirement setup. In the US it is the tax filing status, where head of household counts
 * as single; elsewhere [MARRIED_SEPARATELY] is a couple assessed separately, as in Germany.
 */
enum class MaritalStatus { SINGLE, MARRIED, MARRIED_SEPARATELY }

/** Why a household's limit differs from one person's published limit. */
enum class LimitReason { HALVED_MARRIED_SEPARATELY, SHARED_WITH_SPOUSE, DOUBLED_MARRIED }

/** The base limit after marital status is applied, and why it changed. */
data class LimitChange(
    val baseMinor: Long,
    val reason: LimitReason,
)

/** The limit that applies in a year, and whether it is that year's published figure or the latest one known. */
data class LimitLookup(
    val limit: AnnualLimit,
    val published: Boolean,
)

/**
 * A tax-advantaged account type in one region. To add one, create `regions/<region>/retirement/<plan>`, extend this class with
 * the published limits by year, and list it in [RetirementPlans]. A new year is one more [AnnualLimit] row.
 */
abstract class RetirementPlan {
    abstract val id: String
    abstract val displayName: String
    abstract val region: Region
    abstract val currency: String

    /** A pension, so money moved from it into a UK pension is a transfer rather than a contribution. */
    abstract val isPension: Boolean

    /**
     * No currency of its own, as for an EU country without a preset, since EU members use different ones: amounts are in the
     * linked account's or the budget's currency, and [currency] is only the euro default.
     */
    open val usesLocalCurrency: Boolean = false

    /** The currency its amounts are in, where [localCurrency] is the linked account's or the budget's. */
    fun currencyIn(localCurrency: String): String = if (usesLocalCurrency) localCurrency else currency

    /**
     * Each of [accountIds]' currency: its own when set in [accountCurrencies], else [budgetCurrency] for a plan without a
     * currency of its own, or this plan's [currency].
     */
    fun accountCurrencies(
        accountIds: List<String>,
        budgetCurrency: String,
        accountCurrencies: Map<String, String>,
    ): Map<String, String> = accountIds.associateWith { accountCurrencies[it] ?: currencyIn(budgetCurrency) }

    /** Where the limits come from, so they can be checked each year. */
    abstract val source: String
    abstract val limits: List<AnnualLimit>

    /** Words in an account's name that suggest it holds this plan, for suggesting the account to map. */
    abstract val accountKeywords: List<String>

    fun matchesAccount(name: String): Boolean = accountKeywords.any { name.contains(it, ignoreCase = true) }

    /** Less common plans, offered behind the advanced options in setup. */
    open val advanced: Boolean = false

    /** Which deposits count against the limit; a UK pension's annual allowance counts your employer's too. */
    open val counts: CountedMoney = CountedMoney.OWN

    /** What uses up room, from your own and your employer's deposits in a year. */
    fun used(
        yoursMinor: Long,
        employerMinor: Long,
    ): Long =
        when (counts) {
            CountedMoney.OWN -> yoursMinor
            CountedMoney.EMPLOYER -> employerMinor
            CountedMoney.ALL -> yoursMinor + employerMinor
        }

    /** No published limits: the person enters each year's limit, as for an EU country without its own preset. */
    val entersOwnLimits: Boolean get() = limits.isEmpty()

    /** Another plan whose yearly room this one uses, as a group RRSP uses the RRSP's. */
    open val sharesRoomWith: String? = null

    /** A wider allowance this plan's payments also use up, as Lifetime ISA payments count toward the ISA allowance. */
    open val countsToward: String? = null

    /** Whether this plan's deposits use up the room of the plan with [planId]. */
    fun usesRoomOf(planId: String): Boolean = sharesRoomWith == planId || countsToward == planId

    /** The month a plan year starts; India's run April to March and are named by the calendar year they start in. */
    open val yearStartMonth: Int = 1

    /** The day of [yearStartMonth] a plan year starts; the UK tax year starts on 6 April. */
    open val yearStartDay: Int = 1

    /** The plan year an ISO date falls in. */
    fun planYear(isoDate: String): Int {
        val year = isoDate.take(4).toInt()
        val month = isoDate.substring(5, 7).toInt()
        val beforeStart = month < yearStartMonth || (month == yearStartMonth && isoDate.substring(8, 10).toInt() < yearStartDay)
        return if (beforeStart) year - 1 else year
    }

    open val catchUpAge: Int? = null
    open val superCatchUpAges: IntRange? = null

    /**
     * That year's limits, or the closest earlier year's when the year isn't published yet, flagged as such. A plan without
     * published limits gets zero, unpublished.
     */
    fun limitFor(year: Int): LimitLookup {
        val sorted = limits.sortedBy { it.year }
        sorted.firstOrNull { it.year == year }?.let { return LimitLookup(it, true) }
        val fallback = sorted.lastOrNull { it.year < year } ?: sorted.firstOrNull() ?: AnnualLimit(year, 0)
        return LimitLookup(fallback, false)
    }

    /** How [status] changes the base limit of [baseMinor]; null when it doesn't. [sharePercent] is your part of a shared limit. */
    protected open fun maritalChange(
        baseMinor: Long,
        family: Boolean,
        status: MaritalStatus,
        sharePercent: Int,
    ): LimitChange? = null

    /** How marital status changes [year]'s base limit, or null when it doesn't or isn't known. */
    fun limitChange(
        year: Int,
        family: Boolean,
        status: MaritalStatus?,
        sharePercent: Int = EVEN_SHARE,
    ): LimitChange? {
        val base = limitFor(year).limit.base(family)
        return status?.let { maritalChange(base, family, it, sharePercent.coerceIn(0, WHOLE_PERCENT)) }
    }

    /** How much one person may put in for [year] at [age], including any catch-up, given their marital [status]. */
    fun allowance(
        year: Int,
        age: Int?,
        family: Boolean = false,
        status: MaritalStatus? = null,
        sharePercent: Int = EVEN_SHARE,
    ): Long {
        val limit = limitFor(year).limit
        val base = limitChange(year, family, status, sharePercent)?.baseMinor ?: limit.base(family)
        val superCatchUp = limit.superCatchUpMinor?.takeIf { age != null && superCatchUpAges?.contains(age) == true }
        val catchUp = superCatchUp ?: limit.catchUpMinor.takeIf { age != null && catchUpAge?.let { age >= it } == true } ?: 0
        return base + catchUp
    }

    /** What's left to contribute this year after [contributedMinor], never below zero. */
    fun room(
        year: Int,
        age: Int?,
        contributedMinor: Long,
        family: Boolean = false,
    ): Long = (allowance(year, age, family) - contributedMinor).coerceAtLeast(0)

    companion object {
        /** A shared limit's default split between spouses: half each. */
        const val EVEN_SHARE = 50
    }
}
