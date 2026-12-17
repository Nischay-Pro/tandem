package app.tandemforactual.ui.core.state

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.CAT_GROUP_COLUMN
import app.tandemforactual.ui.core.DELETED_FIELD
import app.tandemforactual.ui.core.GROUP_FIELD
import app.tandemforactual.ui.core.GROUP_ID_COLUMN
import app.tandemforactual.ui.core.HIDDEN_FIELD
import kotlinx.serialization.json.JsonObject

/** The item [name] would clash with, as Actual compares names: trimmed and ignoring case, skipping [selfId]. */
internal fun nameClash(
    name: String,
    existing: List<NamedItem>,
    selfId: String? = null,
): NamedItem? {
    val clean = name.trim()
    if (clean.isEmpty()) return null
    return existing.firstOrNull { it.id != selfId && it.name.trim().equals(clean, ignoreCase = true) }
}

/** Whether [draft] renames [original], ignoring spaces around it, so Save stays off until something changed. */
internal fun nameChanged(
    draft: String,
    original: String,
): Boolean = draft.trim() != original.trim()

/** Every category in [groupId], hidden ones included, since Actual refuses a name used anywhere in the group. */
internal fun categoriesInGroup(
    groupId: String,
    groups: List<LiveCategoryGroupSummary>,
    categoryRecords: List<BudgetRecordEntity>,
): List<NamedItem> {
    val visible =
        groups
            .firstOrNull { it.id == groupId }
            ?.categories
            .orEmpty()
            .map { NamedItem(it.id, it.name) }
    val hidden = recordCategoriesInGroup(groupId, categoryRecords, hiddenOnly = true)
    return visible + hidden.filter { record -> visible.none { it.id == record.id } }
}

/** The saved categories in [groupId], or only its hidden ones. */
internal fun recordCategoriesInGroup(
    groupId: String,
    categoryRecords: List<BudgetRecordEntity>,
    hiddenOnly: Boolean,
): List<NamedItem> =
    namedRecords(categoryRecords, hiddenOnly) { body ->
        body.categoryGroupId() == groupId
    }

/** The group a saved category belongs to. */
internal fun recordCategoryGroupId(
    categoryId: String,
    categoryRecords: List<BudgetRecordEntity>,
): String? = categoryRecords.firstOrNull { it.recordId == categoryId }?.recordBody()?.categoryGroupId()

/** Every category group, hidden ones included, since Actual refuses a group name used anywhere in the budget. */
internal fun allCategoryGroups(
    groups: List<LiveCategoryGroupSummary>,
    groupRecords: List<BudgetRecordEntity>,
): List<NamedItem> {
    val visible = groups.map { NamedItem(it.id, it.name) }
    val saved = namedRecords(groupRecords, hiddenOnly = false) { true }
    return visible + saved.filter { record -> visible.none { it.id == record.id } }
}

private fun namedRecords(
    records: List<BudgetRecordEntity>,
    hiddenOnly: Boolean,
    belongs: (JsonObject) -> Boolean,
): List<NamedItem> =
    records
        .filter { !it.localDeleted && !it.remoteDeleted }
        .mapNotNull { record ->
            val body = record.recordBody()?.takeIf { it.booleanValue(DELETED_FIELD) != true && it.isListed(hiddenOnly) && belongs(it) }
            body?.let { record.recordName() }?.let { NamedItem(record.recordId, it) }
        }

private fun JsonObject.isListed(hiddenOnly: Boolean): Boolean = !hiddenOnly || booleanValue(HIDDEN_FIELD) == true

/** The group a saved category's body names, under whichever key it was stored. */
internal fun JsonObject.categoryGroupId(): String? =
    stringValue(GROUP_FIELD) ?: stringValue(CAT_GROUP_COLUMN) ?: stringValue(GROUP_ID_COLUMN)
