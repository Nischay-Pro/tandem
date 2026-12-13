package app.tandemforactual.ui.feature.budget

import app.tandemforactual.ui.core.AMOUNT_MINOR_FIELD
import app.tandemforactual.ui.core.ASSIGNMENTS_FIELD
import app.tandemforactual.ui.core.BUDGET_ID_FIELD
import app.tandemforactual.ui.core.CATEGORY_ID_FIELD
import app.tandemforactual.ui.core.NAME_FIELD
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

internal data class BudgetTemplate(
    val budgetId: String,
    val name: String,
    val assignments: List<Pair<String, Long>>,
)

internal fun encodeBudgetTemplates(templates: List<BudgetTemplate>): String =
    JsonArray(
        templates.takeLast(40).map { template ->
            buildJsonObject {
                put(BUDGET_ID_FIELD, template.budgetId)
                put(NAME_FIELD, template.name.take(60))
                put(
                    ASSIGNMENTS_FIELD,
                    JsonArray(
                        template.assignments.take(500).map { (categoryId, amountMinor) ->
                            buildJsonObject {
                                put(CATEGORY_ID_FIELD, categoryId)
                                put(AMOUNT_MINOR_FIELD, amountMinor)
                            }
                        },
                    ),
                )
            }
        },
    ).toString()

internal fun decodeBudgetTemplates(serialized: String): List<BudgetTemplate> {
    val root =
        try {
            Json.parseToJsonElement(serialized) as? JsonArray ?: return emptyList()
        } catch (_: Exception) {
            return emptyList()
        }
    return root
        .mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null
            val budgetId = item.text(BUDGET_ID_FIELD)?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            val name = item.text(NAME_FIELD)?.take(60)?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            val assignments =
                (item[ASSIGNMENTS_FIELD] as? JsonArray)
                    .orEmpty()
                    .take(500)
                    .mapNotNull { assignmentElement ->
                        val assignment = assignmentElement as? JsonObject ?: return@mapNotNull null
                        val categoryId = assignment.text(CATEGORY_ID_FIELD)?.takeIf(String::isNotBlank) ?: return@mapNotNull null
                        val amount =
                            (assignment[AMOUNT_MINOR_FIELD] as? JsonPrimitive)
                                ?.longOrNull
                                ?.takeIf { it >= 0 } ?: return@mapNotNull null
                        categoryId to amount
                    }.distinctBy { it.first }
            if (assignments.isEmpty()) null else BudgetTemplate(budgetId, name, assignments)
        }.takeLast(40)
}

private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

internal fun budgetTemplateReplacedCount(
    template: List<Pair<String, Long>>,
    current: List<Pair<String, Long>>,
): Int {
    val currentById = current.toMap()
    return template.count { (categoryId, amount) ->
        val existing = currentById[categoryId] ?: 0L
        existing != 0L && existing != amount
    }
}
