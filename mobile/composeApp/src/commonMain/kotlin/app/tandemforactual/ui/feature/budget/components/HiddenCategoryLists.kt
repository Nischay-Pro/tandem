package app.tandemforactual.ui.feature.budget.components

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.session.BudgetReorderStatus

/** Hidden categories and category groups that are shown again when tapped. */
internal class HiddenCategoryLists(
    val hiddenCategoryRecords: List<BudgetRecordEntity>,
    val orderedHiddenCategoryRecords: List<BudgetRecordEntity>,
    val hiddenGroupRecords: List<BudgetRecordEntity>,
    val hiddenCategoryMoveStatus: BudgetReorderStatus,
)
