package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualBudgetEdits
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.actual.createCategory
import app.tandemforactual.data.actual.createCategoryGroup
import app.tandemforactual.data.actual.manageCategoryGroup
import app.tandemforactual.data.migration.IMPORT_INCOME_CATEGORY
import app.tandemforactual.data.migration.MIGRATION_BATCH_SIZE
import app.tandemforactual.data.migration.StagedTransaction

/** The budget's groups by name and categories by group and name, kept up to date as the import adds to them. */
internal class CategoryLookups {
    val ids = mutableMapOf<String, String>()
    val groups = mutableMapOf<String, GroupLookup>()
}

internal fun loadExistingLookups(
    target: ActualDirectBudget,
    accounts: MutableMap<String, AccountRef>,
    lookups: CategoryLookups,
) {
    target.db.query("SELECT id, name, offbudget FROM accounts WHERE tombstone = 0").forEach { row ->
        accounts[accountKey(row["name"] as String)] =
            AccountRef(row["id"] as String, offBudget = ((row["offbudget"] as? Number)?.toLong() ?: 0L) != 0L)
    }
    target.db.query("SELECT id, name, is_income, hidden FROM category_groups WHERE tombstone = 0").forEach { row ->
        lookups.groups[(row["name"] as String).trim().lowercase()] =
            GroupLookup(
                id = row["id"] as String,
                isIncome = ((row["is_income"] as? Number)?.toLong() ?: 0L) != 0L,
                hidden = ((row["hidden"] as? Number)?.toLong() ?: 0L) != 0L,
            )
    }
    target.db.query("SELECT id, name, cat_group FROM categories WHERE tombstone = 0").forEach { row ->
        val groupId = row["cat_group"] as? String ?: return@forEach
        val key = categoryKey(groupId, row["name"] as String)
        lookups.ids[key] = row["id"] as String
    }
}

internal fun accountKey(name: String): String = name.trim().lowercase()

internal fun categoryKey(
    groupId: String,
    name: String,
): String = "$groupId\u0000${name.trim().lowercase()}"

/**
 * The category for [rawName] (`Group: Name` or a bare name), made when missing. [income] is the source's own marking:
 * those go to the budget's one income group.
 */
internal fun ensureCategory(
    edits: ActualBudgetEdits,
    rawName: String,
    income: Boolean,
    lookups: CategoryLookups,
    onCreated: () -> Unit,
): String {
    val parts = rawName.split(':', limit = 2).map { it.trim() }
    val catName = (if (parts.size == 2) parts[1].ifEmpty { parts[0] } else parts[0]).ifEmpty { "Uncategorized" }
    val group =
        if (income) {
            incomeGroup(edits, lookups.groups)
        } else {
            expenseGroup(
                edits,
                parts
                    .takeIf { it.size == 2 }
                    ?.first()
                    .orEmpty()
                    .ifEmpty { "Imported" },
                lookups.groups,
            )
        }
    val key = categoryKey(group.id, catName)
    return lookups.ids[key]
        ?: createIn(edits, group, catName).also {
            lookups.ids[key] = it
            onCreated()
        }
}

/** Nothing can be added to a hidden group, so it's shown for as long as that takes. */
private fun createIn(
    edits: ActualBudgetEdits,
    group: GroupLookup,
    name: String,
): String {
    if (group.hidden) edits.manageCategoryGroup(group.id, "show", null, null)
    val id = edits.createCategory(groupId = group.id, name = name)
    if (group.hidden) edits.manageCategoryGroup(group.id, "hide", null, null)
    return id
}

private fun incomeGroup(
    edits: ActualBudgetEdits,
    groups: MutableMap<String, GroupLookup>,
): GroupLookup {
    groups.values.firstOrNull { it.isIncome }?.let { return it }
    val taken = IMPORT_INCOME_CATEGORY.lowercase() in groups
    val name = if (taken) "$IMPORT_INCOME_CATEGORY (Imported)" else IMPORT_INCOME_CATEGORY
    return GroupLookup(edits.createCategoryGroup(name, isIncome = true), isIncome = true, hidden = false)
        .also { groups[name.lowercase()] = it }
}

private fun expenseGroup(
    edits: ActualBudgetEdits,
    baseName: String,
    groups: MutableMap<String, GroupLookup>,
): GroupLookup {
    val existing = groups[baseName.lowercase()]
    val name = if (existing != null && (existing.isIncome || existing.hidden)) "$baseName (Imported)" else baseName
    return groups.getOrPut(name.lowercase()) {
        GroupLookup(edits.createCategoryGroup(name, isIncome = false), isIncome = false, hidden = false)
    }
}

internal class ExistingTransaction(
    val id: String,
    val amount: Long,
    val date: Long,
    val transferId: String?,
    /** Whether the user has categorized, reconciled, split or given another payee to it since it was imported. */
    val edited: Boolean,
)

/** What [existingTransaction] reads, for a `WHERE` on `t`. */
internal const val EXISTING_TRANSACTION =
    "SELECT t.id, t.imported_id, t.amount, t.date, t.transfer_id, t.is_parent, t.is_child, t.category, t.reconciled, " +
        "t.imported_payee, p.name AS payee_name, p.transfer_acct FROM v_transactions t LEFT JOIN payees p ON p.id = t.payee "

internal fun existingTransaction(row: Map<String, Any?>): ExistingTransaction {
    fun flag(column: String) = ((row[column] as? Number)?.toLong() ?: 0L) != 0L
    val payee = (row["payee_name"] as? String).orEmpty().trim()
    val original = (row["imported_payee"] as? String).orEmpty().trim()
    return ExistingTransaction(
        id = row["id"] as String,
        amount = (row["amount"] as Number).toLong(),
        date = (row["date"] as Number).toLong(),
        transferId = row["transfer_id"] as? String,
        edited =
            flag("is_parent") || flag("is_child") || flag("reconciled") || row["category"] != null ||
                row["transfer_acct"] != null || !payee.equals(original, ignoreCase = true),
    )
}

/** The transactions already in the budget for [rows], grouped by account id, keyed by account and imported id. */
internal fun existingTransactions(
    db: ActualDatabase,
    rows: Map<String, List<StagedTransaction>>,
): Map<Pair<String, String>, ExistingTransaction> {
    val found = HashMap<Pair<String, String>, ExistingTransaction>()
    rows.forEach { (accountId, staged) ->
        staged.map { it.importedId }.distinct().chunked(MIGRATION_BATCH_SIZE).forEach { chunk ->
            db
                .query(
                    EXISTING_TRANSACTION + "WHERE t.account = ? AND t.imported_id IN (${chunk.joinToString { "?" }})",
                    accountId,
                    *chunk.toTypedArray(),
                ).forEach { found[accountId to (it["imported_id"] as String)] = existingTransaction(it) }
        }
    }
    return found
}
