@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync
import androidx.compose.runtime.Composable
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.ACCOUNT_FIELD
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.AMOUNT_MINOR_FIELD
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.FROM_CATEGORY_ID_FIELD
import app.tandemforactual.ui.core.MONTH_FIELD
import app.tandemforactual.ui.core.TO_BUDGET_ID
import app.tandemforactual.ui.core.TO_CATEGORY_ID_FIELD
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.formatMonth
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.BudgetReorderKind.REFRESH_CATEGORY_RENAME
import app.tandemforactual.ui.core.session.BudgetReorderKind.RENAME_CATEGORY
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.undoneMove
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.longValue
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.maskedSignedCurrency
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_mutation_assigned
import app.tandemforactual.ui.generated.resources.sync_mutation_from_category
import app.tandemforactual.ui.generated.resources.sync_mutation_title_account_note
import app.tandemforactual.ui.generated.resources.sync_mutation_title_add_account
import app.tandemforactual.ui.generated.resources.sync_mutation_title_add_category
import app.tandemforactual.ui.generated.resources.sync_mutation_title_add_category_group
import app.tandemforactual.ui.generated.resources.sync_mutation_title_add_payee
import app.tandemforactual.ui.generated.resources.sync_mutation_title_apply_template
import app.tandemforactual.ui.generated.resources.sync_mutation_title_apply_templates
import app.tandemforactual.ui.generated.resources.sync_mutation_title_assign_money
import app.tandemforactual.ui.generated.resources.sync_mutation_title_category_note
import app.tandemforactual.ui.generated.resources.sync_mutation_title_close_account
import app.tandemforactual.ui.generated.resources.sync_mutation_title_copy_assignments
import app.tandemforactual.ui.generated.resources.sync_mutation_title_delete_category
import app.tandemforactual.ui.generated.resources.sync_mutation_title_delete_category_group
import app.tandemforactual.ui.generated.resources.sync_mutation_title_delete_payee
import app.tandemforactual.ui.generated.resources.sync_mutation_title_disable_auto_hold
import app.tandemforactual.ui.generated.resources.sync_mutation_title_group_note
import app.tandemforactual.ui.generated.resources.sync_mutation_title_hide
import app.tandemforactual.ui.generated.resources.sync_mutation_title_hold_money
import app.tandemforactual.ui.generated.resources.sync_mutation_title_import_transactions
import app.tandemforactual.ui.generated.resources.sync_mutation_title_merge_payee
import app.tandemforactual.ui.generated.resources.sync_mutation_title_month_note
import app.tandemforactual.ui.generated.resources.sync_mutation_title_move
import app.tandemforactual.ui.generated.resources.sync_mutation_title_move_money
import app.tandemforactual.ui.generated.resources.sync_mutation_title_rename_account
import app.tandemforactual.ui.generated.resources.sync_mutation_title_rename_category
import app.tandemforactual.ui.generated.resources.sync_mutation_title_rename_category_group
import app.tandemforactual.ui.generated.resources.sync_mutation_title_rename_payee
import app.tandemforactual.ui.generated.resources.sync_mutation_title_reopen_account
import app.tandemforactual.ui.generated.resources.sync_mutation_title_reorder
import app.tandemforactual.ui.generated.resources.sync_mutation_title_reorder_account
import app.tandemforactual.ui.generated.resources.sync_mutation_title_reorder_all
import app.tandemforactual.ui.generated.resources.sync_mutation_title_reset_hold
import app.tandemforactual.ui.generated.resources.sync_mutation_title_restore_category
import app.tandemforactual.ui.generated.resources.sync_mutation_title_show
import app.tandemforactual.ui.generated.resources.sync_mutation_title_switch_budget_type
import app.tandemforactual.ui.generated.resources.sync_mutation_title_update_payee
import app.tandemforactual.ui.generated.resources.sync_mutation_title_update_rollover
import app.tandemforactual.ui.generated.resources.sync_mutation_to_budget_cap
import app.tandemforactual.ui.generated.resources.sync_mutation_to_category
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun budgetMutationAmountChanges(
    mutation: QueuedBudgetReorder?,
    state: AppState,
    mobileSession: TandemMobileSession,
): List<BudgetAmountChange> {
    mutation ?: return emptyList()
    val payload = mutationPayload(mutation) ?: return emptyList()
    val monthId = payload.stringValue(MONTH_FIELD) ?: return emptyList()
    val formatAmount: (Long) -> String = state::maskedCurrency
    val changes =
        when (mutation.kind) {
            BudgetReorderKind.SET_CATEGORY_AMOUNT -> categoryAmountChange(mutation, payload, monthId, mobileSession, formatAmount)
            BudgetReorderKind.MOVE_BUDGET_MONEY -> budgetMoneyMoveChanges(payload, monthId, mobileSession, formatAmount)
            else -> emptyList()
        }
    return changes.map { it.copy(hidden = state.privacyModeEnabled) }
}

