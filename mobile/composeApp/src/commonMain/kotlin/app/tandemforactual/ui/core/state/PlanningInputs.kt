package app.tandemforactual.ui.core.state

import app.tandemforactual.data.planning.GoalSplit
import app.tandemforactual.data.planning.PayoffStrategy
import app.tandemforactual.data.store.isDemoBudgetId
import app.tandemforactual.ui.core.PERCENT
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

internal const val PLANNING_INPUTS_KEY = "planningInputs"

/**
 * What was typed or picked on one budget's planning screens, kept while the app is open so leaving a screen doesn't lose
 * it. An amount is null until the person types one, so its starting figure still follows the budget.
 */
internal data class PlanningInputs(
    val goalMonthly: String? = null,
    val goalSplit: GoalSplit = GoalSplit.PRIORITY,
    val goalOrder: List<String> = emptyList(),
    val debtStrategy: PayoffStrategy = PayoffStrategy.AVALANCHE,
    val debtExtraMinor: Long? = null,
    val whatIfIncomeChangeMinor: Long = 0L,
    val whatIfSpendingChangeMinor: Long = 0L,
    val whatIfToDebtPercent: Long? = null,
    val extraMoney: String? = null,
)

/** The open budget's planning inputs. */
internal val AppState.planningInputs: PlanningInputs get() = planningInputsByBudget[selectedBudgetId] ?: PlanningInputs()

internal fun AppState.updatePlanningInputs(change: PlanningInputs.() -> PlanningInputs) {
    planningInputsByBudget = planningInputsByBudget + (selectedBudgetId to planningInputs.change())
}

internal fun encodePlanningInputs(byBudget: Map<String, PlanningInputs>): String =
    JsonObject(byBudget.mapValues { (_, inputs) -> inputs.toJson() }).toString()

internal fun decodePlanningInputs(saved: String?): Map<String, PlanningInputs> =
    try {
        saved?.let { json -> Json.parseToJsonElement(json).jsonObject.mapValues { (_, value) -> planningInputsFrom(value.jsonObject) } }
    } catch (_: IllegalArgumentException) {
        null
    }.orEmpty()

/** One budget's inputs as the JSON a backup carries. */
internal fun PlanningInputs.toJson() =
    JsonObject(
        mapOf(
            "goalMonthly" to JsonPrimitive(goalMonthly),
            "goalSplit" to JsonPrimitive(goalSplit.name),
            "goalOrder" to JsonArray(goalOrder.map { JsonPrimitive(it) }),
            "debtStrategy" to JsonPrimitive(debtStrategy.name),
            "debtExtra" to JsonPrimitive(debtExtraMinor),
            "whatIfIncome" to JsonPrimitive(whatIfIncomeChangeMinor),
            "whatIfSpending" to JsonPrimitive(whatIfSpendingChangeMinor),
            "whatIfToDebt" to JsonPrimitive(whatIfToDebtPercent),
            "extraMoney" to JsonPrimitive(extraMoney),
        ),
    )

/** The largest amount a typed input can hold, in minor units, so a backup with absurd figures can't overflow a sum. */
private const val MAX_INPUT_MINOR = 100_000_000_000L

/** Inputs read back from a backup's JSON; anything missing stays at its starting value and amounts are held to a sane range. */
internal fun planningInputsFrom(json: JsonObject) =
    PlanningInputs(
        goalMonthly = json.typed("goalMonthly"),
        goalSplit = GoalSplit.entries.firstOrNull { it.name == json.stringValue("goalSplit") } ?: GoalSplit.PRIORITY,
        goalOrder = (json["goalOrder"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull },
        debtStrategy = PayoffStrategy.entries.firstOrNull { it.name == json.stringValue("debtStrategy") } ?: PayoffStrategy.AVALANCHE,
        debtExtraMinor = json.longValue("debtExtra")?.coerceIn(0L, MAX_INPUT_MINOR),
        whatIfIncomeChangeMinor = (json.longValue("whatIfIncome") ?: 0L).coerceIn(-MAX_INPUT_MINOR, MAX_INPUT_MINOR),
        whatIfSpendingChangeMinor = (json.longValue("whatIfSpending") ?: 0L).coerceIn(-MAX_INPUT_MINOR, MAX_INPUT_MINOR),
        whatIfToDebtPercent = json.longValue("whatIfToDebt")?.coerceIn(0L, PERCENT.toLong()),
        extraMoney = json.typed("extraMoney"),
    )

/** Typed text as it was left, so an emptied field stays empty. */
private fun JsonObject.typed(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull

/** The inputs saved for [budgetId], as the JSON a backup carries; null when none were typed. */
internal fun savedPlanningInputsJson(
    saved: String?,
    budgetId: String,
): JsonObject? = decodePlanningInputs(saved)[budgetId]?.toJson()

/** Forgets the inputs typed for a sample that is no longer on this device; a budget's own inputs stay with it. */
internal fun AppState.dropInputsOfRemovedSamples(onDevice: Set<String>) {
    val kept = planningInputsByBudget.filterKeys { !isDemoBudgetId(it) || it in onDevice }
    if (kept.size != planningInputsByBudget.size) planningInputsByBudget = kept
}

/** Puts back the inputs a backup carries as [budgetId]'s, when it has any. */
internal fun AppState.restorePlanningInputs(
    budgetId: String,
    inputs: JsonObject?,
) {
    inputs?.let { planningInputsByBudget = planningInputsByBudget + (budgetId to planningInputsFrom(it)) }
}
