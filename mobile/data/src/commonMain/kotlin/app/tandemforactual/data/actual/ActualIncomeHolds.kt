package app.tandemforactual.data.actual

/** Turns off every income category's rollover in [month] alone, as Actual's "Disable current auto hold" does. */
fun ActualBudgetEdits.resetIncomeCarryover(month: String) =
    writer.batch {
        requireMonth(month)
        val table = budgetTable()
        categories().filter { truthy(it["is_income"]) }.forEach { setCarryover(table, it["id"] as String, month, enabled = false) }
    }

/** Sets a category's rollover for [month] alone in the budget [table]. */
internal fun ActualBudgetEdits.setCarryover(
    table: String,
    categoryId: String,
    month: String,
    enabled: Boolean,
) {
    val dbMonth = ActualMonths.dbMonth(month)
    val existing = db.first("SELECT id FROM $table WHERE month = ? AND category = ?", dbMonth, categoryId)
    if (existing != null) {
        writer.update(table, existing["id"] as String, mapOf("carryover" to (if (enabled) 1L else 0L)))
    } else {
        writer.insert(
            table,
            linkedMapOf(
                "id" to "$dbMonth-$categoryId",
                "month" to dbMonth,
                "category" to categoryId,
                "carryover" to (if (enabled) 1L else 0L),
            ),
        )
    }
}
