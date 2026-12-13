@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.ACCOUNT_FIELD
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.AMOUNT_MINOR_FIELD
import app.tandemforactual.ui.core.ASSIGNED_FIELD
import app.tandemforactual.ui.core.BUDGETED_FIELD
import app.tandemforactual.ui.core.CARRYOVER_FIELD
import app.tandemforactual.ui.core.CATEGORIES_FIELD
import app.tandemforactual.ui.core.CATEGORY_GROUPS_FIELD
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.FROM_CATEGORY_ID_FIELD
import app.tandemforactual.ui.core.ID_FIELD
import app.tandemforactual.ui.core.INVALID_REQUEST_ERROR_CODE
import app.tandemforactual.ui.core.MONTH_FIELD
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.TO_CATEGORY_ID_FIELD
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.formatMonth
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.BudgetReorderKind.REFRESH_CATEGORY_RENAME
import app.tandemforactual.ui.core.session.BudgetReorderKind.RENAME_CATEGORY
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.longValue
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.maskedSignedCurrency
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_mutation_assigned
import app.tandemforactual.ui.generated.resources.sync_mutation_from_category
import app.tandemforactual.ui.generated.resources.sync_mutation_last_synced
import app.tandemforactual.ui.generated.resources.sync_mutation_last_synced_month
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
import app.tandemforactual.ui.generated.resources.sync_mutation_title_show
import app.tandemforactual.ui.generated.resources.sync_mutation_title_switch_budget_type
import app.tandemforactual.ui.generated.resources.sync_mutation_title_update_payee
import app.tandemforactual.ui.generated.resources.sync_mutation_title_update_rollover
import app.tandemforactual.ui.generated.resources.sync_mutation_to_category
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal data class BudgetAmountChange(
    val label: String,
    val before: String,
    val after: String,
)

internal fun budgetMoneyMoveTransitions(
    fromName: String,
    fromBefore: Long,
    toName: String,
    toBefore: Long,
    amount: Long,
    formatAmount: (Long) -> String,
): List<BudgetAmountChange> {
    if (amount <= 0L) return emptyList()
    return listOf(
        BudgetAmountChange(fromName, formatAmount(fromBefore), formatAmount(fromBefore - amount)),
        BudgetAmountChange(toName, formatAmount(toBefore), formatAmount(toBefore + amount)),
    )
}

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
    return when (mutation.kind) {
        BudgetReorderKind.SET_CATEGORY_AMOUNT -> {
            val before = budgetCategoryAssignedMinorFromLastSync(mobileSession, mutation.itemId, monthId) ?: return emptyList()
            val after = payload.longValue(AMOUNT_MINOR_FIELD) ?: return emptyList()
            listOf(
                BudgetAmountChange(
                    mobileSession.categoryRecords.firstOrNull { it.recordId == mutation.itemId }?.recordName()
                        ?: stringResource(Res.string.sync_mutation_assigned),
                    formatAmount(before),
                    formatAmount(after),
                ),
            )
        }

        BudgetReorderKind.MOVE_BUDGET_MONEY -> {
            val fromId = payload.stringValue(FROM_CATEGORY_ID_FIELD) ?: return emptyList()
            val toId = payload.stringValue(TO_CATEGORY_ID_FIELD) ?: return emptyList()
            val amount = payload.longValue(AMOUNT_MINOR_FIELD) ?: return emptyList()
            val fromBefore = budgetCategoryAssignedMinorFromLastSync(mobileSession, fromId, monthId) ?: return emptyList()
            val toBefore = budgetCategoryAssignedMinorFromLastSync(mobileSession, toId, monthId) ?: return emptyList()
            budgetMoneyMoveTransitions(
                mobileSession.categoryRecords.firstOrNull { it.recordId == fromId }?.recordName()
                    ?: stringResource(Res.string.sync_mutation_from_category),
                fromBefore,
                mobileSession.categoryRecords.firstOrNull { it.recordId == toId }?.recordName()
                    ?: stringResource(Res.string.sync_mutation_to_category),
                toBefore,
                amount,
                formatAmount,
            )
        }

        else -> {
            emptyList()
        }
    }
}

