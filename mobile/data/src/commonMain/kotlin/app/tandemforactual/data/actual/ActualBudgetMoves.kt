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
    if (source == null || destination == null) fail("Choose categories in this budget month")
    if (source.value("is_income") != destination.value("is_income")) fail("Move money between categories of the same type")
    if ((source.value("balance") as Long? ?: 0L) < amount) fail("The source category does not have enough available money")
    val destinationBudgeted = destination.value("budgeted") as Long? ?: 0L
    if (destinationBudgeted > MAX_BUDGET_AMOUNT_MINOR - amount) {
        fail("The destination category would exceed the maximum budget amount")
    }
    setBudget(month, fromCategoryId, (source.value("budgeted") as Long? ?: 0L) - amount)
    setBudget(month, toCategoryId, destinationBudgeted + amount)
    addMovementNote(month, amount, fromCategoryId, toCategoryId)
}