@Composable
private fun categoryAmountChange(
    mutation: QueuedBudgetReorder,
    payload: JsonObject,
    monthId: String,
    mobileSession: TandemMobileSession,
    formatAmount: (Long) -> String,
): List<BudgetAmountChange> {
    val before = budgetCategoryAssignedMinorFromLastSync(mobileSession, mutation.itemId, monthId) ?: return emptyList()
    val after = payload.longValue(AMOUNT_MINOR_FIELD) ?: return emptyList()
    return listOf(
        BudgetAmountChange(
            mobileSession.shownCategoryName(mutation.itemId)
                ?: stringResource(Res.string.sync_mutation_assigned),
            formatAmount(before),
            formatAmount(after),
        ),
    )
}

/** Each category's assigned amount before and after a move or its undo. To budget has none, so it isn't listed. */
@Composable
private fun budgetMoneyMoveChanges(
    payload: JsonObject,
    monthId: String,
    mobileSession: TandemMobileSession,
    formatAmount: (Long) -> String,
): List<BudgetAmountChange> {
    val fromId = payload.stringValue(FROM_CATEGORY_ID_FIELD) ?: return emptyList()
    val toId = payload.stringValue(TO_CATEGORY_ID_FIELD) ?: return emptyList()
    val amount = payload.longValue(AMOUNT_MINOR_FIELD) ?: return emptyList()
    if (amount <= 0L) return emptyList()
    val undone = payload.undoneMove()
    val fromFallback = stringResource(Res.string.sync_mutation_from_category)
    val toFallback = stringResource(Res.string.sync_mutation_to_category)
    return listOf(
        MoveSide(fromId, fromFallback, undone?.toAssigned, -amount),
        MoveSide(toId, toFallback, undone?.fromAssigned, amount),
    ).filter { it.id != TO_BUDGET_ID }
        .mapNotNull { side ->
            val before = budgetCategoryAssignedMinorFromLastSync(mobileSession, side.id, monthId) ?: return@mapNotNull null
            BudgetAmountChange(
                mobileSession.shownCategoryName(side.id) ?: side.fallbackName,
                formatAmount(before),
                formatAmount(side.restored ?: (before + side.change)),
            )
        }
}

private class MoveSide(
    val id: String,
    val fallbackName: String,
    val restored: Long?,
    val change: Long,
)

/** For a move out of To budget, that Actual moves no more than To budget has when it arrives. */
@Composable
internal fun toBudgetCapNote(mutation: QueuedBudgetReorder?): String? {
    val payload = mutation?.takeIf { it.kind == BudgetReorderKind.MOVE_BUDGET_MONEY }?.let(::mutationPayload)
    val fromToBudget = payload?.stringValue(FROM_CATEGORY_ID_FIELD) == TO_BUDGET_ID && payload.undoneMove() == null
    return if (fromToBudget) stringResource(Res.string.sync_mutation_to_budget_cap) else null
}

@Composable
internal fun budgetMutationTitle(
    action: String,
    itemName: String,
): String =
    when (action) {
        "SET_ORDER" -> stringResource(Res.string.sync_mutation_title_reorder_all)
        "SET_BUDGET_TYPE" -> stringResource(Res.string.sync_mutation_title_switch_budget_type)
        else -> budgetMutationTitleResource(action)?.let { stringResource(it, itemName) } ?: itemName
    }

private fun budgetMutationTitleResource(action: String): StringResource? = budgetMutationTitleResources[action]

