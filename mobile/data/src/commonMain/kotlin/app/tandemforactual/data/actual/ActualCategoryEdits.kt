package app.tandemforactual.data.actual

internal const val CATEGORY_NAME_TAKEN = "A category with this name already exists in that group"

fun ActualBudgetEdits.createCategory(
    groupId: String,
    name: String,
): String =
    writer.batch {
        val group = groups().firstOrNull { it["id"] == groupId && !truthy(it["hidden"]) } ?: fail("Choose an active category group")
        if (categories().any { it["cat_group"] == groupId && (it["name"] as String).trim().lowercase() == name.trim().lowercase() }) {
            fail(CATEGORY_NAME_TAKEN)
        }
        val peers =
            db.query(
                "SELECT id, sort_order FROM categories WHERE cat_group = ? AND tombstone = 0 ORDER BY sort_order, id",
                groupId,
            )
        val (updates, order) = shove(orders(peers), peers.firstOrNull()?.get("id") as String?)
        updates.forEach { writer.update("categories", it.id, mapOf("sort_order" to it.sortOrder)) }
        val id =
            writer.insert(
                "categories",
                linkedMapOf(
                    "id" to writer.rowIds.created("$groupId:${name.trim()}", "categories"),
                    "name" to name.trim(),
                    "cat_group" to groupId,
                    "is_income" to (if (truthy(group["is_income"])) 1L else 0L),
                    "hidden" to 0L,
                    "sort_order" to order,
                ),
            )
        writer.insert("category_mapping", linkedMapOf("id" to id, "transferId" to id))
        id
    }

fun ActualBudgetEdits.renameCategory(
    id: String,
    name: String,
) = writer.batch {
    val category = categories().firstOrNull { it["id"] == id } ?: fail("Category does not exist in this budget")
    if (category["name"] != name) writer.update("categories", id, mapOf("name" to name.trim()))
}

fun ActualBudgetEdits.createCategoryGroup(
    name: String,
    isIncome: Boolean,
): String =
    writer.batch {
        val clean = name.trim()
        if (clean.isEmpty() || clean.length > MAX_GROUP_NAME_LENGTH) fail("Category group names must be between 1 and 100 characters")
        if (groups().any { (it["name"] as String).trim().lowercase() == clean.lowercase() }) {
            fail(
                "A category group with this name already exists",
            )
        }
        val last =
            db
                .first(
                    "SELECT sort_order FROM category_groups WHERE tombstone = 0 ORDER BY sort_order DESC, id DESC LIMIT 1",
                )?.get("sort_order") as Number?
        writer.insert(
            "category_groups",
            linkedMapOf(
                "id" to writer.rowIds.created(clean, "category_groups"),
                "name" to clean,
                "is_income" to (if (isIncome) 1L else 0L),
                "hidden" to 0L,
                "sort_order" to (last?.toDouble() ?: 0.0) + SORT_INCREMENT,
            ),
        )
    }

fun ActualBudgetEdits.manageCategoryGroup(
    groupId: String,
    action: String,
    name: String?,
    targetId: String?,
) = writer.batch {
    val all = groups()
    val group = all.firstOrNull { it["id"] == groupId } ?: fail("Category group does not exist in this budget")
    when (action) {
        "rename" -> renameGroup(all, groupId, name)
        "hide", "show" -> writer.update("category_groups", groupId, mapOf("hidden" to (if (action == "hide") 1L else 0L)))
        "delete" -> deleteGroup(all, group, targetId)
        else -> moveGroup(all, groupId, targetId)
    }
}

private fun ActualBudgetEdits.renameGroup(
    all: List<Row>,
    groupId: String,
    name: String?,
) {
    val clean = name?.trim().orEmpty()
    if (clean.isEmpty() || clean.length > MAX_GROUP_NAME_LENGTH) fail("Category group names must be between 1 and 100 characters")
    if (all.any { it["id"] != groupId && (it["name"] as String).trim().lowercase() == clean.lowercase() }) {
        fail("A category group with this name already exists")
    }
    writer.update("category_groups", groupId, mapOf("name" to clean))
}

private fun ActualBudgetEdits.moveGroup(
    all: List<Row>,
    groupId: String,
    targetId: String?,
) {
    if (targetId == groupId) fail("Choose a different category group position")
    if (targetId != null && all.none { it["id"] == targetId }) fail("Choose a category group in this budget")
    val peers = db.query("SELECT id, sort_order FROM category_groups WHERE tombstone = 0 ORDER BY sort_order, id")
    val (updates, order) = shove(orders(peers), targetId)
    updates.forEach { writer.update("category_groups", it.id, mapOf("sort_order" to it.sortOrder)) }
    writer.update("category_groups", groupId, mapOf("sort_order" to order))
}

fun ActualBudgetEdits.manageCategory(
    categoryId: String,
    action: String,
    targetCategoryId: String?,
    targetGroupId: String?,
) = writer.batch {
    val cats = categories()
    val category = cats.firstOrNull { it["id"] == categoryId } ?: fail("Category does not exist in this budget")
    val currentGroup = category["cat_group"] as String
    when {
        action == "hide" || action == "show" -> {
            writer.update("categories", categoryId, mapOf("hidden" to (if (action == "hide") 1L else 0L)))
        }

        targetGroupId != null && targetGroupId != currentGroup -> {
            moveToGroup(category, targetGroupId, targetCategoryId)
        }

        else -> {
            moveWithinGroup(cats, categoryId, currentGroup, targetCategoryId)
        }
    }
}

private fun ActualBudgetEdits.moveToGroup(
    category: Row,
    groupId: String,
    targetCategoryId: String?,
) {
    val group =
        groups().firstOrNull { it["id"] == groupId && !truthy(it["hidden"]) }
            ?: fail("Choose a visible category group in this budget")
    if (truthy(group["is_income"]) != truthy(category["is_income"])) fail("Income categories must stay in an income group")
    if (targetCategoryId != null) fail("A category moved to another group starts at the end of that group")
    moveCategory(category["id"] as String, groupId, null)
}

private fun ActualBudgetEdits.moveWithinGroup(
    cats: List<Row>,
    categoryId: String,
    currentGroup: String,
    targetCategoryId: String?,
) {
    if (targetCategoryId == categoryId) fail("Choose a different category position")
    if (targetCategoryId != null &&
        cats.firstOrNull { it["id"] == targetCategoryId }?.get("cat_group") != currentGroup
    ) {
        fail("Choose a category in the same group")
    }
    moveCategory(categoryId, currentGroup, targetCategoryId)
}

internal fun ActualBudgetEdits.moveCategory(
    id: String,
    groupId: String,
    targetId: String?,
) {
    val peers = db.query("SELECT id, sort_order FROM categories WHERE cat_group = ? AND tombstone = 0 ORDER BY sort_order, id", groupId)
    val (updates, order) = shove(orders(peers), targetId)
    updates.forEach { writer.update("categories", it.id, mapOf("sort_order" to it.sortOrder)) }
    writer.update("categories", id, linkedMapOf("sort_order" to order, "cat_group" to groupId))
}

private const val MAX_GROUP_NAME_LENGTH = 100
