package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.au.retirement.nonconcessional.AuSuperNonConcessional
import app.tandemforactual.data.regions.au.retirement.nonconcessional.BringForward
import app.tandemforactual.data.regions.au.retirement.superannuation.AuSuper
import app.tandemforactual.data.regions.ca.retirement.dpsp.Dpsp
import app.tandemforactual.data.regions.ca.retirement.fhsa.Fhsa
import app.tandemforactual.data.regions.ca.retirement.grouprrsp.GroupRrsp
import app.tandemforactual.data.regions.ca.retirement.rrsp.Rrsp
import app.tandemforactual.data.regions.ca.retirement.tfsa.Tfsa
import app.tandemforactual.data.regions.global.retirement.MaritalStatus
import app.tandemforactual.data.regions.global.retirement.RetirementPlan
import app.tandemforactual.data.regions.india.retirement.eps.Eps
import app.tandemforactual.data.regions.uk.retirement.lisa.Lisa
import app.tandemforactual.data.regions.uk.retirement.pension.UkPension
import app.tandemforactual.data.regions.uk.retirement.sipp.Sipp
import app.tandemforactual.data.regions.us.retirement.k401.K401

/** Where a plan stands in one of its years. */
data class PlanYearRoom(
    val allowanceMinor: Long,
    val yoursMinor: Long,
    val employerMinor: Long,
    val roomMinor: Long,
    /** The allowance comes from the person's own figures, such as unused room carried in from earlier years. */
    val carriesForward: Boolean = false,
    /** No new room: the plan's participation period is over, such as an FHSA after its 15th anniversary. */
    val closed: Boolean = false,
)

/** Which salary a 401(k)'s cap on everything paid in uses: the one entered with the match, or the yearly salary. */
enum class PaySource { MATCH, YEARLY }

/** Pay of [minor] from [source]. */
data class PlanPay(
    val minor: Long,
    val source: PaySource,
)

/** Works out a plan's room for a year from the person's entries and the linked accounts' movements. */
object RetirementRoom {
    /** Adds up several accounts' yearly totals, for plans that share one room. */
    fun merge(accounts: List<Map<Int, YearMovements>>): Map<Int, YearMovements> =
        accounts.flatMap { it.entries }.groupBy({ it.key }, { it.value }).mapValues { (_, list) ->
            list.reduce { a, b ->
                YearMovements(
                    a.ownMinor + b.ownMinor,
                    a.employerMinor + b.employerMinor,
                    a.growthMinor + b.growthMinor,
                    a.rolloverMinor + b.rolloverMinor,
                    a.withdrawnMinor + b.withdrawnMinor,
                    a.firstDaysOwnMinor + b.firstDaysOwnMinor,
                    a.firstDaysEmployerMinor + b.firstDaysEmployerMinor,
                )
            }
        }

    /** Your part and the employer's: only the employer pays into EPS or a DPSP, so all of it is theirs. */
    internal fun split(
        plan: RetirementPlan,
        totals: YearMovements,
    ): Pair<Long, Long> =
        if (plan == Eps || plan == Dpsp) 0L to totals.ownMinor + totals.employerMinor else totals.ownMinor to totals.employerMinor

    /**
     * Your part and the employer's as [plan]'s cap counts them. With [superYear], personal super contributions you claim a
     * deduction for are concessional: they count toward the concessional cap as your part. The non-concessional cap counts
     * the personal contributions in its own accounts, but no more than your unclaimed personal contributions across every
     * super account.
     */
    internal fun capped(
        plan: RetirementPlan,
        totals: YearMovements,
        superYear: SuperYear?,
    ): Pair<Long, Long> =
        when (plan) {
            AuSuper -> (superYear?.claimedMinor ?: 0L) to totals.employerMinor
            AuSuperNonConcessional -> nonConcessional(totals.ownMinor, superYear) to totals.employerMinor
            else -> split(plan, totals)
        }

    private fun nonConcessional(
        own: Long,
        superYear: SuperYear?,
    ): Long = (superYear?.let { minOf(own, it.personalMinor - it.claimedMinor) } ?: own).coerceAtLeast(0L)

