package app.tandemforactual.data.counting

import app.tandemforactual.data.database.SearchableBudgetTransaction
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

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
                transferOf(body.text("category"))?.let { JsonObject(body + ("category" to JsonPrimitive(it))) } ?: body
            }
        }

    /** Stored category [bodies] without the deleted ones. */
    fun categoryBodies(bodies: List<JsonObject>): List<JsonObject> = if (none) bodies else bodies.filter { it.text("id") !in categoryIds }

    /** Stored category group [bodies] without the deleted ones. */
    fun groupBodies(bodies: List<JsonObject>): List<JsonObject> = if (none) bodies else bodies.filter { it.text("id") !in groupIds }

    /** A month's [budgets] by category once [budgetMoves] have moved them, the deleted categories' left out. */
    fun budgets(budgets: Map<String, Long>): Map<String, Long> {
        val moved = budgets.toMutableMap()
        budgetMoves.forEach { move ->
            val amount = move.categoryIds.sumOf { moved.remove(it) ?: 0L }
            moved[move.transferId] = (moved[move.transferId] ?: 0L) + amount
        }
        return moved
    }

    /** A month's [figures] by category with each deleted category's added to its transfer category, the others' dropped. */
    fun merged(figures: Map<String, Long>): Map<String, Long> {
        val merged = figures.filterKeys { it !in categoryIds }.toMutableMap()
        figures.forEach { (id, amount) -> transfers[id]?.let { merged[it] = (merged[it] ?: 0L) + amount } }
        return merged
    }

    /** Whether a queued delete moves [categoryId]'s budget on to another category. */
    fun budgetMoved(categoryId: String): Boolean = budgetMoves.any { categoryId in it.categoryIds }

    /**
     * A stored budget [month] as Actual's sheet shows it once the deletes sync: budgets moved as [budgets] moves them,
     * spending, income and balances as [merged] merges them, the deleted rows gone and the month totals without what
     * they took with them.
     */
    fun month(month: JsonObject): JsonObject = if (none) month else month.withDeletes(this)

    private fun transferOf(categoryId: String?): String? = categoryId?.let(transfers::get)
}

private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
