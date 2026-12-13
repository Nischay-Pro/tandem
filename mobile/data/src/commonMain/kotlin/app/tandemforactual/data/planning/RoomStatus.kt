package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.global.retirement.RetirementPlan
import app.tandemforactual.data.regions.us.retirement.k401.K401

/** What a plan card shows for its room in a year. */
sealed interface RoomStatus {
    /** Room is left, or the limit is used exactly. */
    data object Open : RoomStatus

    /** More went in than the limit allows, by [overMinor]. */
    data class Over(
        val overMinor: Long,
    ) : RoomStatus

    /** No room, from the age reached in the year. */
    data class Cutoff(
        val cutoff: AgeCutoff,
    ) : RoomStatus

    /** No new room: the plan's participation period is over. */
    data object Closed : RoomStatus

    companion object {
        /** [plan]'s status in [year] from its [room]; [payMinor] is the pay a 401(k)'s caps use. */
        fun of(
            plan: RetirementPlan,
            profile: RetirementProfile,
            year: Int,
            room: PlanYearRoom,
            payMinor: Long?,
        ): RoomStatus {
            val cutoff = AgeCutoff.of(plan, profile.ageIn(year))
            val over = overBy(plan, year, room, payMinor)
            return when {
                cutoff != null -> Cutoff(cutoff)
                room.closed -> Closed
                over > 0 -> Over(over)
                else -> Open
            }
        }

        /** How far what counts toward [plan]'s limit goes past [room]'s allowance in [year]; zero when it's within it. */
        fun overBy(
            plan: RetirementPlan,
            year: Int,
            room: PlanYearRoom,
            payMinor: Long?,
        ): Long =
            if (plan == K401) {
                K401.excess(year, room.allowanceMinor, room.yoursMinor, room.employerMinor, payMinor)
            } else {
                (plan.used(room.yoursMinor, room.employerMinor) - room.allowanceMinor).coerceAtLeast(0)
            }
    }
}
