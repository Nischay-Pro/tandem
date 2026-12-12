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
        ): AgeCutoff? =
            when {
                age == null -> null
                plan == Tfsa && !Tfsa.accrues(age) -> TFSA_BEFORE_18
                plan == Lisa && age < Lisa.FIRST_AGE -> LISA_BEFORE_18
                plan == Lisa && !Lisa.canPayIn(age) -> LISA_FROM_50
                (plan == Rrsp || plan.sharesRoomWith == Rrsp.id) && !Rrsp.canPayIn(age) -> RRSP_AFTER_71
                plan == Fhsa && age < Fhsa.FIRST_AGE -> FHSA_BEFORE_18
                plan == Fhsa && age > Fhsa.LAST_AGE -> FHSA_AFTER_71
                plan == AuSuperNonConcessional && !AuSuperNonConcessional.canPayIn(age) -> SUPER_AFTER_75
                else -> null
            }
    }
}
