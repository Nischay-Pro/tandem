package app.tandemforactual.ui.feature.budget.components

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.GROUP_FIELD
import app.tandemforactual.ui.core.GROUP_ID_COLUMN
import app.tandemforactual.ui.core.HIDDEN_FIELD
import app.tandemforactual.ui.core.session.BudgetReorderStatus
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.budgetReorderMovesFor
import app.tandemforactual.ui.core.session.budget.budgetReorderStatus
import app.tandemforactual.ui.core.session.budgetOrderForScreen
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.stringValue

/** Hidden categories and category groups that are shown again when tapped. */
internal class HiddenCategoryLists(
    val hiddenCategoryRecords: List<BudgetRecordEntity>,
    val orderedHiddenCategoryRecords: List<BudgetRecordEntity>,
    val hiddenGroupRecords: List<BudgetRecordEntity>,
    val hiddenCategoryMoveStatus: BudgetReorderStatus,
)

/** The category groups that are hidden, counting a waiting hide or show over what Actual last said. */
internal fun hiddenGroupsAmong(
    records: List<BudgetRecordEntity>,
    visibilityOverrides: Map<String, Boolean>,
): List<BudgetRecordEntity> =
    records.filter { record -> visibilityOverrides[record.recordId] ?: (record.recordBody()?.booleanValue(HIDDEN_FIELD) == true) }

/** The categories that are hidden, counting a waiting hide or show, and not those waiting to be deleted. */
internal fun hiddenCategoriesAmong(
    records: List<BudgetRecordEntity>,
    visibilityOverrides: Map<String, Boolean>,
    deletedIds: Set<String>,
): List<BudgetRecordEntity> =
    records.filter { record ->
        record.recordId !in deletedIds &&
            (visibilityOverrides[record.recordId] ?: record.recordBody()?.booleanValue(HIDDEN_FIELD) ?: false)
    }

/** The id of the group a category record belongs to. */
internal fun BudgetRecordEntity.categoryGroupId(): String? =
    recordBody()?.let { it.stringValue(GROUP_FIELD) ?: it.stringValue(GROUP_ID_COLUMN) }

/** The order of [group]'s shown categories, as a waiting reorder already left them. */
internal fun TandemMobileSession.categoryOrderOf(
    budgetId: String,
    group: LiveCategoryGroupSummary?,
): List<String> =
    group
        ?.let {
            budgetOrderForScreen(
                it.categories.map(LiveCategorySummary::id),
                budgetQueue.budgetReorderStatus(budgetId, it.id),
                budgetQueue.budgetReorderMovesFor(budgetId, it.id),
            )
        }.orEmpty()