private val budgetMutationTitleResources =
    mapOf(
        "CREATE_CATEGORY_GROUP" to Res.string.sync_mutation_title_add_category_group,
        "RENAME_CATEGORY_GROUP" to Res.string.sync_mutation_title_rename_category_group,
        "REFRESH_CATEGORY_GROUP_RENAME" to Res.string.sync_mutation_title_rename_category_group,
        "CREATE_CATEGORY" to Res.string.sync_mutation_title_add_category,
        "REFRESH_CATEGORY_CREATE" to Res.string.sync_mutation_title_add_category,
        "CREATE_PAYEE" to Res.string.sync_mutation_title_add_payee,
        "CREATE_ACCOUNT" to Res.string.sync_mutation_title_add_account,
        "CLOSE_ACCOUNT" to Res.string.sync_mutation_title_close_account,
        "RENAME_ACCOUNT" to Res.string.sync_mutation_title_rename_account,
        "REOPEN_ACCOUNT" to Res.string.sync_mutation_title_reopen_account,
        "MOVE_ACCOUNT" to Res.string.sync_mutation_title_reorder_account,
        "SET_CATEGORY_AMOUNT" to Res.string.sync_mutation_title_assign_money,
        "SET_CATEGORY_CARRYOVER" to Res.string.sync_mutation_title_update_rollover,
        "COPY_BUDGET_MONTH" to Res.string.sync_mutation_title_copy_assignments,
        "APPLY_BUDGET_TEMPLATE" to Res.string.sync_mutation_title_apply_template,
        "APPLY_GOAL_TEMPLATES" to Res.string.sync_mutation_title_apply_templates,
        "HOLD_BUDGET_NEXT_MONTH" to Res.string.sync_mutation_title_hold_money,
        "RESET_BUDGET_HOLD" to Res.string.sync_mutation_title_reset_hold,
        "RESET_INCOME_CARRYOVER" to Res.string.sync_mutation_title_disable_auto_hold,
        "MOVE_BUDGET_MONEY" to Res.string.sync_mutation_title_move_money,
        "RENAME_PAYEE" to Res.string.sync_mutation_title_rename_payee,
        "MERGE_PAYEE" to Res.string.sync_mutation_title_merge_payee,
        "DELETE_PAYEE" to Res.string.sync_mutation_title_delete_payee,
        "SET_PAYEE_DEFAULT_CATEGORY" to Res.string.sync_mutation_title_update_payee,
        "SET_CATEGORY_NOTE" to Res.string.sync_mutation_title_category_note,
        "SET_CATEGORY_GROUP_NOTE" to Res.string.sync_mutation_title_group_note,
        "SET_ACCOUNT_NOTE" to Res.string.sync_mutation_title_account_note,
        "SET_MONTH_NOTE" to Res.string.sync_mutation_title_month_note,
        "IMPORT_STATEMENT" to Res.string.sync_mutation_title_import_transactions,
        RENAME_CATEGORY.name to Res.string.sync_mutation_title_rename_category,
        REFRESH_CATEGORY_RENAME.name to Res.string.sync_mutation_title_rename_category,
        "HIDE_CATEGORY" to Res.string.sync_mutation_title_hide,
        "HIDE_CATEGORY_GROUP" to Res.string.sync_mutation_title_hide,
        "SHOW_CATEGORY" to Res.string.sync_mutation_title_show,
        "SHOW_CATEGORY_GROUP" to Res.string.sync_mutation_title_show,
        "MOVE_CATEGORY_TO_GROUP" to Res.string.sync_mutation_title_move,
        "DELETE_CATEGORY" to Res.string.sync_mutation_title_delete_category,
        "RESTORE_CATEGORY" to Res.string.sync_mutation_title_restore_category,
        "DELETE_CATEGORY_GROUP" to Res.string.sync_mutation_title_delete_category_group,
        "CATEGORY" to Res.string.sync_mutation_title_reorder,
        "CATEGORY_GROUP" to Res.string.sync_mutation_title_reorder,
    )

internal fun budgetMutationMonthLabel(monthId: String?): String? {
    val parts = monthId?.split('-') ?: return null
    val year = parts.getOrNull(0)?.toIntOrNull() ?: return null
    val month = parts.getOrNull(1)?.toIntOrNull()?.takeIf { it in 1..12 } ?: return null
    return formatMonth(year, month)
}

internal fun transactionIdentity(
    operation: OutboxOperationEntity,
    transaction: TransactionItem?,
    state: AppState,
    mobileSession: TandemMobileSession,
): String? {
    val version =
        (operation.optimisticJson ?: operation.baseSnapshotJson)
            ?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() }
    val date = transaction?.dateLabel ?: version?.stringValue(DATE_FIELD)?.let(::formatLiveDate)
    val amount = (transaction?.amountMinorUnits ?: version?.longValue(AMOUNT_FIELD))?.let(state::maskedSignedCurrency)
    val account =
        version?.stringValue(ACCOUNT_FIELD)?.let { id ->
            mobileSession.accountRecords.firstOrNull { it.recordId == id }?.recordName()
        }
    return listOfNotNull(date, amount, account).joinToString(" · ").ifBlank { null }
}

internal fun mutationPayload(mutation: QueuedBudgetReorder): JsonObject? =
    mutation.payloadJson?.let { raw -> runCatching { Json.parseToJsonElement(raw) as? JsonObject }.getOrNull() }

@Composable
private fun TandemMobileSession.shownCategoryName(id: String): String? =
    categoryRecords
        .firstOrNull { it.recordId == id }
        ?.recordName()
        ?.let { maskedName(it) }
