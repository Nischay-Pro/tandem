package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.global.retirement.MaritalStatus
import app.tandemforactual.data.regions.us.pension.SocialSecurity
import app.tandemforactual.data.regions.us.pension.SpousalBenefit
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

/**
 * [estimates] with the spousal part added to Social Security from its start age, for a married person whose spouse's
 * benefit is known. When the spousal part waits for the spouse to reach 62, the start age amount is your own benefit only.
 */
fun withSpousalTopUp(
    estimates: List<PensionEstimate>,
    spouse: SpouseBenefit?,
    status: MaritalStatus?,
    birthYear: Int?,
): List<PensionEstimate> =
    estimates.map { estimate ->
        spousalBenefit(estimate, spouse, status, birthYear)?.let { estimate.copy(monthlyMinor = it.atStartMinor) } ?: estimate
    }

/** Spousal parts that start after your own Social Security, from the age you are when your spouse turns 62, as extra income. */
fun laterSpousalTopUps(
    estimates: List<PensionEstimate>,
    spouse: SpouseBenefit?,
    status: MaritalStatus?,
    birthYear: Int?,
): List<PensionEstimate> =
    estimates.mapNotNull { estimate ->
        spousalBenefit(estimate, spouse, status, birthYear)
            ?.takeIf { it.waitsForSpouse && it.topUpMinor > 0 }
            ?.let { PensionEstimate(estimate.pensionId, it.topUpMinor, it.topUpAge) }
    }

private fun spousalBenefit(
    estimate: PensionEstimate,
    spouse: SpouseBenefit?,
    status: MaritalStatus?,
    birthYear: Int?,
): SpousalBenefit? =
    if (spouse == null || !SocialSecurity.canClaimSpousal(status) || estimate.pensionId != SocialSecurity.ID) {
        null
    } else {
        SocialSecurity.spousal(estimate.monthlyMinor, estimate.startAge, birthYear, spouse.monthlyMinor, spouse.birthYear)
    }
