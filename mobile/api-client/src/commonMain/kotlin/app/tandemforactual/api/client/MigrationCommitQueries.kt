package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualBudgetEdits
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.actual.createCategory
import app.tandemforactual.data.actual.createCategoryGroup
import app.tandemforactual.data.migration.MIGRATION_BATCH_SIZE

internal fun loadExistingLookups(
    target: ActualDirectBudget,
    accountIds: MutableMap<String, String>,
    categoryIds: MutableMap<String, String>,
    groups: MutableMap<String, GroupLookup>,
) {
    target.db.query("SELECT id, name FROM accounts WHERE tombstone = 0").forEach { row ->
        accountIds[(row["name"] as String).trim().lowercase()] = row["id"] as String
    }
    target.db.query("SELECT id, name, is_income, hidden FROM category_groups WHERE tombstone = 0").forEach { row ->
        groups[(row["name"] as String).trim().lowercase()] =
            GroupLookup(
                id = row["id"] as String,
                isIncome = ((row["is_income"] as? Number)?.toLong() ?: 0L) != 0L,
                hidden = ((row["hidden"] as? Number)?.toLong() ?: 0L) != 0L,
            )
    }
    target.db.query("SELECT id, name, cat_group FROM categories WHERE tombstone = 0").forEach { row ->
        val groupId = row["cat_group"] as? String ?: return@forEach
        val key = categoryKey(groupId, row["name"] as String)
        categoryIds[key] = row["id"] as String
    }
}

internal fun categoryKey(
    groupId: String,
    name: String,
): String = "$groupId\u0000${name.trim().lowercase()}"

internal fun ensureCategory(
    edits: ActualBudgetEdits,
    rawName: String,
    categoryIds: MutableMap<String, String>,
    groups: MutableMap<String, GroupLookup>,
    onCreated: () -> Unit,
): String {
    val parts = rawName.split(':', limit = 2).map { it.trim() }
    val baseGroupName = if (parts.size == 2 && parts[0].isNotEmpty()) parts[0] else "Imported"
    val catName = (if (parts.size == 2) parts[1].ifEmpty { parts[0] } else parts[0]).ifEmpty { "Uncategorized" }
    val existingGroup = groups[baseGroupName.lowercase()]
    val resolvedGroupName =
        when {
            existingGroup == null -> baseGroupName
            existingGroup.isIncome || existingGroup.hidden -> "$baseGroupName (Imported)"
            else -> baseGroupName
        }
    val group =
        groups.getOrPut(resolvedGroupName.lowercase()) {
            GroupLookup(edits.createCategoryGroup(resolvedGroupName, isIncome = false), isIncome = false, hidden = false)
        }
    val key = categoryKey(group.id, catName)
    categoryIds[key]?.let { return it }
    return edits.createCategory(groupId = group.id, name = catName).also {
        categoryIds[key] = it
        onCreated()
    }
}

internal fun existingImportedIdsForAccount(
    db: ActualDatabase,
    accountId: String,
    ids: List<String>,
): MutableSet<String> {
    val found = HashSet<String>()
    ids.chunked(MIGRATION_BATCH_SIZE).forEach { chunk ->
        db
            .query(
                "SELECT imported_id FROM v_transactions WHERE account = ? AND imported_id IN (${chunk.joinToString { "?" }})",
                accountId,
                *chunk.toTypedArray(),
            ).forEach { row ->
                (row["imported_id"] as? String)?.let(found::add)
            }
    }
    return found
}
