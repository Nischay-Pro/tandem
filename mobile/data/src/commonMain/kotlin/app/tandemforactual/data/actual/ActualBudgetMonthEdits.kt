package app.tandemforactual.data.actual

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

internal const val BUDGET_AMOUNT_TOO_LARGE = "Enter a budget amount up to 1,000,000,000 major units"

internal fun ActualBudgetEdits.createdMonths(): List<String> =
    actualCreatedMonths(db, ActualMonths.fromIsoDate(today()), tracking(), release())

internal fun ActualBudgetEdits.requireMonth(month: String) {
    if (!Regex("^\\d{4}-(0[1-9]|1[0-2])$").matches(month)) fail("Choose a valid budget month")
}

internal fun ActualBudgetEdits.monthData(month: String): JsonObject =
    ActualBudgetReader(db, release).budgetMonth(today(), month) ?: fail("No budget exists for month: $month")

internal fun ActualBudgetEdits.monthCategories(month: String): List<JsonObject> =
    monthData(month).getValue("categoryGroups").jsonArray.flatMap { group ->
        (group.jsonObject["categories"] as? JsonArray).orEmpty().map { it.jsonObject }
    }

internal fun ActualBudgetEdits.getBudget(
    month: String,
    category: String,
): Long =
    (
        db
            .first(
                "SELECT amount FROM ${budgetTable()} WHERE month = ? AND category = ?",
                ActualMonths.dbMonth(month),
                category,
            )?.get("amount") as Number?
    )?.toLong() ?: 0L

internal fun ActualBudgetEdits.setBudget(
    month: String,
    category: String,
    amount: Long,
) {
    val table = budgetTable()
    val existing = db.first("SELECT id FROM $table WHERE month = ? AND category = ?", ActualMonths.dbMonth(month), category)
    if (existing != null) {
        writer.update(table, existing["id"] as String, mapOf("amount" to amount))
    } else {
        writer.insert(
            table,
            linkedMapOf(
                "id" to "${ActualMonths.dbMonth(month)}-$category",
                "month" to ActualMonths.dbMonth(month),
                "category" to category,
                "amount" to amount,
            ),
        )
    }
}

fun ActualBudgetEdits.setBudgetAmount(
    categoryId: String,
    month: String,
    amount: Long,
) = writer.batch {
    if (amount !in -MAX_BUDGET_AMOUNT_MINOR..MAX_BUDGET_AMOUNT_MINOR) fail(BUDGET_AMOUNT_TOO_LARGE)
    if (categories().none { it["id"] == categoryId }) fail("Category does not exist in this budget")
    if (month !in createdMonths().dropLast(1)) fail("No budget exists for month: $month")
    setBudget(month, categoryId, amount)
}

fun ActualBudgetEdits.setBudgetCarryover(
    categoryId: String,
    month: String,
    enabled: Boolean,
) = writer.batch {
    if (monthCategories(month).none { it.value("id") == categoryId }) fail("Choose a category in this budget month")
    val category = categories().firstOrNull { it["id"] == categoryId } ?: fail("Choose a category in this budget month")
    val table = budgetTable()
    if (enabled && truthy(category["is_income"]) && table == "zero_budgets") setBuffer(month, 0L)
    for (each in createdMonths().filter { it >= month }) {
        val dbMonth = ActualMonths.dbMonth(each)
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
}

/**
 * The amounts Copy last month writes into [month], by category: last month's budget rows for visible categories,
 * leaving income alone unless it's a tracking budget, as Actual does. Categories without a row keep their amount.
 */
fun ActualBudgetEdits.copiedBudgets(month: String): Map<String, Long> {
    requireMonth(month)
    if (month == "0001-01") fail("Choose a valid budget month")
    val tracking = tracking()
    return db
        .query(
            "SELECT b.category, b.amount, c.is_income, c.hidden, g.hidden AS group_hidden FROM ${budgetTable()} b " +
                "LEFT JOIN categories c ON b.category = c.id LEFT JOIN category_groups g ON c.cat_group = g.id " +
                "WHERE c.tombstone = 0 AND b.month = ?",
            ActualMonths.dbMonth(ActualMonths.add(month, -1)),
        ).filter { (tracking || !truthy(it["is_income"])) && !truthy(it["hidden"]) && !truthy(it["group_hidden"]) }
        .associate { it["category"] as String to ((it["amount"] as Number?)?.toLong() ?: 0L) }
}

fun ActualBudgetEdits.copyBudgetMonth(month: String) =
    writer.batch { copiedBudgets(month).forEach { (category, amount) -> setBudget(month, category, amount) } }

fun ActualBudgetEdits.applyBudgetTemplate(
    month: String,
    assignments: List<Pair<String, Long>>,
) = writer.batch {
    requireMonth(month)
    if (assignments.isEmpty() || assignments.size > MAX_TEMPLATE_CATEGORIES) fail("Choose a template with 1 to 500 categories")
    val repeated = assignments.map { it.first }.toSet().size != assignments.size
    if (repeated || assignments.any(::isInvalidAssignment)) fail("The template contains an invalid category amount")
    val monthIds = monthCategories(month).map { it.value("id") as String }.toSet()
    val active = categories().filter { !truthy(it["hidden"]) }.map { it["id"] as String }.toSet()
    if (assignments.any { it.first !in active || it.first !in monthIds }) fail("A template category is no longer active in this month")
    assignments.forEach { (category, amount) -> setBudget(month, category, amount) }
}

private const val MAX_TEMPLATE_CATEGORIES = 500

private fun isInvalidAssignment(assignment: Pair<String, Long>) =
    assignment.first.isBlank() || assignment.second !in 0..MAX_BUDGET_AMOUNT_MINOR
