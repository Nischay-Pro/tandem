package app.tandemforactual.data.actual

/** Actual's `category-delete`; null when there was no such category to delete. */
fun ActualBudgetEdits.deleteCategory(
    id: String,
    transferId: String?,
): CategoryDeletion? =
    writer.batch {
        val cats = categories()
        val category = cats.firstOrNull { it["id"] == id } ?: return@batch null
        val clock = writer.clock.clock
        val after = clock.timestamp.toString()
        transferBudgets(cats, category, transferId)
        deleteCategoryRow(id, transferId)
        CategoryDeletion(id, after, clock.timestamp.toString())
    }

private fun ActualBudgetEdits.transferBudgets(
    cats: List<Row>,
    category: Row,
    transferId: String?,
) {
    val id = category["id"] as String
    if (transferId != null) {
        val destination = cats.firstOrNull { it["id"] == transferId }
        if (destination == null || transferId == id) fail("Choose a different category in this budget")
        if (truthy(destination["is_income"]) !=
            truthy(category["is_income"])
        ) {
            fail("Transactions can only move to a category of the same type")
        }
        if (!truthy(category["is_income"])) doTransfer(listOf(id), transferId)
    }
}

private fun ActualBudgetEdits.deleteCategoryRow(
    id: String,
    transferId: String?,
) {
    if (transferId != null) {
        db.query("SELECT * FROM category_mapping WHERE transferId = ?", id).forEach {
            writer.update("category_mapping", it["id"] as String, mapOf("transferId" to transferId))
        }
        writer.update("category_mapping", id, mapOf("transferId" to transferId))
    }
    writer.delete("categories", id)
}

/** Actual's `doTransfer`: adds the deleted categories' budgeted amounts to the destination in every created month. */
private fun ActualBudgetEdits.doTransfer(
    categoryIds: List<String>,
    transferId: String,
) {
    for (month in createdMonths()) {
        val total = categoryIds.sumOf { getBudget(month, it) }
        setBudget(month, transferId, total + getBudget(month, transferId))
    }
}

internal fun ActualBudgetEdits.deleteGroup(
    all: List<Row>,
    group: Row,
    targetId: String?,
) {
    val groupId = group["id"] as String
    if (truthy(group["is_income"]) && all.none { it["id"] != groupId && truthy(it["is_income"]) }) {
        fail("A budget needs at least one income category group")
    }
    if (targetId != null) {
        val cats = categories()
        val inGroup = cats.filter { it["cat_group"] == groupId }
        val destination = cats.firstOrNull { it["id"] == targetId && !truthy(it["hidden"]) }
        val destinationGroup = all.firstOrNull { it["id"] == destination?.get("cat_group") && !truthy(it["hidden"]) }
        if (destination == null || destinationGroup == null || inGroup.any { !canReceive(it, destination) }) {
            fail("Choose a visible category outside this group with the same income type")
        }
        doTransfer(inGroup.map { it["id"] as String }, targetId)
    }
    db
        .query(
            "SELECT * FROM categories WHERE cat_group = ?",
            groupId,
        ).forEach { deleteCategoryRow(it["id"] as String, targetId) }
    writer.delete("category_groups", groupId)
}

private fun canReceive(
    category: Row,
    destination: Row,
) = category["id"] != destination["id"] && truthy(category["is_income"]) == truthy(destination["is_income"])
