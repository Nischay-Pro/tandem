package app.tandemforactual.data.actual

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

fun ActualBudgetEdits.setPayeeDefaultCategory(
    payeeId: String,
    categoryId: String?,
) = writer.batch {
    if (categoryId != null && categoryId.isBlank()) fail("Choose a category or clear the default")
    regularPayee(payeeId) ?: fail("Choose a regular payee in this budget")
    if (categoryId != null && categories().none { it["id"] == categoryId }) fail("Choose an active category in this budget")
    val matching = loadRules().filter { isPayeeCategoryRule(it, payeeId) }
    if (matching.size > 1) fail("This payee has multiple category rules. Edit them in Actual first.")
    val rule = matching.firstOrNull()
    if (rule != null) setRuleCategory(rule, categoryId) else insertCategoryRule(payeeId, categoryId)
}

private fun ActualBudgetEdits.insertCategoryRule(
    payeeId: String,
    categoryId: String?,
) {
    if (categoryId == null) return
    insertRule(
        null,
        "and",
        JsonArray(listOf(condition("payee", "is", JsonPrimitive(payeeId)))),
        JsonArray(listOf(condition("category", "set", JsonPrimitive(categoryId)))),
    )
}

private fun isSetCategory(action: JsonObject) = action.value("field") == "category" && action.value("op") == "set"

private fun isPayeeCategoryRule(
    rule: JsonObject,
    payeeId: String,
): Boolean {
    val conditions = rule.getValue("conditions").jsonArray.map { it.jsonObject }
    val stage = rule["stage"]?.let(::scalar)
    val onlyThisPayee =
        conditions.size == 1 &&
            conditions[0].value("field") == "payee" &&
            conditions[0].value("op") == "is" &&
            conditions[0].value("value") == payeeId
    return (stage == null || stage == "default") &&
        rule["conditionsOp"]?.let(::scalar) == "and" &&
        onlyThisPayee &&
        rule.getValue("actions").jsonArray.any { isSetCategory(it.jsonObject) }
}

/** Points the rule's single "set category" action at [categoryId], or removes that action when it is null. */
private fun ActualBudgetEdits.setRuleCategory(
    rule: JsonObject,
    categoryId: String?,
) {
    val actions = rule.getValue("actions").jsonArray.map { it.jsonObject }
    val index = actions.indexOfFirst(::isSetCategory)
    if (actions.count(::isSetCategory) > 1) fail("This payee has multiple category actions. Edit the rule in Actual first.")
    if (categoryId == null) {
        val remaining = actions.filterIndexed { i, _ -> i != index }
        if (remaining.isEmpty()) deleteRule(rule.value("id") as String) else updateRuleRow(rule, JsonArray(remaining))
    } else {
        val updated =
            actions.mapIndexed { i, action ->
                if (i ==
                    index
                ) {
                    JsonObject(action + ("value" to JsonPrimitive(categoryId)))
                } else {
                    action
                }
            }
        updateRuleRow(rule, JsonArray(updated))
    }
}
