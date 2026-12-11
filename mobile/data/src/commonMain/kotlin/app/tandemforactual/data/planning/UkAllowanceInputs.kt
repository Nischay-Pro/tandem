package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.uk.retirement.pension.UkPension
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * What the person entered about their UK annual allowance: threshold and adjusted income for the tax year [year], the tax
 * year the money purchase annual allowance began, and whether their workplace pension uses relief at source. [reliefPayeeIds]
 * are the Actual payees relief-at-source credits come from, null until chosen; [transferPayeeIds] the payees pensions
 * transferred in come from. [reliefStraightAway] is a provider that adds relief with each payment, not when HMRC pays it.
 */
data class UkAllowanceInputs(
    val year: Int,
    val thresholdIncomeMinor: Long? = null,
    val adjustedIncomeMinor: Long? = null,
    val mpaaFrom: Int? = null,
    val reliefAtSource: Boolean = false,
    val reliefPayeeIds: List<String>? = null,
    val transferPayeeIds: List<String> = emptyList(),
    val reliefStraightAway: Boolean = false,
) {
    /** True when the allowance for [year] differs from the published one because of these figures. */
    fun appliesTo(year: Int): Boolean = (year == this.year && thresholdIncomeMinor != null && adjustedIncomeMinor != null) || mpaaIn(year)

    private fun mpaaIn(year: Int): Boolean = mpaaFrom?.let { year >= it } == true

    /** The allowance for [year]: the taper only in the year the incomes are for, and the MPAA from the year it began. */
    fun allowance(year: Int): Long =
        UkPension.annualAllowance(
            year,
            thresholdIncomeMinor.takeIf { year == this.year },
            adjustedIncomeMinor.takeIf { year == this.year },
            mpaaIn(year),
        )

    fun toJson(): JsonObject =
        jsonOf(
            "year" to JsonPrimitive(year),
            "thresholdIncomeMinor" to thresholdIncomeMinor.json(),
            "adjustedIncomeMinor" to adjustedIncomeMinor.json(),
            "mpaaFrom" to mpaaFrom.json(),
            "reliefAtSource" to JsonPrimitive(reliefAtSource),
            "reliefPayeeIds" to (reliefPayeeIds?.let(::ids) ?: JsonNull),
            "transferPayeeIds" to ids(transferPayeeIds),
            "reliefStraightAway" to JsonPrimitive(reliefStraightAway),
        )

    companion object {
        private fun ids(values: List<String>) = JsonArray(values.map(::JsonPrimitive))

        private fun ids(
            body: JsonObject,
            name: String,
        ): List<String>? = (body[name] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }

        fun fromJson(body: JsonObject): UkAllowanceInputs? =
            body.int("year")?.let {
                UkAllowanceInputs(
                    it,
                    body.long("thresholdIncomeMinor"),
                    body.long("adjustedIncomeMinor"),
                    body.int("mpaaFrom"),
                    body.text("reliefAtSource") == "true",
                    ids(body, "reliefPayeeIds"),
                    ids(body, "transferPayeeIds").orEmpty(),
                    body.text("reliefStraightAway") == "true",
                )
            }
    }
}