internal fun budgetCategoryAssignedMinorFromLastSync(
    mobileSession: TandemMobileSession,
    categoryId: String,
    monthId: String,
): Long? {
    val record =
        mobileSession.selectedBudgetMonthRecord?.takeIf {
            it.recordId == monthId
        } ?: return null
    val month =
        record.remoteJson?.let { raw ->
            runCatching { Json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
        } ?: return null
    val groups = month[CATEGORY_GROUPS_FIELD] as? JsonArray ?: return null
    val category =
        groups.firstNotNullOfOrNull { groupElement ->
            (groupElement as? JsonObject)
                ?.get(CATEGORIES_FIELD)
                ?.let { it as? JsonArray }
                ?.firstNotNullOfOrNull { categoryElement ->
                    (categoryElement as? JsonObject)?.takeIf { it.stringValue(ID_FIELD) == categoryId }
                }
        } ?: return null
    return category.longValue(BUDGETED_FIELD) ?: category.longValue(ASSIGNED_FIELD)
}

internal fun budgetCategoryCarryoverFromLastSync(
    mobileSession: TandemMobileSession,
    categoryId: String,
    monthId: String,
): Boolean? {
    val record =
        mobileSession.selectedBudgetMonthRecord?.takeIf {
            it.recordId == monthId
        } ?: return null
    val month =
        record.remoteJson?.let { raw ->
            runCatching { Json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
        } ?: return null
    val groups = month[CATEGORY_GROUPS_FIELD] as? JsonArray ?: return null
    val category =
        groups.firstNotNullOfOrNull { groupElement ->
            (groupElement as? JsonObject)
                ?.get(CATEGORIES_FIELD)
                ?.let { it as? JsonArray }
                ?.firstNotNullOfOrNull { categoryElement ->
                    (categoryElement as? JsonObject)?.takeIf { it.stringValue(ID_FIELD) == categoryId }
                }
        } ?: return null
    return category.booleanValue(CARRYOVER_FIELD) ?: category.booleanValue("rollover")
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

private fun budgetMutationTitleResource(action: String): StringResource? =
    when (action) {
        "CREATE_CATEGORY_GROUP" -> Res.string.sync_mutation_title_add_category_group
        "RENAME_CATEGORY_GROUP", "REFRESH_CATEGORY_GROUP_RENAME" -> Res.string.sync_mutation_title_rename_category_group
        "CREATE_CATEGORY", "REFRESH_CATEGORY_CREATE" -> Res.string.sync_mutation_title_add_category
        "CREATE_PAYEE" -> Res.string.sync_mutation_title_add_payee
        "CREATE_ACCOUNT" -> Res.string.sync_mutation_title_add_account
        "CLOSE_ACCOUNT" -> Res.string.sync_mutation_title_close_account
        "RENAME_ACCOUNT" -> Res.string.sync_mutation_title_rename_account
        "REOPEN_ACCOUNT" -> Res.string.sync_mutation_title_reopen_account
        "MOVE_ACCOUNT" -> Res.string.sync_mutation_title_reorder_account
        "SET_CATEGORY_AMOUNT" -> Res.string.sync_mutation_title_assign_money
        "SET_CATEGORY_CARRYOVER" -> Res.string.sync_mutation_title_update_rollover
        "COPY_BUDGET_MONTH" -> Res.string.sync_mutation_title_copy_assignments
        "APPLY_BUDGET_TEMPLATE" -> Res.string.sync_mutation_title_apply_template
        "APPLY_GOAL_TEMPLATES" -> Res.string.sync_mutation_title_apply_templates
        "HOLD_BUDGET_NEXT_MONTH" -> Res.string.sync_mutation_title_hold_money
        "RESET_BUDGET_HOLD" -> Res.string.sync_mutation_title_reset_hold
        "MOVE_BUDGET_MONEY" -> Res.string.sync_mutation_title_move_money
        "RENAME_PAYEE" -> Res.string.sync_mutation_title_rename_payee
        "MERGE_PAYEE" -> Res.string.sync_mutation_title_merge_payee
        "DELETE_PAYEE" -> Res.string.sync_mutation_title_delete_payee
        "SET_PAYEE_DEFAULT_CATEGORY" -> Res.string.sync_mutation_title_update_payee
        "SET_CATEGORY_NOTE" -> Res.string.sync_mutation_title_category_note
        "SET_CATEGORY_GROUP_NOTE" -> Res.string.sync_mutation_title_group_note
        "SET_ACCOUNT_NOTE" -> Res.string.sync_mutation_title_account_note
        "SET_MONTH_NOTE" -> Res.string.sync_mutation_title_month_note
        "IMPORT_STATEMENT" -> Res.string.sync_mutation_title_import_transactions
        RENAME_CATEGORY.name, REFRESH_CATEGORY_RENAME.name -> Res.string.sync_mutation_title_rename_category
        "HIDE_CATEGORY", "HIDE_CATEGORY_GROUP" -> Res.string.sync_mutation_title_hide
        "SHOW_CATEGORY", "SHOW_CATEGORY_GROUP" -> Res.string.sync_mutation_title_show
        "MOVE_CATEGORY_TO_GROUP" -> Res.string.sync_mutation_title_move
        "DELETE_CATEGORY" -> Res.string.sync_mutation_title_delete_category
        "DELETE_CATEGORY_GROUP" -> Res.string.sync_mutation_title_delete_category_group
        "CATEGORY", "CATEGORY_GROUP" -> Res.string.sync_mutation_title_reorder
        else -> null
    }

internal fun budgetMutationMonthLabel(monthId: String?): String? {
    val parts = monthId?.split('-') ?: return null
    val year = parts.getOrNull(0)?.toIntOrNull() ?: return null
    val month = parts.getOrNull(1)?.toIntOrNull()?.takeIf { it in 1..12 } ?: return null
    return formatMonth(year, month)
}

@Composable
internal fun budgetMutationLastSyncedAssignment(
    mutation: QueuedBudgetReorder?,
    operation: OutboxOperationEntity?,
    state: AppState,
    mobileSession: TandemMobileSession,
): String? {
    if (
        mutation?.kind != BudgetReorderKind.SET_CATEGORY_AMOUNT ||
        operation?.status != REJECTED_STATUS ||
        operation.lastErrorCode != INVALID_REQUEST_ERROR_CODE
    ) {
        return null
    }
    val monthId = mutationPayload(mutation)?.stringValue(MONTH_FIELD) ?: return null
    val monthRecord =
        mobileSession.selectedBudgetMonthRecord?.takeIf {
            it.budgetId == operation.budgetId && it.recordId == monthId
        } ?: return null
    val month =
        monthRecord.remoteJson?.let { raw ->
            runCatching { Json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
        } ?: return null
    val groups = month[CATEGORY_GROUPS_FIELD] as? kotlinx.serialization.json.JsonArray ?: return null
    val category =
        groups.firstNotNullOfOrNull { groupElement ->
            val categories = (groupElement as? JsonObject)?.get(CATEGORIES_FIELD) as? kotlinx.serialization.json.JsonArray
            categories?.firstNotNullOfOrNull { categoryElement ->
                (categoryElement as? JsonObject)?.takeIf { it.stringValue(ID_FIELD) == mutation.itemId }
            }
        } ?: return null
    val amount = category.longValue(BUDGETED_FIELD) ?: category.longValue(ASSIGNED_FIELD) ?: 0L
    val period = budgetMutationMonthLabel(monthId)
    return when (period) {
        null -> stringResource(Res.string.sync_mutation_last_synced, state.maskedCurrency(amount))
        else -> stringResource(Res.string.sync_mutation_last_synced_month, period, state.maskedCurrency(amount))
    }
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
