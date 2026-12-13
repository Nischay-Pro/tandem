package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.au.retirement.nonconcessional.AuSuperNonConcessional
import app.tandemforactual.data.regions.au.retirement.nonconcessional.BringForward
import app.tandemforactual.data.regions.au.retirement.superannuation.AuSuper
import app.tandemforactual.data.regions.ca.retirement.fhsa.Fhsa
import app.tandemforactual.data.regions.ca.retirement.grouprrsp.GroupRrsp
import app.tandemforactual.data.regions.ca.retirement.rrsp.Rrsp
import app.tandemforactual.data.regions.ca.retirement.tfsa.Tfsa
import app.tandemforactual.data.regions.global.retirement.RetirementPlan
import app.tandemforactual.data.regions.uk.retirement.pension.UkPension
import app.tandemforactual.data.regions.uk.retirement.sipp.Sipp

/** The room rules that depend on the person's own figures rather than a plan's published limit. */
internal object RoomRules {
    fun rrspCounted(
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

    /** Unused TFSA room carried in from the year room was first known, or null to use the year's own limit. */
    fun tfsaCarried(
        plan: RetirementPlan,
        profile: RetirementProfile,
        year: Int,
        years: Map<Int, YearMovements>,
    ): Long? {
        val start = profile.roomStart
        return if (plan != Tfsa || start == null || year in profile.limitOverrides) {
            null
        } else {
            Tfsa.roomLeft(
                year,
                start.year,
                start.amountMinor,
                years.mapValues { Tfsa.used(it.value.ownMinor, it.value.employerMinor) },
                years.mapValues { it.value.withdrawnMinor },
                profile.birthYear,
            )
        }
    }

    /** Whether an FHSA's room comes from its own history: once it's known to be open, or the age has ruled it out. */
    fun fhsaTracked(
        plan: RetirementPlan,
        profile: RetirementProfile,
        year: Int,
        own: Map<Int, Long>,
    ): Boolean =
        plan == Fhsa &&
            year !in profile.limitOverrides &&
            (fhsaOpened(profile, own) != null || AgeCutoff.of(Fhsa, profile.ageIn(year)) != null)

    /** No non-concessional cap at all, because the total super balance is at or over the transfer balance cap. */
    fun nilCap(
        plan: RetirementPlan,
        profile: RetirementProfile,
        year: Int,
        superBalance: Long?,
    ): Boolean =
        year !in profile.limitOverrides &&
            plan == AuSuperNonConcessional &&
            superBalance?.let { AuSuperNonConcessional.bringForward(year, it) } == BringForward.NIL_CAP

    fun fhsaYear(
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
    fun ownAllowance(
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
}
