package app.tandemforactual.ui.feature.budget.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.BALANCE_FIELD
import app.tandemforactual.ui.core.CATEGORIES_FIELD
import app.tandemforactual.ui.core.CATEGORY_GROUPS_FIELD
import app.tandemforactual.ui.core.DELETED_FIELD
import app.tandemforactual.ui.core.HIDDEN_FIELD
import app.tandemforactual.ui.core.ID_FIELD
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
import app.tandemforactual.ui.core.state.longValue
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.stringValue
import kotlinx.serialization.json.JsonArray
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

/** The selected month's groups and categories in Actual's order, hidden ones included, with each category's balance. */
internal class MonthCategoryLayout(
    val groupOrder: List<String>,
    val categoryOrder: List<String>,
    val balances: Map<String, Long>,
)

/** The saved categories and groups, with this device's waiting hide, show and delete changes. */
internal class CategoryRecordsView(
    val categoryRecords: List<BudgetRecordEntity>,
    val groupRecords: List<BudgetRecordEntity>,
    val categoryHidden: Map<String, Boolean>,
    val groupHidden: Map<String, Boolean>,
    val deletedCategoryIds: Set<String>,
    val layout: MonthCategoryLayout,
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
    val layout = records.layout

    fun SavedCategory.destination(
        groupName: String,
        groupHidden: Boolean,
    ) = DeleteDestination(groupName, id, name, layout.balances[id], hidden, groupHidden)
    val shown =
        visibleGroups.filter { it.isIncome == isIncome && it.id != excludeGroupId }.map { group ->
            group.id to
                inActualOrder(
                    group.categories.map { DeleteDestination(group.name, it.id, it.name, it.balanceMinor, false, groupHidden = false) },
                    saved.filter { it.groupId == group.id && it.id !in visibleIds }.map { it.destination(group.name, groupHidden = false) },
                    layout.categoryOrder,
                    DeleteDestination::id,
                )
        }
    val inHiddenGroups =
        records
            .hiddenGroups(isIncome)
            .filter { (id, _) -> id != excludeGroupId && visibleGroups.none { it.id == id } }
            .map { (id, name) ->
                id to
                    inActualOrder(
                        emptyList(),
                        saved.filter { it.groupId == id }.map { it.destination(name, groupHidden = true) },
                        layout.categoryOrder,
                        DeleteDestination::id,
                    )
            }
    return inActualOrder(shown, inHiddenGroups, layout.groupOrder) { it.first }
        .flatMap { it.second }
        .filter { it.id != excludeCategoryId }
}

/** [shown] as listed, with each of [hidden] placed after what comes before it in Actual's [order], or last when unknown. */
private fun <T> inActualOrder(
    shown: List<T>,
    hidden: List<T>,
    order: List<String>,
    id: (T) -> String,
): List<T> {
    val rank = order.withIndex().associate { (index, value) -> value to index }
    val result = shown.toMutableList()
    hidden.sortedBy { rank[id(it)] ?: Int.MAX_VALUE }.forEach { item ->
        val itemRank = rank[id(item)]
        val after =
            if (itemRank == null) result.lastIndex else result.indexOfLast { other -> rank[id(other)]?.let { it < itemRank } == true }
        result.add(after + 1, item)
    }
    return result
}

/** Where each group and category sits in a budget month's body, and each category's balance that month. */
internal fun monthCategoryLayout(month: JsonObject?): MonthCategoryLayout {
    val groups = (month?.get(CATEGORY_GROUPS_FIELD) as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
    val categories = groups.flatMap { group -> (group[CATEGORIES_FIELD] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject } }
    return MonthCategoryLayout(
        groupOrder = groups.mapNotNull { it.stringValue(ID_FIELD) },
        categoryOrder = categories.mapNotNull { it.stringValue(ID_FIELD) },
        balances =
            categories
                .mapNotNull { category ->
                    val id = category.stringValue(ID_FIELD) ?: return@mapNotNull null
                    category.longValue(BALANCE_FIELD)?.let { id to it }
                }.toMap(),
    )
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
    val monthRecord =
        mobileSession.selectedBudgetMonthRecord?.takeIf { it.budgetId == budgetId && it.recordId == state.selectedMonthId }
    val layout = remember(monthRecord) { monthCategoryLayout(monthRecord?.recordBody()) }
    val records =
        CategoryRecordsView(
            mobileSession.categoryRecords,
            mobileSession.categoryGroupRecords,
            queue.categoryVisibilityOverridesFor(budgetId),
            queue.categoryGroupVisibilityOverridesFor(budgetId),
            queue.deletedCategoryIdsFor(budgetId),
            layout,
        )
    return remember(
        visibleGroups,
        records.categoryRecords,
        records.groupRecords,
        records.categoryHidden,
        records.groupHidden,
        records.deletedCategoryIds,
        layout,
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
