package app.tandemforactual.ui.feature.budget.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.DELETED_FIELD
import app.tandemforactual.ui.core.HIDDEN_FIELD
import app.tandemforactual.ui.core.IS_INCOME_COLUMN
import app.tandemforactual.ui.core.IS_INCOME_FIELD
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.categoryGroupVisibilityOverridesFor
import app.tandemforactual.ui.core.session.budget.categoryVisibilityOverridesFor
import app.tandemforactual.ui.core.session.budget.deletedCategoryIdsFor
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.categoryGroupId
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.recordName
import kotlinx.serialization.json.JsonObject

/** A category that a deleted category's or group's transactions and budgeted amounts can move to. */
internal data class DeleteDestination(
    val groupName: String,
    val id: String,
    val name: String,
    val balanceMinor: Long?,
    val hidden: Boolean,
    val groupHidden: Boolean,
)

/** The saved categories and groups, with this device's waiting hide, show and delete changes. */
internal class CategoryRecordsView(
    val categoryRecords: List<BudgetRecordEntity>,
    val groupRecords: List<BudgetRecordEntity>,
    val categoryHidden: Map<String, Boolean>,
    val groupHidden: Map<String, Boolean>,
    val deletedCategoryIds: Set<String>,
)

private class SavedCategory(
    val id: String,
    val name: String,
    val groupId: String?,
    val hidden: Boolean,
)

/**
 * As Actual's mobile delete sheet offers: every category of the same kind, hidden ones and those of hidden groups
 * included, without [excludeGroupId] when a group goes or [excludeCategoryId] when a category goes.
 */
internal fun deleteDestinations(
    visibleGroups: List<LiveCategoryGroupSummary>,
    records: CategoryRecordsView,
    isIncome: Boolean,
    excludeGroupId: String?,
    excludeCategoryId: String?,
): List<DeleteDestination> {
    val saved = records.savedCategories()
    val visibleIds = visibleGroups.flatMap { group -> group.categories.map { it.id } }.toSet()
    val shown =
        visibleGroups.filter { it.isIncome == isIncome && it.id != excludeGroupId }.flatMap { group ->
            group.categories.map { DeleteDestination(group.name, it.id, it.name, it.balanceMinor, hidden = false, groupHidden = false) } +
                saved
                    .filter { it.groupId == group.id && it.id !in visibleIds }
                    .map { DeleteDestination(group.name, it.id, it.name, null, it.hidden, groupHidden = false) }
        }
    val inHiddenGroups =
        records
            .hiddenGroups(isIncome)
            .filter { (id, _) -> id != excludeGroupId && visibleGroups.none { it.id == id } }
            .flatMap { (id, name) ->
                saved.filter { it.groupId == id }.map { DeleteDestination(name, it.id, it.name, null, it.hidden, groupHidden = true) }
            }
    return (shown + inHiddenGroups).filter { it.id != excludeCategoryId }
}

/** The chosen destination while it's still offered, since a sync can delete it while the dialog is open. */
internal fun liveDestinationId(
    destinations: List<DeleteDestination>,
    selectedId: String?,
): String? = selectedId?.takeIf { id -> destinations.any { it.id == id } }

@Composable
internal fun rememberDeleteDestinations(
    state: AppState,
    mobileSession: TandemMobileSession,
    visibleGroups: List<LiveCategoryGroupSummary>,
    isIncome: Boolean,
    excludeGroupId: String?,
    excludeCategoryId: String?,
): List<DeleteDestination> {
    val queue = mobileSession.budgetQueue
    val budgetId = state.selectedBudgetId
    val records =
        CategoryRecordsView(
            mobileSession.categoryRecords,
            mobileSession.categoryGroupRecords,
            queue.categoryVisibilityOverridesFor(budgetId),
            queue.categoryGroupVisibilityOverridesFor(budgetId),
            queue.deletedCategoryIdsFor(budgetId),
        )
    return remember(
        visibleGroups,
        records.categoryRecords,
        records.groupRecords,
        records.categoryHidden,
        records.groupHidden,
        records.deletedCategoryIds,
        isIncome,
        excludeGroupId,
        excludeCategoryId,
    ) { deleteDestinations(visibleGroups, records, isIncome, excludeGroupId, excludeCategoryId) }
}

private fun CategoryRecordsView.savedCategories(): List<SavedCategory> =
    categoryRecords.mapNotNull { record ->
        val body = record.liveBody()?.takeIf { record.recordId !in deletedCategoryIds } ?: return@mapNotNull null
        val name = record.recordName() ?: return@mapNotNull null
        val hidden = categoryHidden[record.recordId] ?: body.booleanValue(HIDDEN_FIELD) ?: false
        SavedCategory(record.recordId, name, body.categoryGroupId(), hidden)
    }

private fun CategoryRecordsView.hiddenGroups(isIncome: Boolean): List<Pair<String, String>> =
    groupRecords.mapNotNull { record ->
        val body = record.liveBody() ?: return@mapNotNull null
        val hidden = groupHidden[record.recordId] ?: body.booleanValue(HIDDEN_FIELD) ?: false
        val income = body.booleanValue(IS_INCOME_COLUMN) ?: body.booleanValue(IS_INCOME_FIELD) ?: false
        if (hidden && income == isIncome) record.recordId to (record.recordName() ?: record.recordId) else null
    }

private fun BudgetRecordEntity.liveBody(): JsonObject? =
    recordBody()?.takeIf { !localDeleted && !remoteDeleted && it.booleanValue(DELETED_FIELD) != true }
