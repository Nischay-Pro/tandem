@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.AMOUNT_MINOR_FIELD
import app.tandemforactual.ui.core.ASSIGNMENTS_FIELD
import app.tandemforactual.ui.core.ENABLED_FIELD
import app.tandemforactual.ui.core.FORCE_FIELD
import app.tandemforactual.ui.core.FROM_CATEGORY_ID_FIELD
import app.tandemforactual.ui.core.MONTH_FIELD
import app.tandemforactual.ui.core.NAME_FIELD
import app.tandemforactual.ui.core.TARGET_PAYEE_ID_FIELD
import app.tandemforactual.ui.core.TO_CATEGORY_ID_FIELD
import app.tandemforactual.ui.core.TRACKING_BUDGET_TYPE
import app.tandemforactual.ui.core.TRANSACTIONS_FIELD
import app.tandemforactual.ui.core.TYPE_FIELD
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.orderBatchScopes
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.longValue
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_dot_pair
import app.tandemforactual.ui.generated.resources.sync_mutation_another_payee
import app.tandemforactual.ui.generated.resources.sync_mutation_budget_change
import app.tandemforactual.ui.generated.resources.sync_mutation_budget_type_envelope
import app.tandemforactual.ui.generated.resources.sync_mutation_budget_type_item_envelope
import app.tandemforactual.ui.generated.resources.sync_mutation_budget_type_item_tracking
import app.tandemforactual.ui.generated.resources.sync_mutation_budget_type_tracking
import app.tandemforactual.ui.generated.resources.sync_mutation_category_fallback
import app.tandemforactual.ui.generated.resources.sync_mutation_change_add_account
import app.tandemforactual.ui.generated.resources.sync_mutation_change_add_category
import app.tandemforactual.ui.generated.resources.sync_mutation_change_add_category_group
import app.tandemforactual.ui.generated.resources.sync_mutation_change_add_category_to
import app.tandemforactual.ui.generated.resources.sync_mutation_change_add_payee
import app.tandemforactual.ui.generated.resources.sync_mutation_change_apply_template
import app.tandemforactual.ui.generated.resources.sync_mutation_change_apply_template_count
import app.tandemforactual.ui.generated.resources.sync_mutation_change_apply_templates
import app.tandemforactual.ui.generated.resources.sync_mutation_change_assign
import app.tandemforactual.ui.generated.resources.sync_mutation_change_budget_type
import app.tandemforactual.ui.generated.resources.sync_mutation_change_carry_off
import app.tandemforactual.ui.generated.resources.sync_mutation_change_carry_on
import app.tandemforactual.ui.generated.resources.sync_mutation_change_change_order
import app.tandemforactual.ui.generated.resources.sync_mutation_change_close_account
import app.tandemforactual.ui.generated.resources.sync_mutation_change_copy
import app.tandemforactual.ui.generated.resources.sync_mutation_change_copy_into
import app.tandemforactual.ui.generated.resources.sync_mutation_change_delete_category
import app.tandemforactual.ui.generated.resources.sync_mutation_change_delete_category_group
import app.tandemforactual.ui.generated.resources.sync_mutation_change_delete_payee
import app.tandemforactual.ui.generated.resources.sync_mutation_change_finish_adding
import app.tandemforactual.ui.generated.resources.sync_mutation_change_hide
import app.tandemforactual.ui.generated.resources.sync_mutation_change_hold
import app.tandemforactual.ui.generated.resources.sync_mutation_change_hold_from
import app.tandemforactual.ui.generated.resources.sync_mutation_change_import
import app.tandemforactual.ui.generated.resources.sync_mutation_change_merge_payee
import app.tandemforactual.ui.generated.resources.sync_mutation_change_move_money
import app.tandemforactual.ui.generated.resources.sync_mutation_change_move_to_group
import app.tandemforactual.ui.generated.resources.sync_mutation_change_note
import app.tandemforactual.ui.generated.resources.sync_mutation_change_order
import app.tandemforactual.ui.generated.resources.sync_mutation_change_overwrite
import app.tandemforactual.ui.generated.resources.sync_mutation_change_payee_default_category
import app.tandemforactual.ui.generated.resources.sync_mutation_change_release_hold
import app.tandemforactual.ui.generated.resources.sync_mutation_change_rename
import app.tandemforactual.ui.generated.resources.sync_mutation_change_rename_account
import app.tandemforactual.ui.generated.resources.sync_mutation_change_rename_payee
import app.tandemforactual.ui.generated.resources.sync_mutation_change_reopen_account
import app.tandemforactual.ui.generated.resources.sync_mutation_change_show
import app.tandemforactual.ui.generated.resources.sync_mutation_group_fallback
import app.tandemforactual.ui.generated.resources.sync_mutation_import_transaction_count
import app.tandemforactual.ui.generated.resources.sync_mutation_money_fallback
import app.tandemforactual.ui.generated.resources.sync_mutation_money_label
import app.tandemforactual.ui.generated.resources.sync_mutation_new_name_fallback
import app.tandemforactual.ui.generated.resources.sync_mutation_new_name_short
import app.tandemforactual.ui.generated.resources.sync_mutation_off
import app.tandemforactual.ui.generated.resources.sync_mutation_on
import app.tandemforactual.ui.generated.resources.sync_mutation_rollover_off
import app.tandemforactual.ui.generated.resources.sync_mutation_rollover_on
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_add_account
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_add_category
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_add_group
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_add_payee
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_apply_template
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_apply_templates
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_change
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_close_account
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_copy_last_month
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_edit_note
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_hide
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_hold
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_import_transactions
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_merge_payee
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_release_hold
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_rename
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_reopen_account
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_reorder
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_set_default_category
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_show
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_switch
import app.tandemforactual.ui.generated.resources.sync_mutation_transactions_fallback
import app.tandemforactual.ui.generated.resources.sync_value_delete
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun budgetMutationItemName(
    mutation: QueuedBudgetReorder?,
    operation: OutboxOperationEntity?,
    mobileSession: TandemMobileSession,
    liveBudgetMonth: LiveBudgetMonthSummary? = null,
): String {
    val itemId = mutation?.itemId ?: operation?.recordId
    val records =
        mobileSession.categoryRecords + mobileSession.categoryGroupRecords +
            mobileSession.accountRecords + mobileSession.payeeRecords
    val storedName = itemId?.let { id -> records.firstOrNull { it.recordId == id }?.recordName() }
    val monthName =
        itemId?.let { id ->
            liveBudgetMonth?.groups?.firstNotNullOfOrNull { group ->
                group.categories.firstOrNull { it.id == id }?.name
            }
        }
    val budgetType =
        if (mutation != null && mutation.kind == BudgetReorderKind.SET_BUDGET_TYPE) {
            stringResource(
                if (mutationPayload(mutation)?.stringValue(TYPE_FIELD) == TRACKING_BUDGET_TYPE) {
                    Res.string.sync_mutation_budget_type_item_tracking
                } else {
                    Res.string.sync_mutation_budget_type_item_envelope
                },
            )
        } else {
            null
        }
    val imported =
        (mutation?.takeIf { it.kind == BudgetReorderKind.IMPORT_STATEMENT }?.let(::mutationPayload)?.get(TRANSACTIONS_FIELD) as? JsonArray)
            ?.size
            ?.let { pluralStringResource(Res.plurals.sync_mutation_import_transaction_count, it, formatInteger(it)) }
    return storedName ?: monthName ?: budgetType ?: imported ?: mutation?.name ?: stringResource(Res.string.sync_mutation_budget_change)
}

