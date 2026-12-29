package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualBudgetEdits
import app.tandemforactual.data.actual.ActualEditException
import app.tandemforactual.data.actual.setBudgetAmount
import app.tandemforactual.data.actual.setBudgetCarryover
import app.tandemforactual.data.actual.setBuffer
import app.tandemforactual.data.migration.MIGRATION_BATCH_SIZE
import app.tandemforactual.data.migration.Ynab4ImportSummary
import app.tandemforactual.data.migration.Ynab4MonthlyAllocation

/** All of one category's months, under the name it has here. */
private class CategoryMonths(
    val name: String,
    val income: Boolean,
    val months: List<Ynab4MonthlyAllocation>,
)

/**
 * YNAB4's monthly budgets and held income, as Actual's importer writes them: months in order, an envelope budget gets
 * nothing for income categories, and next month's income is held in the month it arrived. What the budget already has
 * stays: a month's amount, a category's rollover and a month's hold are only written where nothing was before.
 */
internal suspend fun MigrationRowCommit.commitYnab4Budgets(ynab4: Ynab4ImportSummary): AllocationCommitStats {
    val tracking = target.db.first("SELECT value FROM preferences WHERE id = 'budgetType'")?.get("value") == "tracking"
    val table = if (tracking) "reflect_budgets" else "zero_budgets"
    val held = if (tracking) emptyMap() else newHolds(ynab4.heldByMonth)
    val categories = categoryMonths(ynab4).filter { tracking || !it.income }
    var imported = 0
    var kept = 0
    wholeCategories(categories).forEach { batch ->
        target.edit(todayIso, once = null) { edits ->
            batch.forEach { category ->
                val written = writeCategory(edits, table, category)
                imported += written.imported
                kept += written.kept
            }
        }
    }
    if (held.isNotEmpty()) {
        target.edit(todayIso, once = null) { edits ->
            held.forEach { (month, amount) -> edits.setBuffer(month, amount) }
        }
    }
    return AllocationCommitStats(imported, categories.sumOf { it.months.size } - imported, kept)
}

private fun categoryMonths(ynab4: Ynab4ImportSummary): List<CategoryMonths> {
    val categories = ynab4.categories.associateBy { it.entityId }
    return ynab4.allocations
        .mapNotNull { alloc -> categories[alloc.categoryId]?.let { it to alloc } }
        .groupBy { (category, _) -> "${category.groupName}: ${category.name}" to category.isIncome }
        .map { (key, pairs) -> CategoryMonths(key.first, key.second, pairs.map { it.second }) }
}

/** Splits into edits of about [MIGRATION_BATCH_SIZE] amounts without ever splitting a category. */
private fun wholeCategories(categories: List<CategoryMonths>): List<List<CategoryMonths>> {
    var before = 0
    return categories
        .groupBy { category -> (before / MIGRATION_BATCH_SIZE).also { before += category.months.size } }
        .values
        .toList()
}

/** Returns how many of the category's amounts were written and how many it already had. */
private fun MigrationRowCommit.writeCategory(
    edits: ActualBudgetEdits,
    table: String,
    months: CategoryMonths,
): AllocationCommitStats {
    val categoryId = category(edits, months.name, months.income)
    val had =
        target.db
            .query("SELECT month FROM $table WHERE category = ?", categoryId)
            .map { (it["month"] as Number).toLong() }
            .toSet()
    var kept = 0
    val written =
        months.months.count { alloc ->
            val new = alloc.month.replace("-", "").toLong() !in had
            if (!new) kept += 1
            try {
                if (new) edits.setBudgetAmount(categoryId = categoryId, month = alloc.month, amount = alloc.budgetedMinor)
                if (had.isEmpty()) alloc.carryover?.let { edits.setBudgetCarryover(categoryId, alloc.month, enabled = it) }
                new
            } catch (_: ActualEditException) {
                // Historical months outside Actual's createdMonths window are counted in skipped.
                false
            }
        }
    return AllocationCommitStats(written, months.months.size - written, kept)
}

/** The holds for months that have no record yet, so one the user set or reset isn't replaced. */
private fun MigrationRowCommit.newHolds(held: Map<String, Long>): Map<String, Long> =
    held.filter { (month, amount) ->
        amount > 0L && target.db.first("SELECT id FROM zero_budget_months WHERE id = ?", month) == null
    }
