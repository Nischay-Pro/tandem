package app.tandemforactual.data.counting

import app.tandemforactual.data.database.SearchableBudgetTransaction
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/** A queued delete's budgets: what [categoryIds] were given each month goes to [transferId], as Actual's doTransfer adds it. */
data class CategoryBudgetMove(
    val categoryIds: Set<String>,
    val transferId: String,
)

/**
 * Category and group deletes still waiting to sync, read as Actual reads the budget once they do. [transfers] sends each
 * deleted category's rows on to its transfer category, as Actual's category mapping does; a category deleted without
 * one keeps its rows, which count nowhere, as rows of any deleted category. [categoryIds] and [groupIds] are gone, and
 * [budgetMoves] are the budgets the deletes move, in queue order.
 */
data class PendingCategoryDeletes(
    val transfers: Map<String, String> = emptyMap(),
    val categoryIds: Set<String> = emptySet(),
    val groupIds: Set<String> = emptySet(),
    val budgetMoves: List<CategoryBudgetMove> = emptyList(),
) {
    private val none = categoryIds.isEmpty() && groupIds.isEmpty()

    /** [rows] with each deleted category's rows in its transfer category. */
    fun rows(rows: List<SearchableBudgetTransaction>): List<SearchableBudgetTransaction> =
        if (transfers.isEmpty()) rows else rows.map { row -> transferOf(row.categoryId)?.let { row.copy(categoryId = it) } ?: row }

    /** [book] with the deleted categories and groups gone and their rows moved as [rows] moves them. */
    fun book(book: CountingBook): CountingBook =
        if (none) {
            book
        } else {
            book.copy(
                categories = book.categories - categoryIds,
                transactions = book.transactions.map { tx -> transferOf(tx.categoryId)?.let { tx.copy(categoryId = it) } ?: tx },
                groupIds = book.groupIds - groupIds,
            )
        }

    /** Stored transaction [bodies] with their `category` moved as [rows] moves it. */
    fun transactionBodies(bodies: List<JsonObject>): List<JsonObject> =
        if (transfers.isEmpty()) {
            bodies
        } else {
            bodies.map { body ->
                transferOf(body.text(CATEGORY_KEY))?.let { JsonObject(body + (CATEGORY_KEY to JsonPrimitive(it))) } ?: body
            }
        }

    /** Stored category [bodies] without the deleted ones. */
    fun categoryBodies(bodies: List<JsonObject>): List<JsonObject> = if (none) bodies else bodies.filter { it.text(ID_KEY) !in categoryIds }

    /** Stored category group [bodies] without the deleted ones. */
    fun groupBodies(bodies: List<JsonObject>): List<JsonObject> = if (none) bodies else bodies.filter { it.text(ID_KEY) !in groupIds }

    /** A month's [budgets] by category once [budgetMoves] have moved them, the deleted categories' left out. */
    fun budgets(budgets: Map<String, Long>): Map<String, Long> {
        val moved = budgets.toMutableMap()
        budgetMoves.forEach { move ->
            val amount = move.categoryIds.sumOf { moved.remove(it) ?: 0L }
            moved[move.transferId] = (moved[move.transferId] ?: 0L) + amount
        }
        return moved
    }

    /** A stored budget [month] with the moved budgets added to their transfer categories and the deleted rows gone. */
    fun month(month: JsonObject): JsonObject {
        if (none) return month
        val groups = month.objects(CATEGORY_GROUPS_KEY)
        val budgets =
            budgets(
                groups
                    .flatMap { it.objects(CATEGORIES_KEY) }
                    .mapNotNull { category -> category.text(ID_KEY)?.let { it to category.budgeted() } }
                    .toMap(),
            )
        val changed = budgets.filterKeys { id -> budgetMoves.any { it.transferId == id } }
        val kept =
            groups.filter { it.text(ID_KEY) !in groupIds }.map { group ->
                val categories =
                    group.objects(CATEGORIES_KEY).filter { it.text(ID_KEY) !in categoryIds }.map { category ->
                        category.text(ID_KEY)?.let(changed::get)?.let(category::withBudget) ?: category
                    }
                JsonObject(group + (CATEGORIES_KEY to JsonArray(categories)))
            }
        return JsonObject(month + (CATEGORY_GROUPS_KEY to JsonArray(kept)))
    }

    private fun transferOf(categoryId: String?): String? = categoryId?.let(transfers::get)
}

private fun JsonObject.objects(key: String): List<JsonObject> = (this[key] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()

private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

private fun JsonObject.number(key: String): Long? = (this[key] as? JsonPrimitive)?.longOrNull

private fun JsonObject.budgeted(): Long = number(BUDGETED_KEY) ?: number(ASSIGNED_KEY) ?: 0L

private fun JsonObject.withBudget(amount: Long): JsonObject {
    val key = if (BUDGETED_KEY !in this && ASSIGNED_KEY in this) ASSIGNED_KEY else BUDGETED_KEY
    return JsonObject(this + (key to JsonPrimitive(amount)))
}
