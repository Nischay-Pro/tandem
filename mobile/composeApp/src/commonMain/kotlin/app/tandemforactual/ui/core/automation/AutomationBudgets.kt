package app.tandemforactual.ui.core.automation

import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.automation_error_unknown_budget
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/** A budget an automation call may name instead of the open one. */
data class AutomationBudget(
    val id: String,
    val name: String,
    val encrypted: Boolean,
)

/**
 * The budgets the app last listed, kept in the app preferences so Shortcuts can offer them and a call can name one
 * that isn't open. Its changes wait in the outbox until that budget is opened and syncs.
 */
object AutomationBudgets {
    const val PREFERENCE = "automationBudgets"

    fun encode(budgets: List<BudgetCatalogItem>): String =
        JsonArray(
            budgets.map {
                buildJsonObject {
                    put("id", it.budgetId)
                    put("name", it.name)
                    put("encrypted", it.isEncrypted)
                }
            },
        ).toString()

    fun decode(preferences: Map<String, String>): List<AutomationBudget> {
        val array = preferences[PREFERENCE]?.let { runCatching { Json.parseToJsonElement(it) as? JsonArray }.getOrNull() }
        return array.orEmpty().mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null
            val id = (item["id"] as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            AutomationBudget(
                id = id,
                name = (item["name"] as? JsonPrimitive)?.contentOrNull ?: id,
                encrypted = (item["encrypted"] as? JsonPrimitive)?.booleanOrNull == true,
            )
        }
    }

    /** The budget [idOrName] names, by ID or by name ignoring case; a failure says the budget isn't known here. */
    fun find(
        preferences: Map<String, String>,
        idOrName: String,
    ): AutomationBudget {
        val budgets = decode(preferences)
        return budgets.firstOrNull { it.id == idOrName }
            ?: budgets.firstOrNull { it.name.equals(idOrName.trim(), ignoreCase = true) }
            ?: throw AutomationException(AutomationErrorCode.NO_BUDGET, uiText(Res.string.automation_error_unknown_budget, idOrName))
    }
}