@Composable
internal fun budgetMutationChangeTitle(
    mutation: QueuedBudgetReorder,
    itemName: String,
    state: AppState,
    mobileSession: TandemMobileSession,
): String {
    val payload = mutationPayload(mutation)
    val month = budgetMutationMonthLabel(payload?.stringValue(MONTH_FIELD))
    val categoryFallback = stringResource(Res.string.sync_mutation_category_fallback)
    val categoryName: (String?) -> String = { id ->
        id?.let { key -> mobileSession.categoryRecords.firstOrNull { it.recordId == key }?.recordName() } ?: categoryFallback
    }
    val target = payload?.longValue(AMOUNT_MINOR_FIELD)?.let(state::maskedCurrency)
    val money = target ?: stringResource(Res.string.sync_mutation_money_fallback)
    val newName = payload?.stringValue(NAME_FIELD) ?: mutation.name ?: stringResource(Res.string.sync_mutation_new_name_fallback)
    return when (mutation.kind) {
        BudgetReorderKind.SET_CATEGORY_AMOUNT -> {
            stringResource(Res.string.sync_mutation_change_assign, money, itemName).withMonth(month)
        }

        BudgetReorderKind.SET_CATEGORY_CARRYOVER -> {
            val carry = payload?.booleanValue(ENABLED_FIELD) == true
            stringResource(if (carry) Res.string.sync_mutation_change_carry_on else Res.string.sync_mutation_change_carry_off, itemName)
                .withMonth(month)
        }

        BudgetReorderKind.MOVE_BUDGET_MONEY -> {
            stringResource(
                Res.string.sync_mutation_change_move_money,
                money,
                categoryName(payload?.stringValue(FROM_CATEGORY_ID_FIELD)),
                categoryName(payload?.stringValue(TO_CATEGORY_ID_FIELD)),
            ).withMonth(month)
        }

        BudgetReorderKind.COPY_BUDGET_MONTH -> {
            month?.let { stringResource(Res.string.sync_mutation_change_copy_into, it) }
                ?: stringResource(Res.string.sync_mutation_change_copy)
        }

        BudgetReorderKind.APPLY_BUDGET_TEMPLATE -> {
            val count = (payload?.get(ASSIGNMENTS_FIELD) as? kotlinx.serialization.json.JsonArray)?.size
            (
                count?.let { pluralStringResource(Res.plurals.sync_mutation_change_apply_template_count, it, it) }
                    ?: stringResource(Res.string.sync_mutation_change_apply_template)
            ).withMonth(month)
        }

        BudgetReorderKind.APPLY_GOAL_TEMPLATES -> {
            val force = payload?.booleanValue(FORCE_FIELD) == true
            stringResource(if (force) Res.string.sync_mutation_change_overwrite else Res.string.sync_mutation_change_apply_templates)
                .withMonth(month)
        }

        BudgetReorderKind.HOLD_BUDGET_NEXT_MONTH -> {
            month?.let { stringResource(Res.string.sync_mutation_change_hold_from, money, it) }
                ?: stringResource(Res.string.sync_mutation_change_hold, money)
        }

        BudgetReorderKind.RESET_BUDGET_HOLD -> {
            stringResource(Res.string.sync_mutation_change_release_hold).withMonth(month)
        }

        BudgetReorderKind.RENAME_CATEGORY, BudgetReorderKind.REFRESH_CATEGORY_RENAME,
        BudgetReorderKind.RENAME_CATEGORY_GROUP, BudgetReorderKind.REFRESH_CATEGORY_GROUP_RENAME,
        -> {
            stringResource(Res.string.sync_mutation_change_rename, itemName, newName)
        }

        BudgetReorderKind.SET_CATEGORY_NOTE, BudgetReorderKind.SET_CATEGORY_GROUP_NOTE,
        BudgetReorderKind.SET_ACCOUNT_NOTE, BudgetReorderKind.SET_MONTH_NOTE,
        -> {
            stringResource(Res.string.sync_mutation_change_note, itemName)
        }

        BudgetReorderKind.SET_ORDER -> {
            val lists = mutation.orderBatchScopes().size
            pluralStringResource(Res.plurals.sync_mutation_change_order, lists, lists)
        }

        else -> {
            budgetStructureChangeTitle(mutation, itemName, payload, mobileSession)
        }
    }
}

