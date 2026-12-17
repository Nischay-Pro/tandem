package app.tandemforactual.data.store

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

/** A saved setting Actual writes as one of a few words, such as `"equity-60"`. */
interface MonteCarloChoice {
    /** The word Actual saves. */
    val key: String
}

/** What a pot is invested in, by the `allocationPreset` Actual saves. [OTHER] is a word Actual doesn't know. */
enum class MonteCarloAllocation(
    override val key: String,
) : MonteCarloChoice {
    EQUITY_100("equity-100"),
    EQUITY_80("equity-80"),
    EQUITY_60("equity-60"),
    EQUITY_40("equity-40"),
    CASH("cash"),
    CUSTOM_MIX("custom-mix"),
    CUSTOM("custom"),
    OTHER(""),
}

/** How a year's withdrawal is split across the pots. A word Actual doesn't know splits proportionally, as Actual does. */
enum class MonteCarloStrategy(
    override val key: String,
) : MonteCarloChoice {
    PROPORTIONAL("proportional"),
    SEQUENTIAL("sequential"),
    BEST_PERFORMER("best-performer"),
    TARGET_MIX("target-mix"),
}

/** How each simulated year's returns are drawn. [OTHER] is a word Actual doesn't know. */
enum class MonteCarloReturnModel(
    override val key: String,
) : MonteCarloChoice {
    NORMAL("normal"),
    BOOTSTRAP("historical-bootstrap"),
    BLOCK_BOOTSTRAP("historical-block-bootstrap"),
    SEQUENCE("historical-sequence"),
    OTHER(""),
}

/** How withdrawals and income are taxed. [OTHER] is a word Actual doesn't know. */
enum class MonteCarloTaxModel(
    override val key: String,
) : MonteCarloChoice {
    FLAT("flat"),
    BANDS("bands"),
    OTHER(""),
}

/** The rule that adjusts each year's spending. [OTHER] is a word Actual doesn't know, which adjusts nothing. */
enum class MonteCarloRuleType(
    override val key: String,
) : MonteCarloChoice {
    NONE("none"),
    GUARDRAILS("guardrails"),
    RATCHETING("ratcheting"),
    FLOOR_CEILING("floor-ceiling"),
    BOUNDARIES("boundaries"),
    OTHER(""),
}

/** What a pot is invested in and what it costs, as a pot or one of its later phases saves it. */
data class MonteCarloInvestment(
    val allocation: MonteCarloAllocation,
    val stocks: Double,
    val bonds: Double,
    val cash: Double,
    val mean: Double,
    val stdDev: Double,
    val feeFixed: Double,
    val feeAdjusts: Boolean,
    val feeRate: Double,
)

/** A change to a pot's investment from [fromAge], all at once or [gradual]ly from the phase before. */
data class MonteCarloInvestmentPhase(
    val fromAge: Double,
    val gradual: Boolean,
    val investment: MonteCarloInvestment,
)

/** One invested pot: its balance in minor units, investment, access age, tax and later phases. */
data class MonteCarloPot(
    val id: String,
    val startingBalance: Double,
    val investment: MonteCarloInvestment,
    val accessAge: Double?,
    val accountId: String?,
    val withdrawalTaxRate: Double,
    val taxableFraction: Double,
    val surplus: Boolean,
    val phases: List<MonteCarloInvestmentPhase>,
)

/** Yearly spending in today's money from [fromAge], or from the start when null. */
data class MonteCarloSpendingPhase(
    val fromAge: Double?,
    val annualWithdrawal: Double,
)

/** A yearly payment into a pot between two ages, from outside the plan or out of an income stream. */
data class MonteCarloContribution(
    val potId: String,
    val fromAge: Double?,
    val toAge: Double?,
    val annualAmount: Double,
    val adjustsWithInflation: Boolean,
    val sourceIncomeStreamId: String?,
    val beforeTax: Boolean,
)

/** A yearly income between two ages that pays for spending before the pots do. */
data class MonteCarloIncomeStream(
    val id: String,
    val fromAge: Double?,
    val toAge: Double?,
    val annualAmount: Double,
    val adjustsWithInflation: Boolean,
    val taxRate: Double,
    val taxableFraction: Double,
)

/** A one-off withdrawal of [amount], after its own tax, at [age]. */
data class MonteCarloLumpSum(
    val age: Double,
    val amount: Double,
    val adjustsWithInflation: Boolean,
    val sourcePotId: String?,
    val taxRate: Double,
    val taxableFraction: Double,
)

/** Taxable income from [from] upward taxed at [rate]. */
data class MonteCarloTaxBand(
    val from: Double,
    val rate: Double,
)

/** The spending rule and every rule's settings, as Actual keeps them side by side. */
data class MonteCarloRule(
    val type: MonteCarloRuleType,
    val prosperityTriggerPct: Double,
    val prosperityIncreasePct: Double,
    val preservationTriggerPct: Double,
    val preservationCutPct: Double,
    val balanceThresholdMultiple: Double,
    val consecutiveYears: Double,
    val ratchetIncreasePct: Double,
    val floorPct: Double,
    val ceilingPct: Double,
    val upperRateThreshold: Double,
    val upperCutPct: Double,
    val lowerRateThreshold: Double,
    val lowerIncreasePct: Double,
)