    /**
     * [currentYear] is the plan year today falls in; RRSP notice figures for a later year are ignored.
     * [status] is the marital status set in retirement setup. [yearlySalary] is the yearly salary entered for the savings rate.
     * RRSP deposits in a year's first 60 days count toward the year before while its room lasts; without notice figures or a
     * limit entered for that year, its room isn't known and they stay in the year they were made. [superYear] is an
     * Australian [year]'s total super balance and deduction claim, which set the non-concessional cap, whether unused
     * concessional cap carries forward, and how personal contributions split between the caps.
     */
    fun forYear(
        plan: RetirementPlan,
        profile: RetirementProfile,
        year: Int,
        years: Map<Int, YearMovements>,
        currentYear: Int,
        status: MaritalStatus? = null,
        yearlySalary: Salary? = null,
        superYear: SuperYear? = null,
    ): PlanYearRoom {
        val counted = if (plan == Rrsp || plan == GroupRrsp) rrspCounted(plan, profile, years, currentYear) else years
        return roomFor(plan, profile, year, counted, currentYear, status, yearlySalary, superYear)
    }

    /**
     * What went into an RRSP in [year]'s first 60 days that counts toward [year] itself rather than the year before, because
     * the year before had no room left for it or its room isn't known. CRA still lists these deposits on the year before's
     * notice as unused contributions when they weren't deducted.
     */
    fun rrspFirstDaysKept(
        plan: RetirementPlan,
        profile: RetirementProfile,
        year: Int,
        years: Map<Int, YearMovements>,
        currentYear: Int,
    ): Long {
        val made = years[year] ?: return 0L
        val counted = rrspCounted(plan, profile, years.filterKeys { it <= year }, currentYear).getValue(year)
        val moved = made.ownMinor + made.employerMinor - counted.ownMinor - counted.employerMinor
        return made.firstDaysOwnMinor + made.firstDaysEmployerMinor - moved
    }

    private fun rrspCounted(
        plan: RetirementPlan,
        profile: RetirementProfile,
        years: Map<Int, YearMovements>,
        currentYear: Int,
    ): Map<Int, YearMovements> =
        RrspFirstDays.attribute(
            plan,
            years,
            { ownAllowance(plan, profile, it, currentYear, null) ?: profile.limitOverrides[it] ?: 0L },
            { AgeCutoff.of(plan, profile.ageIn(it)) != null },
        )

    private fun roomFor(
        plan: RetirementPlan,
        profile: RetirementProfile,
        year: Int,
        years: Map<Int, YearMovements>,
        currentYear: Int,
        status: MaritalStatus?,
        yearlySalary: Salary?,
        superYear: SuperYear?,
    ): PlanYearRoom {
        val totals = years[year] ?: YearMovements()
        val (yours, employer) = capped(plan, totals, superYear)
        val superBalance = superYear?.balance?.minor
        val own = years.mapValues { it.value.ownMinor }
        val start = profile.roomStart
        val carried =
            when {
                year in profile.limitOverrides -> {
                    null
                }

                plan == Tfsa && start != null -> {
                    Tfsa.roomLeft(
                        year,
                        start.year,
                        start.amountMinor,
                        years.mapValues { Tfsa.used(it.value.ownMinor, it.value.employerMinor) },
                        years.mapValues { it.value.withdrawnMinor },
                        profile.birthYear,
                    )
                }

                plan == Fhsa && (fhsaOpened(profile, own) != null || AgeCutoff.of(Fhsa, profile.ageIn(year)) != null) -> {
                    return fhsaYear(profile, year, own, yours, employer)
                }

                else -> {
                    null
                }
            }
        if (carried != null) {
            return PlanYearRoom(carried + plan.used(yours, employer), yours, employer, carried.coerceAtLeast(0), carriesForward = true)
        }
        val ownAllowance = ownAllowance(plan, profile, year, currentYear, superBalance)
        val nilCap =
            year !in profile.limitOverrides &&
                plan == AuSuperNonConcessional &&
                superBalance?.let { AuSuperNonConcessional.bringForward(year, it) } == BringForward.NIL_CAP
        val allowance = if (nilCap) 0L else ownAllowance ?: profile.allowance(plan, year, status)
        val room =
            when {
                plan == K401 -> K401.roomLeft(year, allowance, yours, employer, k401Pay(profile, yearlySalary)?.minor)
                plan == Lisa && profile.ageIn(year)?.let(Lisa::canPayIn) == false -> 0
                AgeCutoff.of(plan, profile.ageIn(year)) != null -> 0
                else -> allowance - plan.used(yours, employer)
            }
        return PlanYearRoom(allowance, yours, employer, room.coerceAtLeast(0), carriesForward = ownAllowance != null)
    }