@Composable
private fun String.withMonth(month: String?): String = month?.let { stringResource(Res.string.session_dot_pair, this, it) } ?: this

@Composable
private fun budgetStructureChangeTitle(
    mutation: QueuedBudgetReorder,
    itemName: String,
    payload: JsonObject?,
    mobileSession: TandemMobileSession,
): String {
    val groupFallback = stringResource(Res.string.sync_mutation_group_fallback)
    val groupName: (String?) -> String = { id ->
        id?.let { key -> mobileSession.categoryGroupRecords.firstOrNull { it.recordId == key }?.recordName() } ?: groupFallback
    }
    val namedTitle = budgetStructureTitleResource(mutation.kind)
    if (namedTitle != null) return stringResource(namedTitle, itemName)
    return when (mutation.kind) {
        BudgetReorderKind.CREATE_CATEGORY -> {
            mutation.parentGroupId?.let { stringResource(Res.string.sync_mutation_change_add_category_to, itemName, groupName(it)) }
                ?: stringResource(Res.string.sync_mutation_change_add_category, itemName)
        }

        BudgetReorderKind.MOVE_CATEGORY_TO_GROUP -> {
            stringResource(Res.string.sync_mutation_change_move_to_group, itemName, groupName(mutation.targetId ?: mutation.parentGroupId))
        }

        BudgetReorderKind.RENAME_ACCOUNT -> {
            stringResource(Res.string.sync_mutation_change_rename_account, payload?.stringValue(NAME_FIELD) ?: mutation.name ?: itemName)
        }

        BudgetReorderKind.RENAME_PAYEE -> {
            stringResource(Res.string.sync_mutation_change_rename_payee, payload?.stringValue(NAME_FIELD) ?: mutation.name ?: itemName)
        }

        BudgetReorderKind.MERGE_PAYEE -> {
            stringResource(
                Res.string.sync_mutation_change_merge_payee,
                itemName,
                payload?.stringValue(TARGET_PAYEE_ID_FIELD) ?: stringResource(Res.string.sync_mutation_another_payee),
            )
        }

        BudgetReorderKind.IMPORT_STATEMENT -> {
            stringResource(
                Res.string.sync_mutation_change_import,
                itemName.ifBlank { stringResource(Res.string.sync_mutation_transactions_fallback) },
            )
        }

        BudgetReorderKind.SET_BUDGET_TYPE -> {
            stringResource(Res.string.sync_mutation_change_budget_type, budgetTypeName(payload?.stringValue(TYPE_FIELD)))
        }

        else -> {
            stringResource(Res.string.sync_mutation_budget_change)
        }
    }
}

