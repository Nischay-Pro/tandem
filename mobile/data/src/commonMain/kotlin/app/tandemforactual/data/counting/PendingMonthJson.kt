package app.tandemforactual.data.counting

import app.tandemforactual.data.json.longOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

private val MERGED_FIGURES = listOf("spent", "received", "balance")

/** [this] month read as [PendingCategoryDeletes.month] describes it. */
internal fun JsonObject.withDeletes(deletes: PendingCategoryDeletes): JsonObject {
    val groups = objects("categoryGroups")
    val all = groups.flatMap { it.objects("categories") }
    val moveTargets = deletes.budgetMoves.mapTo(HashSet()) { it.transferId }
    val budgets = deletes.budgets(all.figures { it.budgeted() }).filterKeys { it in moveTargets }
    val figures = MERGED_FIGURES.associateWith { field -> deletes.merged(all.figures { it.number(field) }) }
    val targets = moveTargets + deletes.transfers.values
    val kept =
        groups.filter { it.text("id") !in deletes.groupIds }.map { group ->
            val categories =
                group.objects("categories").filter { it.text("id") !in deletes.categoryIds }.map { category ->
                    val id = category.text("id")
                    if (id != null && id in targets) category.merged(id, budgets, figures) else category
                }
            JsonObject(group + ("categories" to JsonArray(categories)))
        }
    return JsonObject(withoutLost(groups, deletes) + ("categoryGroups" to JsonArray(kept)))
}

private fun JsonObject.merged(
    id: String,
    budgets: Map<String, Long>,
    figures: Map<String, Map<String, Long>>,
): JsonObject {
    val budgetKey = if ("budgeted" !in this && "assigned" in this) "assigned" else "budgeted"
    val moved = mapOf(budgetKey to budgets[id]) + figures.mapValues { (_, merged) -> merged[id] }
    return JsonObject(this + moved.mapNotNull { (key, value) -> value?.let { key to JsonPrimitive(it) } })
}

/** [this] month's totals less what deleted spending categories take with them rather than move. */
private fun JsonObject.withoutLost(
    groups: List<JsonObject>,
    deletes: PendingCategoryDeletes,
): JsonObject {
    val lost =
        groups
            .filterNot { it.isIncome() }
            .flatMap { it.objects("categories") }
            .filter { it.text("id") in deletes.categoryIds }
    val budget = lost.filterNot { deletes.budgetMoved(it.text("id").orEmpty()) }.sumOf { it.budgeted() }
    val gone = lost.filter { it.text("id") !in deletes.transfers }
    val changes =
        mapOf(
            "totalBudgeted" to budget,
            "totalSpent" to gone.sumOf { it.number("spent") ?: 0L },
            "totalBalance" to gone.sumOf { it.number("balance") ?: 0L },
        )
    return JsonObject(this + changes.mapNotNull { (key, less) -> number(key)?.let { key to JsonPrimitive(it - less) } })
}

private fun List<JsonObject>.figures(read: (JsonObject) -> Long?): Map<String, Long> =
    mapNotNull { category -> category.text("id")?.let { id -> read(category)?.let { id to it } } }.toMap()

private fun JsonObject.objects(key: String): List<JsonObject> = (this[key] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()

private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

private fun JsonObject.number(key: String): Long? = (this[key] as? JsonPrimitive)?.longOrNull

private fun JsonObject.budgeted(): Long = number("budgeted") ?: number("assigned") ?: 0L

private fun JsonObject.isIncome(): Boolean =
    (this["is_income"] as? JsonPrimitive)?.let { it.booleanOrNull ?: (it.longOrNull == 1L) } == true
