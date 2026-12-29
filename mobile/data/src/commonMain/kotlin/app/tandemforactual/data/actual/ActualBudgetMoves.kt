package app.tandemforactual.data.actual

import kotlinx.serialization.json.JsonObject

/** Actual's `setBuffer`: what [month] holds for the next one, set as it is. */
fun ActualBudgetEdits.setBuffer(
    month: String,
    amount: Long,
) {
    if (db.first("SELECT id FROM zero_budget_months WHERE id = ?", month) != null) {
        writer.update("zero_budget_months", month, mapOf("buffered" to amount))
    } else {
        writer.insert("zero_budget_months", linkedMapOf("id" to month, "buffered" to amount))
    }
}

fun ActualBudgetEdits.holdBudgetForNextMonth(
    month: String,
    amount: Long,
) = writer.batch {
    requireMonth(month)
    if (amount <= 0 || amount > MAX_BUDGET_AMOUNT_MINOR) fail("Enter a positive amount to hold for next month")
    if (tracking()) fail("Hold for next month is only available in an envelope budget")
    val data = monthData(month)
    val ready = data.value("toBudget") as Long? ?: 0L
    if (ready <= 0) fail("There is no money ready to assign to hold")
    val held = (db.first("SELECT buffered FROM zero_budget_months WHERE id = ?", month)?.get("buffered") as Number?)?.toLong() ?: 0L
    setBuffer(month, held + minOf(maxOf(amount, -held), ready))
}

fun ActualBudgetEdits.resetBudgetHold(month: String) =
    writer.batch {
        requireMonth(month)
        setBuffer(month, 0L)
    }

/** The error code of a move refused because the source category has less available than the amount. */
const val MOVE_SOURCE_SHORT = "move_source_short"

/** The error code of a move or its undo refused because a category is no longer in the budget month. */
const val MOVE_CATEGORY_MISSING = "move_category_missing"

/** The error code of a move refused because one category is income and the other is not. */
const val MOVE_TYPE_MISMATCH = "move_type_mismatch"

/** The error code of a move refused because the destination would pass the largest amount Actual can assign. */
const val MOVE_OVER_LIMIT = "move_over_limit"

/** The error code of a move refused because the source would drop below the lowest amount Actual can assign. */
const val MOVE_UNDER_LIMIT = "move_under_limit"

/** Actual's id for To budget as one side of a move. */
const val ACTUAL_TO_BUDGET_ID = "to-budget"

/**
 * A finished move of [amount] from [fromCategoryId] to [toCategoryId], either of which may be [ACTUAL_TO_BUDGET_ID]. The
 * categories had [fromAssigned] and [toAssigned] before it, and [noteAmount] is how its Reassigned line shows the amount.
 */
data class MovedMoney(
    val fromCategoryId: String,
    val toCategoryId: String,
    val amount: Long,
    val fromAssigned: Long,
    val toAssigned: Long,
    val noteAmount: String? = null,
)

private const val CATEGORY_MISSING = "Choose categories in this budget month"

private const val OVER_LIMIT = "The destination category would exceed the maximum budget amount"

private fun refuse(
    message: String,
    code: String,
): Nothing = throw ActualEditException(message, code)

private fun budgeted(category: JsonObject?) = category?.value("budgeted") as Long? ?: 0L

/**
 * Moves [amount] between two categories, or between one and To budget, which only changes the category's assigned amount.
 * Like Actual's `transferCategory`, a move out of a category adds a Reassigned line to the month's note, with the amount
 * shown as [noteAmount]. Like Actual's `transferAvailable`, a move out of To budget writes no note and moves no more than
 * To budget has, and nothing when it has none.
 */