private fun budgetStructureTitleResource(kind: BudgetReorderKind): StringResource? =
    when (kind) {
        BudgetReorderKind.CREATE_CATEGORY_GROUP -> {
            Res.string.sync_mutation_change_add_category_group
        }

        BudgetReorderKind.HIDE_CATEGORY, BudgetReorderKind.HIDE_CATEGORY_GROUP -> {
            Res.string.sync_mutation_change_hide
        }

        BudgetReorderKind.SHOW_CATEGORY, BudgetReorderKind.SHOW_CATEGORY_GROUP -> {
            Res.string.sync_mutation_change_show
        }

        BudgetReorderKind.DELETE_CATEGORY -> {
            Res.string.sync_mutation_change_delete_category
        }

        BudgetReorderKind.DELETE_CATEGORY_GROUP -> {
            Res.string.sync_mutation_change_delete_category_group
        }

        BudgetReorderKind.CREATE_PAYEE -> {
            Res.string.sync_mutation_change_add_payee
        }

        BudgetReorderKind.CREATE_ACCOUNT -> {
            Res.string.sync_mutation_change_add_account
        }

        BudgetReorderKind.CLOSE_ACCOUNT -> {
            Res.string.sync_mutation_change_close_account
        }

        BudgetReorderKind.REOPEN_ACCOUNT -> {
            Res.string.sync_mutation_change_reopen_account
        }

        BudgetReorderKind.MOVE_ACCOUNT -> {
            Res.string.sync_mutation_change_change_order
        }

        BudgetReorderKind.DELETE_PAYEE -> {
            Res.string.sync_mutation_change_delete_payee
        }

        BudgetReorderKind.SET_PAYEE_DEFAULT_CATEGORY -> {
            Res.string.sync_mutation_change_payee_default_category
        }

        BudgetReorderKind.CATEGORY, BudgetReorderKind.CATEGORY_GROUP -> {
            Res.string.sync_mutation_change_change_order
        }

        BudgetReorderKind.REFRESH_CATEGORY_CREATE, BudgetReorderKind.REFRESH_CATEGORY_GROUP_CREATE -> {
            Res.string.sync_mutation_change_finish_adding
        }

        else -> {
            null
        }
    }

