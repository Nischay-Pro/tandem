package app.tandemforactual.data.store

import app.tandemforactual.data.flow.reportTimeFrame
import app.tandemforactual.data.formula.field
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

/** How a crossover card projects monthly expenses from its history, by the `projectionType` Actual saves. */
enum class CrossoverProjection(
    internal val key: String,
) {
    HAMPEL("hampel"),
    MEDIAN("median"),
    MEAN("mean"),
}

/**
 * A crossover card's settings as Actual saves them, with Actual's defaults filled in. [expenseCategoryIds] and
 * [incomeAccountIds] are null when the card hasn't picked any, so every expense category or every account counts.
 * [projection] is null for a projection type Actual doesn't know, which projects no expenses.
 */
data class CrossoverCardMeta(
    val timeFrame: JsonObject,
    val expenseCategoryIds: List<String>?,
    val incomeAccountIds: List<String>?,
    val safeWithdrawalRate: Double,
    val estimatedReturn: Double?,
    val expectedContribution: Double?,
    val projection: CrossoverProjection?,
    val expenseAdjustmentFactor: Double,
    val showHiddenCategories: Boolean,
)

internal fun crossoverCardMeta(meta: JsonObject?): CrossoverCardMeta {
    val saved = meta ?: JsonObject(emptyMap())
    val projection = saved.field("projectionType") ?: CrossoverProjection.HAMPEL.key
    return CrossoverCardMeta(
        timeFrame = reportTimeFrame(saved["timeFrame"] as? JsonObject),
        expenseCategoryIds = ids(saved["expenseCategoryIds"]),
        incomeAccountIds = ids(saved["incomeAccountIds"]),
        safeWithdrawalRate = saved.number("safeWithdrawalRate") ?: DEFAULT_SAFE_WITHDRAWAL_RATE,
        estimatedReturn = saved.number("estimatedReturn"),
        expectedContribution = saved.number("expectedContribution"),
        projection = CrossoverProjection.entries.firstOrNull { it.key == projection },
        expenseAdjustmentFactor = saved.number("expenseAdjustmentFactor") ?: 1.0,
        showHiddenCategories = (saved["showHiddenCategories"] as? JsonPrimitive)?.booleanOrNull == true,
    )
}

private fun ids(saved: JsonElement?): List<String>? = (saved as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }

private fun JsonObject.number(key: String): Double? = (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull

/** Actual's safe withdrawal rate when a card doesn't set one: 4% a year. */
private const val DEFAULT_SAFE_WITHDRAWAL_RATE = 0.04