fun ActualBudgetEdits.moveMoney(
    month: String,
    fromCategoryId: String,
    toCategoryId: String,
    amount: Long,
    noteAmount: String? = null,
) = writer.batch {
    if (amount <= 0 || amount > MAX_BUDGET_AMOUNT_MINOR) fail("Enter a positive move amount up to 1,000,000,000 major units")
    if (fromCategoryId == toCategoryId) fail("Choose two different categories")
    if (tracking()) fail("Money can only be moved in an envelope budget")
    val cats = monthCategories(month)
    val source = moveSide(cats, fromCategoryId)
    val destination = moveSide(cats, toCategoryId)
    if (source != null && destination != null) checkMoveBetween(source, destination, amount)
    val moved = if (source == null) toBudgetCap(month, amount) else amount
    checkMoveLimits(source, destination, moved)
    source?.let { setBudget(month, fromCategoryId, budgeted(it) - moved) }
    destination?.let { setBudget(month, toCategoryId, budgeted(it) + moved) }
    if (source != null) addMovementNote(month, MovedMoney(fromCategoryId, toCategoryId, moved, 0L, 0L, noteAmount))
}

/** The category [id] names in this month, or null for To budget; any other id is refused. */
private fun moveSide(
    categories: List<JsonObject>,
    id: String,
): JsonObject? {
    val category = categories.firstOrNull { it.value("id") == id }
    if (category == null && id != ACTUAL_TO_BUDGET_ID) refuse(CATEGORY_MISSING, MOVE_CATEGORY_MISSING)
    return category
}

/** Actual's `transferAvailable` cap: no more than To budget has, and nothing when it has none. */
private fun ActualBudgetEdits.toBudgetCap(
    month: String,
    amount: Long,
): Long = amount.coerceAtMost(monthData(month).value("toBudget") as Long? ?: 0L).coerceAtLeast(0L)

private fun checkMoveLimits(
    source: JsonObject?,
    destination: JsonObject?,
    moved: Long,
) {
    if (budgeted(destination) > MAX_BUDGET_AMOUNT_MINOR - moved) refuse(OVER_LIMIT, MOVE_OVER_LIMIT)
    if (budgeted(source) < moved - MAX_BUDGET_AMOUNT_MINOR) {
        refuse("The source category would go below the minimum budget amount", MOVE_UNDER_LIMIT)
    }
}

private fun checkMoveBetween(
    source: JsonObject,
    destination: JsonObject,
    amount: Long,
) {
    if (source.value("is_income") != destination.value("is_income")) {
        refuse("Move money between categories of the same type", MOVE_TYPE_MISMATCH)
    }
    if ((source.value("balance") as Long? ?: 0L) < amount) {
        refuse("The source category does not have enough available money", MOVE_SOURCE_SHORT)
    }
}

/**
 * Undoes [moveMoney] the way Actual's undo does: each category gets back exactly what it had assigned before, whatever is
 * available now, and the Reassigned line of a move out of a category leaves the month's note. Sent again after it applied, it changes nothing,
 * so it never takes out the line of an identical earlier move.
 */
fun ActualBudgetEdits.undoMoveMoney(
    month: String,
    moved: MovedMoney,
) = writer.batch {
    requireMonth(month)
    val ids = monthCategories(month).map { it.value("id") }.toSet() + ACTUAL_TO_BUDGET_ID
    if (moved.fromCategoryId !in ids || moved.toCategoryId !in ids) refuse(CATEGORY_MISSING, MOVE_CATEGORY_MISSING)
    val restore =
        listOf(moved.fromCategoryId to moved.fromAssigned, moved.toCategoryId to moved.toAssigned)
            .filter { it.first != ACTUAL_TO_BUDGET_ID }
    if (restore.any { it.second !in -MAX_BUDGET_AMOUNT_MINOR..MAX_BUDGET_AMOUNT_MINOR }) fail(BUDGET_AMOUNT_TOO_LARGE)
    val changed = restore.filter { (category, amount) -> getBudget(month, category) != amount }
    changed.forEach { (category, amount) -> setBudget(month, category, amount) }
    if (changed.isNotEmpty() && moved.fromCategoryId != ACTUAL_TO_BUDGET_ID) removeMovementNote(month, moved)
}
