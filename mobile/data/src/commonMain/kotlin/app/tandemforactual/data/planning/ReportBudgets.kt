package app.tandemforactual.data.planning

import app.tandemforactual.data.json.longOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * What a report reads from the budget's months: each month's budgeted amount by category id under [budgeted] (month id
 * first), and the groups and categories in the budget's order, which Actual lists report rows in.
 */
data class ReportBudgets(
    val budgeted: Map<String, Map<String, Long>> = emptyMap(),
    val groupOrder: List<String> = emptyList(),
    val categoryOrder: List<String> = emptyList(),
) {
    companion object {
        /** The budget's [months], each a month id and its stored body with its `categoryGroups`. */
        fun of(months: List<Pair<String, JsonObject>>): ReportBudgets {
            val groups =
                months.map { (month, body) ->
                    month to
                        (body["categoryGroups"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
                }
            val budgeted =
                groups.associate { (month, list) ->
                    month to list.flatMap(::categoriesOf).mapNotNull { c -> c.id()?.let { it to c.budgeted() } }.toMap()
                }
            val layout = groups.maxByOrNull { it.first }?.second.orEmpty()
            return ReportBudgets(budgeted, layout.mapNotNull { it.id() }, layout.flatMap(::categoriesOf).mapNotNull { it.id() })
        }

        private fun categoriesOf(group: JsonObject) = (group["categories"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }

        private fun JsonObject.id() = (this["id"] as? JsonPrimitive)?.contentOrNull

        private fun JsonObject.number(key: String) = (this[key] as? JsonPrimitive)?.longOrNull

        private fun JsonObject.budgeted() = number("budgeted") ?: number("assigned") ?: 0L
    }
}

/** These items in [order] by [id], the ones it doesn't name after the rest, in their own order. */
internal fun <T> List<T>.inOrder(
    order: List<String>,
    id: (T) -> String,
): List<T> {
    if (order.isEmpty()) return this
    val place = order.withIndex().associate { it.value to it.index }
    return sortedBy { place[id(it)] ?: Int.MAX_VALUE }
}