internal fun pendingBudgetMutationTitle(itemName: String): String = itemName

@Composable
internal fun budgetMutationPendingSummary(
    mutation: QueuedBudgetReorder,
    state: AppState,
    mobileSession: TandemMobileSession,
): String {
    val payload = mutationPayload(mutation)
    val categoryFallback = stringResource(Res.string.sync_mutation_category_fallback)
    val categoryName: (String?) -> String = { id ->
        id?.let { key -> mobileSession.categoryRecords.firstOrNull { it.recordId == key }?.recordName() } ?: categoryFallback
    }
    return when (mutation.kind) {
        BudgetReorderKind.MOVE_BUDGET_MONEY -> {
            val amount =
                payload?.longValue(AMOUNT_MINOR_FIELD)?.let(state::maskedCurrency) ?: stringResource(Res.string.sync_mutation_money_label)
            val from = categoryName(payload?.stringValue(FROM_CATEGORY_ID_FIELD))
            val to = categoryName(payload?.stringValue(TO_CATEGORY_ID_FIELD))
            "$amount · $from → $to"
        }

        BudgetReorderKind.SET_CATEGORY_AMOUNT -> {
            val target = payload?.longValue(AMOUNT_MINOR_FIELD)
            val before =
                payload?.stringValue(MONTH_FIELD)?.let { monthId ->
                    budgetCategoryAssignedMinorFromLastSync(mobileSession, mutation.itemId, monthId)
                }
            val change =
                if (before != null && target != null) {
                    "${state.maskedCurrency(before)} → ${state.maskedCurrency(target)}"
                } else {
                    "→ ${target?.let(state::maskedCurrency) ?: stringResource(Res.string.sync_mutation_money_fallback)}"
                }
            change
        }

        BudgetReorderKind.SET_CATEGORY_CARRYOVER -> {
            val before =
                payload?.stringValue(MONTH_FIELD)?.let { monthId ->
                    budgetCategoryCarryoverFromLastSync(mobileSession, mutation.itemId, monthId)
                }
            val after = payload?.booleanValue(ENABLED_FIELD)
            val on = stringResource(Res.string.sync_mutation_on)
            val off = stringResource(Res.string.sync_mutation_off)
            if (before != null && after != null) {
                "${if (before) on else off} → ${if (after) on else off}"
            } else {
                stringResource(if (after == true) Res.string.sync_mutation_rollover_on else Res.string.sync_mutation_rollover_off)
            }
        }

        BudgetReorderKind.CATEGORY,
        BudgetReorderKind.CATEGORY_GROUP,
        BudgetReorderKind.MOVE_ACCOUNT,
        BudgetReorderKind.MOVE_CATEGORY_TO_GROUP,
        BudgetReorderKind.SET_ORDER,
        -> {
            stringResource(Res.string.sync_mutation_summary_reorder)
        }

        BudgetReorderKind.RENAME_CATEGORY,
        BudgetReorderKind.RENAME_CATEGORY_GROUP,
        BudgetReorderKind.RENAME_ACCOUNT,
        BudgetReorderKind.RENAME_PAYEE,
        BudgetReorderKind.REFRESH_CATEGORY_RENAME,
        BudgetReorderKind.REFRESH_CATEGORY_GROUP_RENAME,
        -> {
            stringResource(
                Res.string.sync_mutation_summary_rename,
                payload?.stringValue(NAME_FIELD) ?: mutation.name ?: stringResource(Res.string.sync_mutation_new_name_short),
            )
        }

        else -> {
            budgetMutationOtherSummary(mutation, payload, state)
        }
    }
}

