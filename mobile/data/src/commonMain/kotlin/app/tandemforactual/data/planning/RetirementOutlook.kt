package app.tandemforactual.data.planning

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The assumptions behind the retirement simulation, kept only in Tandem's planning records. Amounts are yearly, in today's
 * money and the budget's currency; rates are in basis points a year.
 */
data class RetirementOutlook(
    val retirementAge: Int,
    val targetAge: Int,
    val yearlySpendingMinor: Long,
    val yearlyContributionMinor: Long,
    val returnBasisPoints: Int,
    val volatilityBasisPoints: Int,
    val inflationBasisPoints: Int,
) {
    fun toJson(): JsonObject =
        jsonOf(
            "retirementAge" to JsonPrimitive(retirementAge),
            "targetAge" to JsonPrimitive(targetAge),
            "yearlySpendingMinor" to JsonPrimitive(yearlySpendingMinor),
            "yearlyContributionMinor" to JsonPrimitive(yearlyContributionMinor),
            "returnBasisPoints" to JsonPrimitive(returnBasisPoints),
            "volatilityBasisPoints" to JsonPrimitive(volatilityBasisPoints),
            "inflationBasisPoints" to JsonPrimitive(inflationBasisPoints),
        )

    /** The scenario to simulate for someone [currentAge] with [savingsMinor] saved and [incomes] to come. */
    fun scenario(
        currentAge: Int,
        savingsMinor: Long,
        incomes: List<RetirementIncome>,
    ) = RetirementScenario(
        currentAge,
        retirementAge,
        targetAge,
        savingsMinor,
        yearlyContributionMinor,
        yearlySpendingMinor,
        incomes,
        returnBasisPoints,
        volatilityBasisPoints,
        inflationBasisPoints,
    )

    companion object {
        const val TYPE = "planning.retirement_outlook"
        const val ID = "outlook"
        const val DEFAULT_RETIREMENT_AGE = 65
        const val DEFAULT_TARGET_AGE = 95
        const val DEFAULT_RETURN_BASIS_POINTS = 600
        const val DEFAULT_VOLATILITY_BASIS_POINTS = 1_200
        const val DEFAULT_INFLATION_BASIS_POINTS = 250

        fun fromJson(body: JsonObject): RetirementOutlook? {
            val retirementAge = body.int("retirementAge") ?: return null
            val targetAge = body.int("targetAge") ?: return null
            val spending = body.long("yearlySpendingMinor") ?: return null
            return RetirementOutlook(
                retirementAge,
                targetAge,
                spending,
                body.long("yearlyContributionMinor") ?: 0,
                body.int("returnBasisPoints") ?: DEFAULT_RETURN_BASIS_POINTS,
                body.int("volatilityBasisPoints") ?: DEFAULT_VOLATILITY_BASIS_POINTS,
                body.int("inflationBasisPoints") ?: DEFAULT_INFLATION_BASIS_POINTS,
            )
        }
    }
}
