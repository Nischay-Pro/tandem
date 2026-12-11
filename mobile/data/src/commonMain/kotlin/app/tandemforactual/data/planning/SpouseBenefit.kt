package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.global.retirement.MaritalStatus
import app.tandemforactual.data.regions.us.pension.SocialSecurity
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The spouse's monthly Social Security benefit at their full retirement age, from their statement, and optionally their
 * birth year, for working out the spousal benefit. Kept only in Tandem.
 */
data class SpouseBenefit(
    val monthlyMinor: Long,
    val birthYear: Int?,
) {
    fun toJson(): JsonObject = jsonOf(MONTHLY to JsonPrimitive(monthlyMinor), BIRTH_YEAR to birthYear.json())

    companion object {
        const val TYPE = "planning.spouse_benefit"
        const val ID = "spouse_benefit"
        const val MONTHLY = "spouseBenefitMinor"
        const val BIRTH_YEAR = "spouseBirthYear"

        fun fromJson(body: JsonObject): SpouseBenefit? = body.long(MONTHLY)?.let { SpouseBenefit(it, body.int(BIRTH_YEAR)) }
    }
}

/** [estimates] with the spousal part added to Social Security, for a married person whose spouse's benefit is known. */
fun withSpousalTopUp(
    estimates: List<PensionEstimate>,
    spouse: SpouseBenefit?,
    status: MaritalStatus?,
    birthYear: Int?,
): List<PensionEstimate> {
    if (spouse == null || !SocialSecurity.canClaimSpousal(status)) return estimates
    return estimates.map { estimate ->
        if (estimate.pensionId != SocialSecurity.ID) {
            estimate
        } else {
            val benefit = SocialSecurity.spousal(estimate.monthlyMinor, estimate.startAge, birthYear, spouse.monthlyMinor)
            estimate.copy(monthlyMinor = benefit.totalMinor)
        }
    }
}
