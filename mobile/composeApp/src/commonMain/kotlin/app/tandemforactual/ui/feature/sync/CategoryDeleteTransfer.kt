package app.tandemforactual.ui.feature.sync

import androidx.compose.runtime.Composable
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.categoryGroupId
import app.tandemforactual.ui.core.state.isIncomeGroup
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_dot_pair
import app.tandemforactual.ui.generated.resources.sync_mutation_another_category
import app.tandemforactual.ui.generated.resources.sync_mutation_delete_moves_group
import app.tandemforactual.ui.generated.resources.sync_mutation_delete_moves_transactions
import app.tandemforactual.ui.generated.resources.sync_mutation_delete_moves_transactions_and_budget
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * What a queued delete with a transfer category moves there, as Actual's deleteCategory and deleteCategoryGroup do: an
 * expense category's transactions and budgeted amounts, an income category's transactions only, and a group's
 * categories' transactions and budgeted amounts. Null for a delete without a transfer and for any other change.
 */
internal fun deleteTransferResource(
    move: QueuedBudgetReorder,
    income: Boolean,
): StringResource? =
    when {
        move.targetId == null -> null
        move.kind == BudgetReorderKind.DELETE_CATEGORY_GROUP -> Res.string.sync_mutation_delete_moves_group
        move.kind != BudgetReorderKind.DELETE_CATEGORY -> null
        income -> Res.string.sync_mutation_delete_moves_transactions
        else -> Res.string.sync_mutation_delete_moves_transactions_and_budget
    }

/** Whether [categoryId] sits in an income group. */
internal fun isIncomeCategory(
    categoryId: String,
    categoryRecords: List<BudgetRecordEntity>,
    groupRecords: List<BudgetRecordEntity>,
): Boolean {
    val groupId = categoryRecords.firstOrNull { it.recordId == categoryId }?.recordBody()?.categoryGroupId()
    return groupRecords.firstOrNull { it.recordId == groupId }?.recordBody()?.isIncomeGroup() == true
}

/** [this] change's description, followed by where its delete moves the category's transactions and budget, if anywhere. */
@Composable
internal fun String.withDeleteTransfer(
    move: QueuedBudgetReorder,
    mobileSession: TandemMobileSession,
): String {
    val income = isIncomeCategory(move.itemId, mobileSession.categoryRecords, mobileSession.categoryGroupRecords)
    val resource = deleteTransferResource(move, income) ?: return this
    val target =
        mobileSession.categoryRecords.firstOrNull { it.recordId == move.targetId }?.recordName()
            ?: stringResource(Res.string.sync_mutation_another_category)
    return stringResource(Res.string.session_dot_pair, this, stringResource(resource, target))
}