/** A Monte Carlo card's plan as Actual saves it, with Actual's defaults filled in. Amounts are minor units in today's money. */
data class MonteCarloCardMeta(
    val pots: List<MonteCarloPot>,
    val strategy: MonteCarloStrategy,
    val returnModel: MonteCarloReturnModel,
    val blockLength: Double,
    val rule: MonteCarloRule,
    val minimumSpending: Double,
    val spendingPhases: List<MonteCarloSpendingPhase>,
    val contributions: List<MonteCarloContribution>,
    val incomeStreams: List<MonteCarloIncomeStream>,
    val lumpSums: List<MonteCarloLumpSum>,
    val inflationMean: Double?,
    val inflationStdDev: Double,
    val taxModel: MonteCarloTaxModel,
    val taxBands: List<MonteCarloTaxBand>,
    val currentAge: Double,
    val targetAge: Double,
    val simulationCount: Double,
)

internal fun monteCarloCardMeta(meta: JsonObject?): MonteCarloCardMeta {
    val saved = meta ?: JsonObject(emptyMap())
    return MonteCarloCardMeta(
        pots = saved.savedObjects("pots").mapIndexed(::monteCarloPot).ifEmpty { DEFAULT_MONTE_CARLO_POTS },
        strategy = saved.savedChoice("withdrawalStrategy", MonteCarloStrategy.entries, MonteCarloStrategy.PROPORTIONAL),
        returnModel =
            saved.savedChoice(
                "returnModel",
                MonteCarloReturnModel.entries,
                MonteCarloReturnModel.NORMAL,
                MonteCarloReturnModel.OTHER,
            ),
        blockLength = saved.savedNumber("historicalBlockLength") ?: DEFAULT_BLOCK_LENGTH,
        rule = monteCarloRule(saved["withdrawalRule"] as? JsonObject),
        minimumSpending = saved.savedNumber("minimumSpending") ?: 0.0,
        spendingPhases = saved.savedObjects("spendingPhases").map(::monteCarloSpendingPhase).ifEmpty { listOf(DEFAULT_SPENDING_PHASE) },
        contributions = saved.savedObjects("contributions").map(::monteCarloContribution),
        incomeStreams = saved.savedObjects("incomeStreams").mapIndexed(::monteCarloIncomeStream),
        lumpSums = saved.savedObjects("lumpSums").mapNotNull(::monteCarloLumpSum),
        inflationMean = if (saved.containsKey(INFLATION_MEAN)) saved.savedNumber(INFLATION_MEAN) else DEFAULT_INFLATION_MEAN,
        inflationStdDev = saved.savedNumber("inflationStdDev") ?: DEFAULT_INFLATION_STD_DEV,
        taxModel = saved.savedChoice("taxModel", MonteCarloTaxModel.entries, MonteCarloTaxModel.FLAT, MonteCarloTaxModel.OTHER),
        taxBands = saved.savedObjects("taxBands").map(::monteCarloTaxBand).ifEmpty { listOf(MonteCarloTaxBand(0.0, 0.0)) },
        currentAge = saved.savedNumber("currentAge") ?: DEFAULT_CURRENT_AGE,
        targetAge = saved.savedNumber("targetAge") ?: DEFAULT_TARGET_AGE,
        simulationCount = saved.savedNumber("simulationCount") ?: DEFAULT_SIMULATION_COUNT,
    )
}

/** A saved number, or null when it's missing, null or not a number. */
internal fun JsonObject.savedNumber(key: String): Double? = (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull

/** The objects in a saved list; anything else in it reads as an empty object, as Actual's defaults would fill it. */
internal fun JsonObject.savedObjects(key: String): List<JsonObject> =
    (this[key] as? JsonArray).orEmpty().map { it as? JsonObject ?: JsonObject(emptyMap()) }

/** A saved word: [default] when it's missing or null, [other] when Actual doesn't know it. */
internal fun <E : MonteCarloChoice> JsonObject.savedChoice(
    key: String,
    entries: List<E>,
    default: E,
    other: E = default,
): E {
    val saved: JsonElement = this[key] ?: JsonNull
    if (saved == JsonNull) return default
    return entries.firstOrNull { (saved as? JsonPrimitive)?.isString == true && it.key == saved.content } ?: other
}

private const val INFLATION_MEAN = "inflationMean"
private const val DEFAULT_BLOCK_LENGTH = 10.0
private const val DEFAULT_INFLATION_MEAN = 0.025
private const val DEFAULT_INFLATION_STD_DEV = 0.02
private const val DEFAULT_CURRENT_AGE = 60.0
private const val DEFAULT_TARGET_AGE = 90.0
private const val DEFAULT_SIMULATION_COUNT = 5000.0
