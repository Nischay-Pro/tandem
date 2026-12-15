package app.tandemforactual.data.actual

internal fun ActualBudgetEdits.setBuffer(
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

/** A finished move of [amount] from [fromCategoryId] to [toCategoryId], which had [fromAssigned] and [toAssigned] before it. */
data class MovedMoney(
    val fromCategoryId: String,
    val toCategoryId: String,
    val amount: Long,
    val fromAssigned: Long,
    val toAssigned: Long,
)

private const val CATEGORY_MISSING = "Choose categories in this budget month"

private fun refuse(
    message: String,
    code: String,
): Nothing = throw ActualEditException(message, code)

fun ActualBudgetEdits.moveMoney(
    month: String,
    fromCategoryId: String,
    toCategoryId: String,
    amount: Long,
) = writer.batch {
    if (amount <= 0 || amount > MAX_BUDGET_AMOUNT_MINOR) fail("Enter a positive move amount up to 1,000,000,000 major units")
    if (fromCategoryId == toCategoryId) fail("Choose two different categories")
    if (tracking()) fail("Money can only be moved in an envelope budget")
    val cats = monthCategories(month)
    val source = cats.firstOrNull { it.value("id") == fromCategoryId }
    val destination = cats.firstOrNull { it.value("id") == toCategoryId }
    if (source == null || destination == null) refuse(CATEGORY_MISSING, MOVE_CATEGORY_MISSING)
    if (source.value("is_income") != destination.value("is_income")) {
        refuse("Move money between categories of the same type", MOVE_TYPE_MISMATCH)
    }
    if ((source.value("balance") as Long? ?: 0L) < amount) {
        refuse("The source category does not have enough available money", MOVE_SOURCE_SHORT)
    }
    val destinationBudgeted = destination.value("budgeted") as Long? ?: 0L
    if (destinationBudgeted > MAX_BUDGET_AMOUNT_MINOR - amount) {
        refuse("The destination category would exceed the maximum budget amount", MOVE_OVER_LIMIT)
    }
    setBudget(month, fromCategoryId, (source.value("budgeted") as Long? ?: 0L) - amount)
    setBudget(month, toCategoryId, destinationBudgeted + amount)
    addMovementNote(month, amount, fromCategoryId, toCategoryId)
}

/**
 * Undoes [moveMoney] the way Actual's undo does: both categories get back exactly what they had assigned before, whatever
 * is available now, and the move's Reassigned line leaves the month's note.
 */
fun ActualBudgetEdits.undoMoveMoney(
    month: String,
    moved: MovedMoney,
) = writer.batch {
    requireMonth(month)
    val ids = monthCategories(month).map { it.value("id") }.toSet()
    if (moved.fromCategoryId !in ids || moved.toCategoryId !in ids) refuse(CATEGORY_MISSING, MOVE_CATEGORY_MISSING)
    if (listOf(moved.fromAssigned, moved.toAssigned).any { it !in -MAX_BUDGET_AMOUNT_MINOR..MAX_BUDGET_AMOUNT_MINOR }) {
        fail(BUDGET_AMOUNT_TOO_LARGE)
    }
    setBudget(month, moved.fromCategoryId, moved.fromAssigned)
    setBudget(month, moved.toCategoryId, moved.toAssigned)
    removeMovementNote(month, moved.amount, moved.fromCategoryId, moved.toCategoryId)
}
