package app.tandemforactual.data.actual

import kotlinx.serialization.json.JsonObject

/** The budget-month record [read][ActualBudgetReader.read] returns for [month], or null when the budget has no such month. */
fun ActualBudgetReader.budgetMonth(
    today: String,
    month: String,
): JsonObject? {
    val categories = ActualCategoryRecords(db, release())
    return categories.budgetMonths(today, preferences(), categories.groups(), categories.notes()).firstOrNull { it.first == month }?.second
}

/** Each created month's sheet cells, as Actual's budget spreadsheet holds them for the goal templates. */
internal fun ActualBudgetReader.budgetCells(
    today: String,
    tracking: Boolean,
): Map<String, Map<String, Any?>> {
    val release = release()
    val months = ActualBudgetMonths(db, ActualCategoryRecords(db, release).groups(), tracking, release)
    return months.cells(months.createdMonths(ActualMonths.fromIsoDate(today)))
}

/** A budget's categories, their groups, notes and computed months. */
internal class ActualCategoryRecords(
    private val db: ActualDatabase,
    private val release: ActualRelease,
) {
    fun groups(categories: List<BudgetCategory> = categories()): List<BudgetGroup> {
        val byGroup = categories.groupBy { it.groupId }
        return db.query("SELECT * FROM category_groups WHERE tombstone = 0 ORDER BY is_income, sort_order, id").map { group ->
            val id = group["id"] as String
            BudgetGroup(id, group["name"] as String, truthy(group["is_income"]), truthy(group["hidden"]), byGroup[id].orEmpty())
        }
    }

    fun notes(): Map<String, String> =
        db
            .query("SELECT id, note FROM notes WHERE note IS NOT NULL AND note != ''")
            .associate { it["id"] as String to it["note"] as String }

    fun budgetMonths(
        today: String,
        preferences: Map<String, String?>,
        groups: List<BudgetGroup>,
        notes: Map<String, String>,
    ): List<Pair<String, JsonObject>> {
        val months = ActualBudgetMonths(db, groups, preferences["budgetType"] == "tracking", release)
        val created = months.createdMonths(ActualMonths.fromIsoDate(today))
        return months.compute(created, created.dropLast(1)).map { (month, body) ->
            month to withNote(body, notes[ActualNoteIds.month(month)])
        }
    }

    fun categories(): List<BudgetCategory> =
        db.query("SELECT * FROM categories WHERE tombstone = 0 ORDER BY sort_order, id").map {
            BudgetCategory(
                it["id"] as String,
                it["name"] as String,
                truthy(it["is_income"]),
                truthy(it["hidden"]),
                it["cat_group"] as String,
            )
        }
}
