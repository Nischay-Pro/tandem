package app.tandemforactual.data.actual

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/** A month's sheet [cells] in the shape of the API's `getBudgetMonth`. */
internal fun budgetMonthJson(
    month: String,
    cells: Map<String, Any?>,
    groups: List<BudgetGroup>,
    tracking: Boolean,
): JsonObject {
    fun value(name: String): JsonElement = cellJson(cells[name])
    return buildJsonObject {
        put("month", JsonPrimitive(month))
        put("incomeAvailable", value("available-funds"))
        put("lastMonthOverspent", value("last-month-overspent"))
        put("forNextMonth", value("buffered"))
        put("totalBudgeted", value("total-budgeted"))
        put("toBudget", value("to-budget"))
        put("fromLastMonth", value("from-last-month"))
        put("totalIncome", value("total-income"))
        put("totalSpent", value("total-spent"))
        put("totalBalance", value("total-leftover"))
        put(
            "categoryGroups",
            JsonArray(
                groups.map { group ->
                    val fields = LinkedHashMap(group.external())
                    if (group.isIncome && !tracking) {
                        fields["received"] = value("total-income")
                        fields["categories"] =
                            JsonArray(
                                group.categories.map { cat ->
                                    JsonObject(
                                        cat.external() + ("received" to value("sum-amount-${cat.id}")),
                                    )
                                },
                            )
                    } else {
                        val spentKey = if (group.isIncome) "received" else "spent"
                        fields["budgeted"] = value("group-budget-${group.id}")
                        fields[spentKey] = value("group-sum-amount-${group.id}")
                        fields["balance"] = value("group-leftover-${group.id}")
                        fields["categories"] =
                            JsonArray(
                                group.categories.map { cat ->
                                    JsonObject(
                                        cat.external() +
                                            linkedMapOf(
                                                "budgeted" to value("budget-${cat.id}"),
                                                spentKey to value("sum-amount-${cat.id}"),
                                                "balance" to value("leftover-${cat.id}"),
                                                "carryover" to value("carryover-${cat.id}"),
                                            ),
                                    )
                                },
                            )
                    }
                    JsonObject(fields)
                },
            ),
        )
    }
}

private fun cellJson(value: Any?): JsonElement =
    when (value) {
        null -> JsonNull
        is Boolean -> JsonPrimitive(value)
        else -> jsonNumber(value)
    }