    private fun fhsaYear(
        profile: RetirementProfile,
        year: Int,
        own: Map<Int, Long>,
        yours: Long,
        employer: Long,
    ): PlanYearRoom {
        val start = profile.roomStart
        val before = profile.fhsaContributedBefore
        val opened = fhsaOpened(profile, own)?.takeIf { Fhsa.canPayIn(year, it, profile.ageIn(year)) }
        val left =
            opened?.let {
                Fhsa.roomLeft(year, it, own, start?.year, start?.amountMinor, before?.let { b -> b.year to b.amountMinor })
            } ?: -yours
        return PlanYearRoom(left + yours, yours, employer, left.coerceAtLeast(0), carriesForward = true, closed = opened == null)
    }

    /**
     * The year the first FHSA was opened: the one entered, or the first year with a deposit or a CRA figure when that's
     * earlier. Null when none is known.
     */
    private fun fhsaOpened(
        profile: RetirementProfile,
        own: Map<Int, Long>,
    ): Int? =
        listOfNotNull(profile.fhsaOpenedYear, own.keys.minOrNull(), profile.roomStart?.year, profile.fhsaContributedBefore?.year)
            .minOrNull()

    /**
     * The allowance worked out from the person's own figures: RRSP room from the notice of assessment for [currentYear], for
     * an RRSP or a Group RRSP set up without one, a UK taper or MPAA, or a super cap with unused cap carried forward, unless
     * [superBalance] is too high for it. Null to use the published limit.
     */
    private fun ownAllowance(
        plan: RetirementPlan,
        profile: RetirementProfile,
        year: Int,
        currentYear: Int,
        superBalance: Long?,
    ): Long? {
        if (year in profile.limitOverrides) return null
        val start = profile.roomStart?.takeIf { it.year == year && superBalance?.let(AuSuper::canCarryForward) != false }
        return when (plan) {
            Rrsp, GroupRrsp -> profile.rrspRoom(year)?.takeIf { year <= currentYear }
            UkPension, Sipp -> profile.ukAllowance?.takeIf { it.appliesTo(year) }?.allowance(year)
            AuSuper -> start?.let { AuSuper.capWithCarryForward(year, it.amountMinor) }
            else -> null
        }
    }

    /** Pay for a 401(k)'s 415(c) cap: the salary entered with the match, else [yearlySalary] when it's in dollars. */
    fun k401Pay(
        profile: RetirementProfile,
        yearlySalary: Salary?,
    ): PlanPay? =
        profile.salaryMinor?.let { PlanPay(it, PaySource.MATCH) }
            ?: yearlySalary?.takeIf { it.currency == K401.currency }?.let { PlanPay(it.minor, PaySource.YEARLY) }

    /**
     * [room] for a plan whose payments also count toward [shared]'s allowance, such as a Lifetime ISA's toward the ISA
     * allowance: no more than what's left of [shared], and never below zero, since an excess there belongs to [shared].
     */
    fun within(
        room: PlanYearRoom,
        shared: PlanYearRoom?,
    ): PlanYearRoom = if (shared == null) room else room.copy(roomMinor = minOf(room.roomMinor, shared.roomMinor).coerceAtLeast(0))

    /**
     * What [plan]'s bar shows as used of [room]'s allowance. A 401(k) also runs out of room when the overall cap is reached,
     * such as through the employer's match, so its bar is the allowance less the room left.
     */
    fun barUsed(
        plan: RetirementPlan,
        room: PlanYearRoom,
    ): Long = if (plan == K401) room.allowanceMinor - room.roomMinor else plan.used(room.yoursMinor, room.employerMinor)

    /** All employer money put in up to the end of [throughYear], which vesting applies to as a whole. */
    fun employerThrough(
        years: Map<Int, YearMovements>,
        throughYear: Int,
    ): Long = years.filterKeys { it <= throughYear }.values.sumOf { it.employerMinor }
}
