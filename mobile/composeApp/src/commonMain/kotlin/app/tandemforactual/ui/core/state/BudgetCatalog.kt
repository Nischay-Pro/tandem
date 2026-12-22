@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.state
import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.ui.core.BUDGET_ID_FIELD
import app.tandemforactual.ui.core.NAME_FIELD
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.put

internal fun encodeCachedBudgetCatalog(budgets: List<BudgetCatalogItem>): String =
    JsonArray(
        budgets.map { budget ->
            buildJsonObject {
                put(BUDGET_ID_FIELD, budget.budgetId)
                put(NAME_FIELD, budget.name)
                put("isEncrypted", budget.isEncrypted)
            }
        },
    ).toString()

/** The server's [budgets], with the last known names in [previous] of the budgets [saved] here that it no longer lists. */
internal fun rememberBudgetNames(
    previous: String,
    budgets: List<BudgetCatalogItem>,
    saved: Set<String>,
): String {
    val listed = budgets.mapTo(mutableSetOf()) { it.budgetId }
    val unlisted = decodeCachedBudgetCatalog(previous).filter { it.budgetId in saved && it.budgetId !in listed }
    return encodeCachedBudgetCatalog(budgets + unlisted)
}

internal fun decodeCachedBudgetCatalog(value: String): List<BudgetCatalogItem> =
    runCatching {
        Json
            .parseToJsonElement(value)
            .jsonArray
            .mapNotNull { element ->
                val budget = element as? JsonObject ?: return@mapNotNull null
                val budgetId = budget.stringValue(BUDGET_ID_FIELD) ?: return@mapNotNull null
                val name = budget.stringValue(NAME_FIELD) ?: return@mapNotNull null
                val isEncrypted = (budget["isEncrypted"] as? JsonPrimitive)?.booleanOrNull ?: return@mapNotNull null
                BudgetCatalogItem(budgetId, name, isEncrypted)
            }
    }.getOrDefault(emptyList())

internal fun cachedBudgetsWithLocalSnapshots(
    savedCatalog: List<BudgetCatalogItem>,
    localSnapshots: List<BudgetCatalogItem>,
): List<BudgetCatalogItem> =
    localSnapshots.map { localBudget ->
        savedCatalog.firstOrNull { it.budgetId == localBudget.budgetId } ?: localBudget
    }

internal fun budgetChoicesForSelection(
    serverCatalog: List<BudgetCatalogItem>,
    cachedCatalog: List<BudgetCatalogItem>,
    serverCatalogLoaded: Boolean,
): List<BudgetCatalogItem> =
    if (!serverCatalogLoaded) {
        cachedCatalog
    } else {
        serverCatalog + cachedCatalog.filter { cached -> serverCatalog.none { it.budgetId == cached.budgetId } }
    }

/** The name to show when reopening a saved budget: keep the known name rather than the generic "Saved budget" placeholder. */
internal fun cachedBudgetName(
    selectedBudgetId: String,
    selectedBudgetName: String,
    cached: BudgetCatalogItem,
): String = if (cached.budgetId == selectedBudgetId && selectedBudgetName.isNotBlank()) selectedBudgetName else cached.name