@Composable
private fun budgetMutationOtherSummary(
    mutation: QueuedBudgetReorder,
    payload: JsonObject?,
    state: AppState,
): String =
    when (mutation.kind) {
        BudgetReorderKind.CREATE_CATEGORY, BudgetReorderKind.REFRESH_CATEGORY_CREATE -> {
            stringResource(Res.string.sync_mutation_summary_add_category)
        }

        BudgetReorderKind.CREATE_CATEGORY_GROUP, BudgetReorderKind.REFRESH_CATEGORY_GROUP_CREATE -> {
            stringResource(Res.string.sync_mutation_summary_add_group)
        }

        BudgetReorderKind.CREATE_ACCOUNT -> {
            stringResource(Res.string.sync_mutation_summary_add_account)
        }

        BudgetReorderKind.CREATE_PAYEE -> {
            stringResource(Res.string.sync_mutation_summary_add_payee)
        }

        BudgetReorderKind.HIDE_CATEGORY, BudgetReorderKind.HIDE_CATEGORY_GROUP -> {
            stringResource(Res.string.sync_mutation_summary_hide)
        }

        BudgetReorderKind.SHOW_CATEGORY, BudgetReorderKind.SHOW_CATEGORY_GROUP -> {
            stringResource(Res.string.sync_mutation_summary_show)
        }

        BudgetReorderKind.DELETE_CATEGORY, BudgetReorderKind.DELETE_CATEGORY_GROUP,
        BudgetReorderKind.DELETE_PAYEE,
        -> {
            stringResource(Res.string.sync_value_delete)
        }

        BudgetReorderKind.COPY_BUDGET_MONTH -> {
            stringResource(Res.string.sync_mutation_summary_copy_last_month)
        }

        BudgetReorderKind.APPLY_BUDGET_TEMPLATE -> {
            stringResource(Res.string.sync_mutation_summary_apply_template)
        }

        BudgetReorderKind.APPLY_GOAL_TEMPLATES -> {
            stringResource(Res.string.sync_mutation_summary_apply_templates)
        }

        BudgetReorderKind.HOLD_BUDGET_NEXT_MONTH -> {
            stringResource(
                Res.string.sync_mutation_summary_hold,
                payload?.longValue(AMOUNT_MINOR_FIELD)?.let(state::maskedCurrency)
                    ?: stringResource(Res.string.sync_mutation_money_fallback),
            )
        }

        BudgetReorderKind.RESET_BUDGET_HOLD -> {
            stringResource(Res.string.sync_mutation_summary_release_hold)
        }

        BudgetReorderKind.CLOSE_ACCOUNT -> {
            stringResource(Res.string.sync_mutation_summary_close_account)
        }

        BudgetReorderKind.REOPEN_ACCOUNT -> {
            stringResource(Res.string.sync_mutation_summary_reopen_account)
        }

        BudgetReorderKind.MERGE_PAYEE -> {
            stringResource(Res.string.sync_mutation_summary_merge_payee)
        }

        BudgetReorderKind.SET_PAYEE_DEFAULT_CATEGORY -> {
            stringResource(Res.string.sync_mutation_summary_set_default_category)
        }

        BudgetReorderKind.SET_CATEGORY_NOTE, BudgetReorderKind.SET_CATEGORY_GROUP_NOTE,
        BudgetReorderKind.SET_ACCOUNT_NOTE, BudgetReorderKind.SET_MONTH_NOTE,
        -> {
            stringResource(Res.string.sync_mutation_summary_edit_note)
        }

        BudgetReorderKind.IMPORT_STATEMENT -> {
            stringResource(Res.string.sync_mutation_summary_import_transactions)
        }

        BudgetReorderKind.SET_BUDGET_TYPE -> {
            stringResource(Res.string.sync_mutation_summary_switch, budgetTypeName(payload?.stringValue(TYPE_FIELD)))
        }

        else -> {
            stringResource(Res.string.sync_mutation_summary_change)
        }
    }

@Composable
private fun budgetTypeName(type: String?): String =
    stringResource(
        if (type ==
            TRACKING_BUDGET_TYPE
        ) {
            Res.string.sync_mutation_budget_type_tracking
        } else {
            Res.string.sync_mutation_budget_type_envelope
        },
    )
