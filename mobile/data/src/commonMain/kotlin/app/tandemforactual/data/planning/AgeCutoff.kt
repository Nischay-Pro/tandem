package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.au.retirement.nonconcessional.AuSuperNonConcessional
import app.tandemforactual.data.regions.ca.retirement.fhsa.Fhsa
import app.tandemforactual.data.regions.ca.retirement.rrsp.Rrsp
import app.tandemforactual.data.regions.ca.retirement.tfsa.Tfsa
import app.tandemforactual.data.regions.global.retirement.RetirementPlan
import app.tandemforactual.data.regions.uk.retirement.lisa.Lisa

/** Why a plan has no room in a year, from the age reached in it. */
enum class AgeCutoff {
    TFSA_BEFORE_18,
    LISA_BEFORE_18,
    LISA_FROM_50,
    RRSP_AFTER_71,
    FHSA_BEFORE_18,
    FHSA_AFTER_71,
    SUPER_AFTER_75,
    ;

    companion object {
        /** The cutoff for [plan] in a year you reach [age], or null when you can pay in or the age isn't known. */
        fun of(
            plan: RetirementPlan,
            age: Int?,
        ): AgeCutoff? = age?.let { cutoffAt(plan, it) }

        private fun cutoffAt(
            plan: RetirementPlan,
            age: Int,
        ): AgeCutoff? =
            when (plan) {
                Tfsa -> TFSA_BEFORE_18.takeIf { !Tfsa.accrues(age) }
                Lisa -> lisaCutoff(age)
                Fhsa -> fhsaCutoff(age)
                AuSuperNonConcessional -> SUPER_AFTER_75.takeIf { !AuSuperNonConcessional.canPayIn(age) }
                else -> RRSP_AFTER_71.takeIf { (plan == Rrsp || plan.sharesRoomWith == Rrsp.id) && !Rrsp.canPayIn(age) }
            }

        private fun lisaCutoff(age: Int): AgeCutoff? =
            when {
                age < Lisa.FIRST_AGE -> LISA_BEFORE_18
                !Lisa.canPayIn(age) -> LISA_FROM_50
                else -> null
            }

        private fun fhsaCutoff(age: Int): AgeCutoff? =
            when {
                age < Fhsa.FIRST_AGE -> FHSA_BEFORE_18
                age > Fhsa.LAST_AGE -> FHSA_AFTER_71
                else -> null
            }
    }
}
